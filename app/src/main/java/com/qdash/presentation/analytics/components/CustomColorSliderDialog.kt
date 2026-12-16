package com.qdash.presentation.analytics.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.qdash.ui.designsystem.components.HsvColorPickerDialog
import com.qdash.ui.theme.formatHexRgb
import com.qdash.ui.theme.parseHexRgb

@Composable
internal fun CustomColorSliderDialog(
    initialColor: String,
    onDismiss: () -> Unit,
    onConfirm: (hex: String) -> Unit
) {
    val parsed = remember(initialColor) {
        Color(parseHexRgb(initialColor) ?: 0xFF6C63FFL)
    }
    HsvColorPickerDialog(
        initialColor = parsed,
        title = "اختر لوناً مخصصاً للفئة",
        showContrastHint = false,
        onDismiss = onDismiss,
        onConfirm = { picked -> onConfirm(formatHexRgb(picked)) }
    )
}
