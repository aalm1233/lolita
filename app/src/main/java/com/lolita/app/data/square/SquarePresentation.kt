package com.lolita.app.data.square

/** Read-only display projections. Never use these labels or groups as a saved source identity. */
object SquarePresentation {
    fun phase(phase: String?) = when (phase) {
        "FULL" -> "全款"; "DEPOSIT" -> "定金"; "BALANCE" -> "尾款"; else -> "价格阶段未知"
    }

    fun price(rows: List<Pair<SquareProduct, SquareSku>>): String {
        if (rows.isEmpty()) return "报价未确认"
        val preferred = rows.filter { it.first.pricePhase == "FULL" }.ifEmpty { rows }
        val phases = preferred.map { it.first.pricePhase }.distinct()
        if (phases.size != 1) return "多阶段报价"
        val values = preferred.mapNotNull { it.second.price?.toBigDecimalOrNull() }.distinct().sorted()
        if (values.isEmpty()) return "报价未确认 · ${phase(phases.single())}"
        fun money(v: java.math.BigDecimal) = "¥" + v.stripTrailingZeros().toPlainString()
        val amount = if (values.size == 1) money(values.first()) else "${money(values.first())}–${money(values.last())}"
        return "$amount · ${phase(phases.single())}" + (if (preferred.any { it.second.parts.size > 1 || it.second.notSoldAlone }) " · 含组合价" else "") + if (preferred.any { it.second.price?.toBigDecimalOrNull() == null }) " · 部分未知" else ""
    }

    fun date(raw: String?): String = SquareEventPresentation.businessTime(raw)?.value ?: "日期未知"


    fun partName(e: SquareEvent, p: SquareBrowsePart): String {
        val prefix = e.title.substringBefore(" · ").trim().trimEnd('·', ' ', '-', '—')
        return p.name.removePrefix(prefix).trimStart(' ', '·', '-', '—', '：', ':').ifBlank { p.name }
    }
}

/** A selector group only. Every member keeps its original key and independent wish selection. */
data class SquareDisplayGroup(val label: String, val members: List<SquareBrowsePart>) {
    val key get() = members.first().key

    fun matchingMembers(c: SquareCatalog, query: String): List<SquareBrowsePart> =
        if (label.contains(query, ignoreCase = true)) members else members.filter {
            it.name.contains(query, ignoreCase = true) ||
                SquareBrowse.colors(c, it).any { color -> color.contains(query, ignoreCase = true) }
        }
}

private val colorFields = setOf("颜色分类", "颜色", "color", "colour", "カラー")
private val sizeFields = setOf("尺码", "尺寸", "size", "サイズ")
private val spacing = Regex("[\\s　]+")
private val nonColorOption = Regex("长款|短款|加长|加短|长袖|短袖|无袖|长版|短版|小号|中号|大号|定金|尾款|套装|[0-9]+ *(元|件|码)")
private val variantSeparator = "[\\s　·・:：/／|—–-]"

private fun surfaceText(value: String) = value.replace('（', '(').replace('）', ')')
    .replace(spacing, " ").trim()

/** Remove one explicitly labelled colour and retain the rest of the merchant's variant text. */
private fun withoutColor(value: String, color: String): String? {
    val text = surfaceText(value)
    val quoted = Regex.escape(surfaceText(color))
    val bracket = Regex("\\( *$quoted *\\)", RegexOption.IGNORE_CASE).find(text)
    val token = bracket ?: Regex(
        "(^|$variantSeparator)$quoted(?=$|$variantSeparator|\\()", RegexOption.IGNORE_CASE
    ).find(text)
    return token?.let { text.removeRange(it.range).trim(' ', '·', '・', ':', '：', '/', '／', '|', '—', '–', '-') }
}

private data class ColorGroupKey(
    val productId: String, val name: String, val category: String?, val accessory: Boolean,
    val form: String, val relation: String, val dimensions: Set<Map<String, String>>
)

private fun colorGroupKey(c: SquareCatalog, part: SquareBrowsePart): Pair<ColorGroupKey, String>? {
    val rows = SquareBrowse.rows(c, part)
    val productId = rows.map { it.first.id }.distinct().singleOrNull() ?: return null
    val form = rows.map { it.second.form }.distinct().singleOrNull() ?: return null
    if (rows.any { it.second.parts.size != 1 || it.second.notSoldAlone }) return null

    val names = mutableListOf<String>()
    val dimensions = rows.map { (_, sku) ->
        val component = sku.parts.single()
        val color = component.color?.takeIf { it.isNotBlank() && !nonColorOption.containsMatchIn(it) } ?: return null
        val name = withoutColor(component.name, color) ?: surfaceText(component.name)
        if (name.isBlank()) return null
        names.add(name)
        val colorKeys = sku.rawProperties.keys.filter { it.lowercase() in colorFields }
        val colorKey = colorKeys.singleOrNull() ?: return null
        val raw = sku.rawProperties.getValue(colorKey)
        // Some clearance listings put an actual size in the first tab-separated field.
        val size = component.size?.takeIf { it.isNotBlank() }
        val prefix = raw.substringBefore('\t').trim()
        val option = if ('\t' in raw && size != null &&
            (prefix.equals(size, ignoreCase = true) || prefix.equals("${size}码", ignoreCase = true))
        ) raw.substringAfter('\t') else raw
        val rest = withoutColor(option, color) ?: return null
        sku.rawProperties.filterKeys { it.lowercase() !in sizeFields && it != colorKey } +
            (colorKey to surfaceText(rest).lowercase())
    }.toSet()
    val nameKey = names.map { it.lowercase() }.distinct().singleOrNull() ?: return null
    val relations = rows.map { it.second.parts.single().relation }.distinct()
    if (relations.size != 1) return null
    return ColorGroupKey(productId, nameKey, part.category, part.accessory, form, relations.single(), dimensions) to names.first()
}

fun SquarePresentation.groups(c: SquareCatalog, e: SquareEvent): List<SquareDisplayGroup> {
    val parts = SquareBrowse.parts(c, e)
    val candidates = parts.associateWith { colorGroupKey(c, it) }
    val buckets = parts.groupBy { candidates[it]?.first ?: it.key }
    return buckets.values.flatMap { members ->
        val colors = members.flatMap { SquareBrowse.colors(c, it) }
        if (members.size > 1 && colors.distinct().size == colors.size) {
            val part = members.first()
            val name = candidates.getValue(part)!!.second
            listOf(SquareDisplayGroup(partName(e, part.copy(name = name)), members))
        } else members.map { SquareDisplayGroup(partName(e, it), listOf(it)) }
    }
}
