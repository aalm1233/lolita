package com.lolita.app.data.square

data class SquareBrowseFilter(val query: String = "", val kind: String = "", val shop: String = "",
    val color: String = "", val style: String = "", val form: String = "") {
    fun contains(c: SquareCatalog, e: SquareEvent): Boolean = SquareVisibility.event(c, e) &&
        (kind.isEmpty() || SquareEventPresentation.kind(e) == kind) && (shop.isEmpty() || e.shopId == shop) &&
        (query.isBlank() || (listOf(e.title, e.subtitle.orEmpty(), c.shops.find { it.id == e.shopId }?.name.orEmpty()) +
            SquareVisibility.products(c, e).map { it.title }).joinToString(" ").contains(query, true))

    fun rows(c: SquareCatalog, e: SquareEvent): List<Pair<SquareProduct, SquareSku>> {
        val family = color.takeIf { it.startsWith(squareFamilyPrefix) }?.removePrefix(squareFamilyPrefix)
        return SquareVisibility.products(c, e).flatMap { product ->
            product.skus.filter { sku ->
                val styleMatch = style.isEmpty() || sku.styleFacts.any { it.value == style || squareStyleFacet(it.value) == style }
                val colorMatch = if (family == null) color.isEmpty() || sku.color == color
                    else sku.color?.let(::squareColorFamily) == family
                styleMatch && colorMatch && (form.isEmpty() || sku.form == form)
            }.map { product to it }
        }
    }

    fun events(c: SquareCatalog) = SquareVisibility.events(c).filter { contains(c, it) && rows(c, it).isNotEmpty() }

    /** Select an original member touched by the same actual SKU used in the feed filter. */
    fun opening(c: SquareCatalog, e: SquareEvent): SquareBrowseChoice? {
        val matches = rows(c, e).map { it.first.id to it.second.key }.toSet()
        val part = SquareBrowse.parts(c, e).firstOrNull { p -> p.rows.any { (it.productId to it.skuKey) in matches } } ?: return null
        val row = SquareBrowse.rows(c, part).first { (it.first.id to it.second.key) in matches }
        val actualColor = row.second.parts.single { it.key == part.partKey }.color.orEmpty()
        return SquareBrowseChoice(part.key, actualColor)
    }

    fun candidates(c: SquareCatalog, facet: String): List<String> {
        val context = when (facet) { "color" -> copy(color = ""); "style" -> copy(style = ""); else -> copy(form = "") }
        val events = SquareVisibility.events(c).filter { context.contains(c, it) }
        if (facet == "style") {
            val counts = mutableMapOf<String, Int>()
            events.forEach { event ->
                context.rows(c, event).flatMap { (_, sku) -> sku.styleFacts.mapNotNull { squareStyleFacet(it.value) } }
                    .distinct().forEach { style -> counts[style] = (counts[style] ?: 0) + 1 }
            }
            return counts.keys.sortedWith(compareByDescending<String> { counts.getValue(it) }.thenBy { it })
        }
        val skus = events.flatMap { context.rows(c, it).map { row -> row.second } }
        return if (facet == "color") skus.mapNotNull { it.color }.filter(::squareColorFacet).distinct().sorted()
            else skus.map { it.form }.distinct().sorted()
    }
}

/** Keep explicit colour names. Product/size descriptions in Taobao's colour field stay in raw data. */
internal fun squareColorFacet(value: String): Boolean = value.length in 1..32 &&
    listOf("黑", "白", "粉", "红", "蓝", "绿", "紫", "黄", "棕", "灰", "金", "银", "绯", "生成", "翡翠", "赤雾", "米色", "奶油", "咖", "褐").any(value::contains) &&
    listOf("颈饰", "头饰", "发", "衣", "裙", "袖", "袜", "帽", "吊坠", "尺码", "款", "套", "胸针", "戒指", "项链", "元", "定金", "尾款").none(value::contains)

internal const val squareFamilyPrefix = "色系："

private val squareColorWords = linkedMapOf(
    "黑" to listOf("黑", "墨"),
    "白" to listOf("白", "生成", "米色", "奶油"),
    "粉" to listOf("粉"),
    "红" to listOf("红", "绯", "赤雾"),
    "蓝" to listOf("蓝"),
    "绿" to listOf("绿", "翡翠"),
    "紫" to listOf("紫"),
    "黄与金" to listOf("黄", "金"),
    "棕" to listOf("棕", "咖", "褐"),
    "灰与银" to listOf("灰", "银")
)

internal fun squareColorFamily(value: String): String? = if (!squareColorFacet(value)) null else
    squareColorWords.entries.mapNotNull { (family, words) ->
        words.map(value::indexOf).filter { it >= 0 }.minOrNull()?.let { it to family }
    }.minByOrNull { it.first }?.second

private val squareStyles = setOf(
    "古典", "甜美", "哥特", "中华", "中式", "海军", "田园", "维多利亚", "宫廷", "复古",
    "学院", "军装", "和风", "蒸汽朋克", "朋克", "修女", "暗黑", "巴洛克", "洛可可"
)

internal fun squareStyleFacet(raw: String): String? {
    val value = raw.trim().removeSuffix("洛丽塔").trim().removeSuffix("风格").removeSuffix("风").removeSuffix("系").trim()
    val canonical = when (value.lowercase()) {
        "classic", "cla" -> "古典"
        "sweet" -> "甜美"
        "gothic", "goth" -> "哥特"
        "中式" -> "中华"
        else -> value
    }
    return canonical.takeIf { it in squareStyles }
}
