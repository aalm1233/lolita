package com.lolita.app.ui.screen.stats

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
internal fun HiddenAmountNotice(onOpenSettings: () -> Unit) {
    Column {
        Text("金额已隐藏", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onOpenSettings) { Text("前往显示设置") }
    }
}
