package com.qdash.presentation.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.presentation.components.UnifiedCategoryIcon
import com.qdash.presentation.components.safeParseColor
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun DeleteTransactionDialog(
    transaction: Transaction,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val itemLabel = when (transaction.type) {
        com.qdash.domain.model.TransactionType.INCOME -> "هذا الدخل"
        com.qdash.domain.model.TransactionType.TRANSFER -> "هذا التحويل"
        else -> "هذا الإنفاق"
    }
    AppDialog(
        onDismissRequest = onDismiss,
        title = "حذف العملية المالية",
        text = "هل أنت متأكد من رغبتك في حذف $itemLabel؟ سيتم موازنة الرصيد وتحديث الحساب تلقائياً.",
        confirmButtonText = "نعم، حذف",
        onConfirm = onConfirm,
        dismissButtonText = "إلغاء",
        isDestructive = true,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "حذف",
                tint = ColorTokens.Danger
            )
        }
    )
}

@Composable
fun BulkDeleteDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = "حذف العمليات المحددة",
        text = "هل أنت متأكد من رغبتك في حذف $selectedCount عملية مجمعة نهائياً؟ لا يمكن التراجع عن هذا الإجراء وسيتم تحديث الحسابات تلقائياً.",
        confirmButtonText = "نعم، حذف الكل",
        onConfirm = onConfirm,
        dismissButtonText = "إلغاء",
        isDestructive = true,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = ColorTokens.Danger
            )
        }
    )
}
