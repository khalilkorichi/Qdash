package com.qdash.presentation.ai.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.ImeAction
import com.qdash.presentation.ai.AiChatViewModel
import com.qdash.ui.designsystem.components.AppCustomDialog
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.components.AppInput

@Composable
internal fun AiChatDialogs(
    showClearChat: Boolean,
    showClearAll: Boolean,
    sessionToDelete: String?,
    sessionToRename: String?,
    renameDraft: String,
    onRenameDraftChange: (String) -> Unit,
    onDismissClearChat: () -> Unit,
    onConfirmClearChat: () -> Unit,
    onDismissClearAll: () -> Unit,
    onConfirmClearAll: () -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (String) -> Unit,
    onDismissRename: () -> Unit,
    onConfirmRename: (String) -> Unit
) {
    if (showClearChat) {
        AppDialog(
            onDismissRequest = onDismissClearChat,
            title = "مسح المحادثة الحالية",
            text = "سيتم حذف جميع الرسائل داخل هذه المحادثة نهائياً. لا يمكن التراجع عن هذا الإجراء.",
            confirmButtonText = "مسح",
            onConfirm = onConfirmClearChat,
            dismissButtonText = "إلغاء",
            isDestructive = true,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        )
    }

    if (showClearAll) {
        AppDialog(
            onDismissRequest = onDismissClearAll,
            title = "مسح سجل المحادثات بالكامل",
            text = "سيتم حذف جميع المحادثات المحفوظة في سجل المساعد الذكي نهائياً والبدء بجلسة جديدة.",
            confirmButtonText = "مسح الكل",
            onConfirm = onConfirmClearAll,
            dismissButtonText = "إلغاء",
            isDestructive = true,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        )
    }

    if (sessionToDelete != null) {
        AppDialog(
            onDismissRequest = onDismissDelete,
            title = "حذف المحادثة",
            text = "هل تريد حذف المحادثة «$sessionToDelete» نهائياً من السجل؟",
            confirmButtonText = "حذف",
            onConfirm = { onConfirmDelete(sessionToDelete) },
            dismissButtonText = "إلغاء",
            isDestructive = true,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        )
    }

    if (sessionToRename != null) {
        val trimmed = renameDraft.trim()
        val canSave = trimmed.isNotBlank() &&
            trimmed != sessionToRename &&
            trimmed != AiChatViewModel.NEW_SESSION_TITLE

        AppCustomDialog(
            onDismissRequest = onDismissRename,
            title = "إعادة تسمية المحادثة",
            subtitle = "اختر اسماً واضحاً يسهل العثور عليه في السجل.",
            confirmButtonText = "حفظ",
            onConfirm = { if (canSave) onConfirmRename(sessionToRename) },
            confirmEnabled = canSave,
            dismissButtonText = "إلغاء",
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            AppInput(
                value = renameDraft,
                onValueChange = { if (it.length <= 44) onRenameDraftChange(it) },
                placeholder = "مثال: ميزانية شهر ديسمبر",
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (canSave) onConfirmRename(sessionToRename) }
                )
            )
        }
    }
}
