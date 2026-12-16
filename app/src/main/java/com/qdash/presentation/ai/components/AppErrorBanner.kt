package com.qdash.presentation.ai.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.presentation.ai.AiErrorState
import com.qdash.presentation.ai.AiErrorType
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun AppErrorBanner(
    errorState: AiErrorState,
    onRetryClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (errorState.type) {
        AiErrorType.RATE_LIMIT, AiErrorType.CONFIG_ERROR -> ColorTokens.Warning
        else -> MaterialTheme.colorScheme.error
    }
    val icon = when (errorState.type) {
        AiErrorType.NETWORK_ERROR -> Icons.Rounded.WifiOff
        AiErrorType.AUTH_ERROR, AiErrorType.CONFIG_ERROR -> Icons.Rounded.Key
        AiErrorType.RATE_LIMIT -> Icons.Rounded.HourglassTop
        AiErrorType.AI_ERROR -> Icons.Rounded.Warning
    }
    val title = when (errorState.type) {
        AiErrorType.NETWORK_ERROR -> "انقطع الاتصال"
        AiErrorType.AUTH_ERROR -> "مشكلة في مفتاح API"
        AiErrorType.RATE_LIMIT -> "الخدمة مشغولة"
        AiErrorType.CONFIG_ERROR -> "مطلوب إعداد"
        AiErrorType.AI_ERROR -> "تعذّر الحصول على رد"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = ShapeTokens.Lg,
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.26f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = accentColor
                )
                Text(
                    text = errorState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 17.sp,
                    maxLines = 3
                )
            }
            if (errorState.canRetry) {
                TextButton(
                    onClick = onRetryClick,
                    colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("إعادة", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
            AppCircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "إغلاق",
                onClick = onDismissClick,
                size = 28.dp,
                iconSize = 15.dp,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}
