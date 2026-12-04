package com.qdash.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens

enum class QdashSnackbarTone {
    NEUTRAL,
    SUCCESS,
    ERROR
}

/**
 * Unified Notion-Sleek monochrome SnackbarHost with optional Undo action support.
 */
@Composable
fun QdashSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    tone: QdashSnackbarTone = QdashSnackbarTone.NEUTRAL
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    ) { data ->
        val accent = when (tone) {
            QdashSnackbarTone.SUCCESS -> ColorTokens.Success
            QdashSnackbarTone.ERROR -> ColorTokens.Danger
            QdashSnackbarTone.NEUTRAL -> MaterialTheme.colorScheme.primary
        }
        val icon = when (tone) {
            QdashSnackbarTone.SUCCESS -> Icons.Default.CheckCircle
            QdashSnackbarTone.ERROR -> Icons.Default.ErrorOutline
            QdashSnackbarTone.NEUTRAL -> Icons.Default.Info
        }
        Surface(
            shape = ShapeTokens.Lg,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f)
                )
                data.visuals.actionLabel?.let { actionLabel ->
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = accent
                        )
                    }
                }
            }
        }
    }
}
