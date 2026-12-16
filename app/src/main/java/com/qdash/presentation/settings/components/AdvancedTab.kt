package com.qdash.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qdash.BuildConfig
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import com.qdash.presentation.ai.components.AiModelPickerSheet
import com.qdash.presentation.navigation.LocalBottomBarPadding
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.SavingsAmber
import com.qdash.ui.theme.TextGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AdvancedTab(
    selectedAiModel: String = AiModelCatalog.DEFAULT_MODEL_ID,
    onSelectAiModel: (String) -> Unit = {},
    customAiApiKeys: Map<AiProviderType, String> = emptyMap(),
    providerKeySources: Map<AiProviderType, AiKeySource> = emptyMap(),
    onSaveCustomApiKeys: (Map<AiProviderType, String>) -> Unit = {},
    onClearCustomApiKeys: () -> Unit = {},
    onResetAllData: () -> Unit = {},
    onResetOnboarding: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val bottomBarPadding = LocalBottomBarPadding.current

    var showWipeDataDialog by remember { mutableStateOf(false) }
    var showFullResetDialog by remember { mutableStateOf(false) }
    var showApiKeysDialog by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var dbSizeText by remember { mutableStateOf("...") }

    LaunchedEffect(context) {
        dbSizeText = withContext(Dispatchers.IO) {
            val dbFile = context.getDatabasePath("kdach_database")
            val walFile = File(dbFile.path + "-wal")
            val shmFile = File(dbFile.path + "-shm")
            val totalBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
                (if (walFile.exists()) walFile.length() else 0L) +
                (if (shmFile.exists()) shmFile.length() else 0L)
            FormatterUtils.formatFileSize(totalBytes)
        }
    }

    val customKeysCount = customAiApiKeys.values.count { it.isNotBlank() }
    val resolvedModel = remember(selectedAiModel) { AiModelCatalog.resolveModel(selectedAiModel) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SettingsSectionTitle("الذكاء الاصطناعي المتقدم")

        SettingsNavItem(
            icon = Icons.Default.AutoAwesome,
            iconTint = primary,
            title = "نموذج الذكاء الاصطناعي الافتراضي",
            subtitle = "${resolvedModel.name} · ${resolvedModel.providerDisplayName}",
            onClick = { showModelPicker = true }
        )

        SettingsNavItem(
            icon = Icons.Default.Key,
            iconTint = primary,
            title = "مفاتيح الذكاء الاصطناعي الخاصة (API Keys)",
            subtitle = if (customKeysCount > 0) {
                "تم تفعيل $customKeysCount مفتاح خاص مخصص"
            } else {
                "إدارة مفاتيح المزوّدين الخمسة (Gemini، OpenRouter، OpenCode، NVIDIA، AgentRouter)"
            },
            onClick = { showApiKeysDialog = true }
        )

        SettingsSectionTitle("الخصوصية والبيانات")

        SettingsNavItem(
            icon = Icons.Default.DeleteForever,
            iconTint = ExpenseRed,
            title = "مسح كل البيانات",
            subtitle = "حذف جميع المعاملات والحسابات والفئات نهائياً",
            onClick = { showWipeDataDialog = true }
        )

        SettingsNavItem(
            icon = Icons.Default.RestartAlt,
            iconTint = SavingsAmber,
            title = "إعادة الضبط الكامل",
            subtitle = "إرجاع التطبيق إلى الإعدادات الافتراضية الأولى",
            onClick = { showFullResetDialog = true }
        )

        SettingsSectionTitle("التشخيص والتقارير")

        SettingsItem(
            icon = Icons.Default.Storage,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = "حجم قاعدة البيانات",
            subtitle = "حجم ملف قاعدة البيانات المحلي (SQLite + WAL)",
            trailing = {
                Text(
                    text = dbSizeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        )

        SettingsItem(
            icon = Icons.Default.BugReport,
            iconTint = TextGray,
            title = "وضع التصحيح",
            subtitle = "عرض السجلات التقنية وتشخيص الأخطاء",
            trailing = {
                Text(
                    text = if (BuildConfig.DEBUG) "مفعّل (Debug)" else "معطّل (Release)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (BuildConfig.DEBUG) primary else TextGray,
                    fontWeight = FontWeight.SemiBold
                )
            }
        )

        if (BuildConfig.DEBUG && onResetOnboarding != null) {
            SettingsSectionTitle("Developer Options 🛠️")

            SettingsNavItem(
                icon = Icons.Default.Replay,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "إعادة تشغيل Onboarding",
                subtitle = "إعادة تعيين علامات الإعداد الأول — البيانات لا تُحذف",
                onClick = onResetOnboarding
            )
        }

        SettingsSectionTitle("معلومات التطبيق")

        SettingsItem(
            icon = Icons.Default.Info,
            iconTint = primary,
            title = "الإصدار الحالي",
            subtitle = "قداشّ — نسخة الإنتاج",
            trailing = {
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = primary,
                    fontWeight = FontWeight.Bold
                )
            }
        )

        Spacer(modifier = Modifier.height(bottomBarPadding + 24.dp))
    }

    if (showWipeDataDialog) {
        AppDialog(
            onDismissRequest = { showWipeDataDialog = false },
            title = "تأكيد مسح كل البيانات",
            text = "سيتم حذف جميع المعاملات والحسابات والميزانيات والديون المحفوظة على هذا الجهاز نهائياً ولا يمكن التراجع عن ذلك. هل تريد المتابعة؟",
            confirmButtonText = "نعم، مسح كل البيانات",
            dismissButtonText = "إلغاء",
            isDestructive = true,
            onConfirm = {
                showWipeDataDialog = false
                onResetAllData()
            }
        )
    }

    if (showFullResetDialog) {
        AppDialog(
            onDismissRequest = { showFullResetDialog = false },
            title = "إعادة الضبط الكامل",
            text = "سيتم حذف كافة البيانات المحلية وإعادة ضبط جميع تفضيلات التطبيق إلى حالتها الافتراضية الأولى. هل أنت متأكد؟",
            confirmButtonText = "إعادة الضبط الكامل",
            dismissButtonText = "إلغاء",
            isDestructive = true,
            onConfirm = {
                showFullResetDialog = false
                onResetAllData()
            }
        )
    }

    if (showModelPicker) {
        AiModelPickerSheet(
            selectedModelId = selectedAiModel,
            models = AiModelCatalog.ALL_MODELS,
            providerKeySources = providerKeySources,
            onModelSelected = { modelId ->
                onSelectAiModel(modelId)
                showModelPicker = false
            },
            onDismiss = { showModelPicker = false }
        )
    }

    if (showApiKeysDialog) {
        CustomAiApiKeysDialog(
            initialKeys = customAiApiKeys,
            providerKeySources = providerKeySources,
            onDismiss = { showApiKeysDialog = false },
            onSave = { keys ->
                onSaveCustomApiKeys(keys)
                showApiKeysDialog = false
            },
            onClear = {
                onClearCustomApiKeys()
                showApiKeysDialog = false
            }
        )
    }
}
