package com.lolita.app.ui.screen.item

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lolita.app.data.local.entity.Item
import com.lolita.app.data.local.entity.ItemStatus
import com.lolita.app.data.local.entity.PurchaseRecordStatus
import com.lolita.app.domain.usecase.OrderAccounting
import com.lolita.app.ui.screen.common.CardVariant
import com.lolita.app.ui.screen.common.LolitaCard
import com.lolita.app.ui.screen.common.LolitaSection
import com.lolita.app.ui.screen.common.LolitaShimmerImage
import com.lolita.app.ui.screen.common.findColorHex
import com.lolita.app.ui.screen.price.formatPriceAmount
import com.lolita.app.ui.theme.LolitaSkin
import com.lolita.app.ui.theme.numericReading
import com.lolita.app.ui.theme.skin.component.skinClickable
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemDetailOverview(item: Item, state: ItemEditUiState, type: String?, showMoney: Boolean) {
    val skin = LolitaSkin.current
    val price = if (showMoney) itemDetailPrice(item, state) else null
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        price?.let { (label, amount) ->
            Column(Modifier.testTag("item-detail-price-overview"), horizontalAlignment = Alignment.End) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (amount != null) Text(
                    formatPriceAmount(amount),
                    style = MaterialTheme.typography.titleLarge.numericReading,
                    color = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    LolitaCard(modifier = Modifier.fillMaxWidth().testTag("item-detail-attributes"), variant = CardVariant.COMPACT) {
        Column(verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)) {
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)) {
                ItemAttribute("尺码", Modifier.weight(1f)) {
                    Text(item.size?.takeIf(String::isNotBlank) ?: "未设置", style = MaterialTheme.typography.bodyLarge)
                }
                ItemAttribute("颜色", Modifier.weight(1f)) {
                    if (item.colors.isEmpty()) {
                        Text("未设置", style = MaterialTheme.typography.bodyLarge)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall),
                            verticalArrangement = Arrangement.spacedBy(skin.spacingSmall)
                        ) {
                            item.colors.forEach { color ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    findColorHex(color)?.let { hex ->
                                        Box(
                                            Modifier.size(12.dp).background(Color(hex), CircleShape)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                    }
                                    Text(color, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)) {
                ItemAttribute("风格", Modifier.weight(1f)) {
                    Text(item.style?.takeIf(String::isNotBlank) ?: "未设置", style = MaterialTheme.typography.bodyLarge)
                }
                ItemAttribute("类型", Modifier.weight(1f)) {
                    Text(type ?: "资料暂不可用", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun ItemAttribute(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

private fun itemDetailPrice(item: Item, state: ItemEditUiState): Pair<String, Double?> {
    if (item.includedInParentPrice && item.parentItemId != null) return "随主件计价" to null
    val order = state.pricesWithPayments.singleOrNull()
    if (order != null) {
        val total = order.price.totalPrice
        val shipping = order.price.shipping
        val status = order.binding?.purchaseRecordStatus ?: order.price.purchaseRecordStatus
        if (total in 0.0..<OrderAccounting.MAX_AMOUNT) {
            if (status == PurchaseRecordStatus.TRACKED && shipping in 0.0..total) {
                val merchandise = (OrderAccounting.cents(total) - OrderAccounting.cents(shipping)) / 100.0
                val label = if (item.status == ItemStatus.OWNED) "购入价" else "商品金额"
                return label to merchandise
            }
            if (total > 0.0) return "订单总价（含邮费）" to total
        }
        return "价格未记录" to null
    }
    val reference = state.referencePrice
    return if (reference != null) "参考价" to reference.amount else "价格未记录" to null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemDetailAccessories(
    itemId: Long,
    children: List<Item>,
    onCreate: () -> Unit,
    onAttach: () -> Unit,
    onOpen: (Long) -> Unit,
    onDetach: (Item) -> Unit
) {
    val skin = LolitaSkin.current
    var managing by rememberSaveable(itemId) { mutableStateOf(false) }
    LolitaSection(
        title = "配套小物",
        modifier = Modifier.testTag("item-detail-accessories"),
        action = {
            Text("${children.size} 件", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    ) {
        if (children.isEmpty()) {
            row {
                Text("暂无关联小物", modifier = Modifier.padding(vertical = skin.spacingMedium),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        children.forEach { child ->
            row {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).skinClickable { onOpen(child.id) }
                            .padding(vertical = skin.spacingSmall),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(skin.spacingMedium)
                    ) {
                        LolitaShimmerImage(
                            model = child.imageUrls.firstOrNull(),
                            contentDescription = child.name,
                            modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small),
                            contentScale = ContentScale.Fit,
                            placeholderInitial = child.name.firstOrNull()?.toString()
                        )
                        Column(Modifier.weight(1f)) {
                            Text(child.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (child.includedInParentPrice) "随主件计价" else "独立计价",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (managing) Text(
                                itemStatusLabel(child.status),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!managing) SkinIcon(IconKey.KeyboardArrowRight, Modifier.size(18.dp))
                    }
                    if (managing) TextButton(onClick = { onDetach(child) }) { Text("解除关联") }
                }
            }
        }
        row {
            if (managing || children.isEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(skin.spacingSmall)) {
                    TextButton(onClick = onCreate) { Text("新增小物") }
                    TextButton(onClick = onAttach) { Text("添加已有小物") }
                }
            }
            if (children.isNotEmpty()) {
                TextButton(onClick = { managing = !managing }, modifier = Modifier.align(Alignment.End)) {
                    Text(if (managing) "完成" else "管理小物")
                }
            }
        }
    }
}
