package com.lolita.app.ui.screen.common

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.lolita.app.ui.theme.skin.icon.IconKey
import com.lolita.app.ui.theme.skin.icon.SkinIcon

enum class SortOption(val label: String) {
    DEFAULT("默认排序"),
    DATE_DESC("最近更新"),
    DATE_ASC("最早更新"),
    PRICE_DESC("价格从高到低"),
    PRICE_ASC("价格从低到高")
}

@Composable
fun SortMenuButton(
    currentSort: SortOption,
    showPriceOptions: Boolean,
    onSortSelected: (SortOption) -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    icon: IconKey = IconKey.Sort,
    defaultLabel: String = SortOption.DEFAULT.label
) {
    var expanded by remember { mutableStateOf(false) }
    val label = if (currentSort == SortOption.DEFAULT) defaultLabel else currentSort.label

    Box {
        IconButton(onClick = { expanded = true }, modifier = modifier.semantics { contentDescription = "排序，$label" }) {
            SkinIcon(
                icon,
                tint = iconTint ?: if (currentSort != SortOption.DEFAULT)
                    MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortOption.entries.forEach { option ->
                if (option == SortOption.PRICE_DESC || option == SortOption.PRICE_ASC) {
                    if (!showPriceOptions) return@forEach
                }
                DropdownMenuItem(
                    text = { Text(if (option == SortOption.DEFAULT) defaultLabel else option.label) },
                    onClick = { onSortSelected(option); expanded = false },
                    trailingIcon = if (currentSort == option) {
                        { SkinIcon(IconKey.Save, tint = MaterialTheme.colorScheme.primary) }
                    } else null
                )
            }
        }
    }
}
