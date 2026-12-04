package com.qdash.presentation.analytics

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qdash.ui.designsystem.components.AppCustomDialog
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.tokens.ColorTokens

@Composable
fun ExplanationInfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = message,
        confirmButtonText = "حسناً",
        onConfirm = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "معلومات",
                tint = ColorTokens.Info
            )
        }
    )
}

@Composable
fun ExportProgressDialog(
    progressText: String
) {
    AppCustomDialog(
        onDismissRequest = {},
        title = "جاري تصدير التقرير",
        dismissButtonText = null
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = progressText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ExportResultDialog(
    fileUri: String,
    context: Context,
    onDismiss: () -> Unit
) {
    val fileName = fileUri.substringAfterLast('/')
    AppDialog(
        onDismissRequest = onDismiss,
        title = "تم التصدير بنجاح",
        text = "تم حفظ التقرير المالي «$fileName» بنجاح وهو جاهز للعرض أو المشاركة.",
        confirmButtonText = "فتح التقرير",
        onConfirm = {
            com.qdash.core.utils.FileUtils.openPdfFile(context, fileUri)
        },
        dismissButtonText = "إغلاق",
        onDismiss = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "نجاح",
                tint = ColorTokens.Success
            )
        }
    )
}

@Composable
fun ExportErrorDialog(
    errorMessage: String,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = "فشل تصدير التقرير",
        text = "حدث خطأ أثناء تصدير التقرير:\n$errorMessage",
        confirmButtonText = "حسناً",
        onConfirm = onDismiss,
        isDestructive = true,
        icon = {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "خطأ",
                tint = ColorTokens.Danger
            )
        }
    )
}
