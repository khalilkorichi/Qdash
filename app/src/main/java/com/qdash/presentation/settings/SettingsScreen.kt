package com.qdash.presentation.settings

import android.widget.Toast
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.qdash.domain.model.UserProfile
import coil.compose.AsyncImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.FinTrackTopBar
import com.qdash.ui.theme.*
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.presentation.settings.components.*
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// ─── Tab Definitions ──────────────────────────────────────────────────────────
private data class SettingsTab(val label: String, val icon: ImageVector)

private val settingsTabs = listOf(
    SettingsTab("عام", Icons.Default.Settings),
    SettingsTab("المظهر", Icons.Default.Palette),
    SettingsTab("الإشعارات", Icons.Default.Notifications),
    SettingsTab("النسخ الاحتياطي", Icons.Default.Backup),
    SettingsTab("متقدمة", Icons.Default.Tune)
)

private val SettingsTabPillShape = RoundedCornerShape(12.dp)
private val SettingsTabColorSpec = spring<Color>(stiffness = Spring.StiffnessMediumLow)

@Composable
private fun SettingsTabBar(
    currentPage: Int,
    primary: Color,
    onTabClick: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            settingsTabs.forEachIndexed { index, tab ->
                SettingsTabPill(
                    tab = tab,
                    isSelected = currentPage == index,
                    primary = primary,
                    onClick = { onTabClick(index) }
                )
            }
        }
    }
}

@Composable
private fun SettingsTabPill(
    tab: SettingsTab,
    isSelected: Boolean,
    primary: Color,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        animationSpec = SettingsTabColorSpec,
        label = "tabBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = SettingsTabColorSpec,
        label = "tabContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        animationSpec = SettingsTabColorSpec,
        label = "tabBorder"
    )

    Box(
        modifier = Modifier
            .clip(SettingsTabPillShape)
            .background(bgColor)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = SettingsTabPillShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = tab.label,
                color = contentColor,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AppPinLockDialog(
    isAppLockEnabled: Boolean,
    primary: Color,
    onDismiss: () -> Unit,
    onConfirmPin: (String) -> Unit,
    onClearPin: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    val passwordTransformation = remember { androidx.compose.ui.text.input.PasswordVisualTransformation() }
    val pinKeyboardOptions = remember {
        androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
        )
    }

    AppCustomDialog(
        onDismissRequest = onDismiss,
        title = if (isAppLockEnabled) "إدارة الرمز السري (PIN)" else "تفعيل قفل التطبيق",
        subtitle = "أدخل رمزاً سرياً مكوّناً من 4 أرقام لحماية بياناتك المالية عند فتح التطبيق",
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "قفل التطبيق",
                tint = primary
            )
        },
        confirmButtonText = if (isAppLockEnabled) "تحديث الرمز" else "حفظ وتفعيل",
        confirmEnabled = pinInput.length == 4,
        onConfirm = { onConfirmPin(pinInput) },
        dismissButtonText = "إلغاء"
    ) {
        OutlinedTextField(
            value = pinInput,
            onValueChange = { raw ->
                pinInput = raw.filter { it.isDigit() }.take(4)
            },
            label = { Text("الرمز السري (4 أرقام)") },
            singleLine = true,
            visualTransformation = passwordTransformation,
            keyboardOptions = pinKeyboardOptions,
            modifier = Modifier.fillMaxWidth()
        )
        if (isAppLockEnabled) {
            Spacer(modifier = Modifier.height(10.dp))
            TextButton(
                onClick = onClearPin,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "إيقاف قفل التطبيق بالرمز السري",
                    color = ExpenseRed,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    backupViewModel: com.qdash.presentation.backup.BackupViewModel,
    onNavigateToBudgetGoals: () -> Unit,
    onNavigateToDebts: () -> Unit,
    onNavigateToTransfer: () -> Unit,
    onNavigateToExport: () -> Unit,
    onNavigateToCategories: () -> Unit = {},
    onNavigateToFinancialPlans: () -> Unit = {},
    onNavigateToSalary: () -> Unit = {},
    onNavigateToAccountManagement: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val Primary = MaterialTheme.colorScheme.primary
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val scope = rememberCoroutineScope()

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    var showBirthdateDialog by remember { mutableStateOf(false) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account != null) {
                viewModel.connectGoogleDriveAccount(
                    account,
                    onSuccess = { Toast.makeText(context, "تم ربط الحساب بنجاح ومزامنة البيانات!", Toast.LENGTH_SHORT).show() },
                    onFailure = { err -> Toast.makeText(context, "فشل ربط الحساب: $err", Toast.LENGTH_LONG).show() }
                )
            }
        } catch (e: Exception) {
            Toast.makeText(context, "فشل تسجيل الدخول: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    val launchGoogleSignIn = {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope("https://www.googleapis.com/auth/drive.appdata"))
            .build()
        val client = GoogleSignIn.getClient(context, gso)
        googleSignInLauncher.launch(client.signInIntent)
    }

    var showConfirmRestoreDialog by remember { mutableStateOf(false) }
    var showDashboardCustomizationDialog by remember { mutableStateOf(false) }
    var showAppPinDialog by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(initialPage = 0) { settingsTabs.size }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 0) {
            viewModel.refreshSyncTimestamp()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen")
    ) {
        // ── Top Bar ──────────────────────────────────────────────────────────
        FinTrackTopBar(title = "الإعدادات")

        // ── Premium Pill Tab Bar (sticky, isolated per-pill color animation) ─
        SettingsTabBar(
            currentPage = pagerState.currentPage,
            primary = Primary,
            onTabClick = { index ->
                scope.launch { pagerState.animateScrollToPage(index) }
            }
        )

        // ── Pager ──────────────────────────────────────────────────────────
        HorizontalPager(
            state = pagerState,
            key = { it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            when (page) {
                0 -> GeneralTab(
                    uiState = uiState,
                    userProfile = userProfile,
                    onSignInClick = launchGoogleSignIn,
                    onSignOutClick = {
                        viewModel.disconnectGoogleDrive {
                            Toast.makeText(context, "تم تسجيل الخروج بنجاح", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleHideDecimals = { viewModel.toggleHideDecimals(it) },
                    onToggleAmountWords = { viewModel.toggleAmountWords(it) },
                    onToggleWesternNumerals = { viewModel.toggleWesternNumerals(it) },
                    onToggleAlgerianMonths = { viewModel.toggleAlgerianMonths(it) },
                    onToggleScreenPrivacy = { viewModel.toggleScreenPrivacy(it) },
                    onToggleBiometricUnlock = { viewModel.toggleBiometricUnlock(it) },
                    onAppPinClick = {
                        showAppPinDialog = true
                    },
                    onNavigateToBudgetGoals = onNavigateToBudgetGoals,
                    onNavigateToDebts = onNavigateToDebts,
                    onNavigateToTransfer = onNavigateToTransfer,
                    onNavigateToExport = onNavigateToExport,
                    onNavigateToCategories = onNavigateToCategories,
                    onNavigateToFinancialPlans = onNavigateToFinancialPlans,
                    onNavigateToSalary = onNavigateToSalary,
                    onNavigateToAccountManagement = onNavigateToAccountManagement
                )
                1 -> AppearanceTab(
                    config = uiState.appearanceConfig,
                    onThemeModeChange = viewModel::updateThemeMode,
                    onSelectBuiltInPreset = viewModel::applyBuiltInPreset,
                    onSelectCustomPreset = viewModel::applyCustomPreset,
                    onPrimaryColorChange = viewModel::setCustomPrimaryColor,
                    onSecondaryColorChange = viewModel::setCustomSecondaryColor,
                    onSurfaceTintChange = viewModel::setSurfaceTint,
                    onAmoledDarkChange = viewModel::setAmoledDark,
                    onCornerStyleChange = viewModel::setCornerStyle,
                    onFontScaleChange = viewModel::setFontScalePreset,
                    onCardBorderStyleChange = viewModel::setCardBorderStyle,
                    onHeroCardStyleChange = viewModel::setHeroCardStyle,
                    onSemanticPaletteChange = viewModel::setSemanticPalette,
                    onSaveCustomTheme = { name ->
                        if (viewModel.saveCurrentAsCustomTheme(name)) {
                            Toast.makeText(context, "تم حفظ التنسيق «$name» بنجاح", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDeleteCustomTheme = { id ->
                        viewModel.deleteCustomTheme(id)
                        Toast.makeText(context, "تم حذف التنسيق", Toast.LENGTH_SHORT).show()
                    },
                    onResetToDefault = {
                        viewModel.resetAppearanceToDefault()
                        Toast.makeText(context, "تمت استعادة المظهر الافتراضي", Toast.LENGTH_SHORT).show()
                    },
                    onCustomiseDashboardClick = { showDashboardCustomizationDialog = true }
                )
                2 -> NotificationsTab(
                    billingReminder = uiState.notifBillingReminder,
                    salaryReminder = uiState.notifSalaryReminder,
                    budgetAlert = uiState.notifBudgetAlert,
                    weeklyReport = uiState.notifWeeklyReport,
                    goalProgress = uiState.notifGoalProgress,
                    smartReminders = uiState.notifSmartReminders,
                    onBillingToggle = viewModel::toggleNotifBillingReminder,
                    onSalaryToggle = viewModel::toggleNotifSalaryReminder,
                    onBudgetToggle = viewModel::toggleNotifBudgetAlert,
                    onWeeklyToggle = viewModel::toggleNotifWeeklyReport,
                    onGoalToggle = viewModel::toggleNotifGoalProgress,
                    onSmartRemindersToggle = viewModel::toggleNotifSmartReminders
                )
                3 -> com.qdash.presentation.backup.BackupScreen(
                    viewModel = backupViewModel,
                    onBack = {},
                    showTopBar = false
                )
                4 -> AdvancedTab(
                    selectedAiModel = uiState.selectedAiModel,
                    onSelectAiModel = { modelId ->
                        viewModel.selectAiModel(modelId)
                        Toast.makeText(context, "تم تحديث النموذج الافتراضي.", Toast.LENGTH_SHORT).show()
                    },
                    customAiApiKeys = uiState.customAiApiKeys,
                    providerKeySources = uiState.providerKeySources,
                    onSaveCustomApiKeys = { keys ->
                        viewModel.saveCustomApiKeys(keys)
                        Toast.makeText(context, "تم حفظ مفاتيح الذكاء الاصطناعي بنجاح!", Toast.LENGTH_SHORT).show()
                    },
                    onClearCustomApiKeys = {
                        viewModel.clearCustomApiKeys()
                        Toast.makeText(context, "تم مسح المفاتيح المخصصة.", Toast.LENGTH_SHORT).show()
                    },
                    onResetAllData = {
                        viewModel.resetAllData {
                            Toast.makeText(context, "تمت إعادة تهيئة البيانات بنجاح!", Toast.LENGTH_LONG).show()
                            activity?.recreate()
                        }
                    },
                    onResetOnboarding = {
                        viewModel.resetOnboardingForDebug()
                        activity?.recreate()
                    }
                )
            }
        }
    }

    // ─── Confirm Restore Dialog ───────────────────────────────────────────────
    if (showConfirmRestoreDialog) {
        val context2 = LocalContext.current
        ConfirmRestoreDialog(
            onDismiss = { showConfirmRestoreDialog = false },
            onConfirm = {
                viewModel.runRestore(
                    onSuccess = { Toast.makeText(context2, "تمت استعادة بياناتك بنجاح!", Toast.LENGTH_LONG).show() },
                    onFailure = { err -> Toast.makeText(context2, "فشل الاستعادة: $err", Toast.LENGTH_LONG).show() }
                )
                showConfirmRestoreDialog = false
            }
        )
    }

    val backupToRestore by viewModel.backupFoundToRestore.collectAsStateWithLifecycle()
    val isRestoring by viewModel.isRestoringBackup.collectAsStateWithLifecycle()
    val navController = com.qdash.presentation.navigation.LocalNavController.current

    if (backupToRestore != null) {
        com.qdash.presentation.backup.components.RestoreBackupPromptDialog(
            modifiedTime = backupToRestore!!.modifiedTime,
            isLoading = isRestoring,
            onConfirm = {
                viewModel.restoreBackup(
                    onSuccess = {
                        Toast.makeText(context, "تمت استعادة بياناتك بنجاح!", Toast.LENGTH_SHORT).show()
                        navController?.navigate(com.qdash.presentation.navigation.Screen.Home.route) {
                            popUpTo(com.qdash.presentation.navigation.Screen.Home.route) { inclusive = true }
                        }
                    },
                    onFailure = { err ->
                        Toast.makeText(context, "فشل الاستعادة: $err", Toast.LENGTH_LONG).show()
                    }
                )
            },
            onDismiss = {
                viewModel.skipBackupRestore()
            }
        )
    }

    // ─── Dashboard Customization Dialog ──────────────────────────────────────
    if (showDashboardCustomizationDialog) {
        DashboardCustomizationDialog(
            initialSectionsOrder = uiState.dashboardSectionsOrder,
            initialSectionsVisibility = uiState.dashboardSectionsVisibility,
            onDismiss = { showDashboardCustomizationDialog = false },
            onConfirm = { order, visibility ->
                viewModel.saveDashboardCustomization(order, visibility)
                showDashboardCustomizationDialog = false
                Toast.makeText(context, "تم حفظ الترتيب الجديد بنجاح!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ─── Birthdate Dialog ─────────────────────────────────────────────────────
    if (showBirthdateDialog) {
        BirthdateDialog(
            initialBirthdate = "",
            onDismiss = { showBirthdateDialog = false },
            onConfirm = { date ->
                viewModel.saveBirthDate(date)
                showBirthdateDialog = false
                Toast.makeText(context, "تم حفظ تاريخ الميلاد بنجاح!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ─── App PIN Lock Dialog ──────────────────────────────────────────────────
    if (showAppPinDialog) {
        AppPinLockDialog(
            isAppLockEnabled = uiState.isAppLockEnabled,
            primary = Primary,
            onDismiss = { showAppPinDialog = false },
            onConfirmPin = { pin ->
                viewModel.setAppPin(pin)
                showAppPinDialog = false
                Toast.makeText(context, "تم تفعيل قفل التطبيق بالرمز السري بنجاح", Toast.LENGTH_SHORT).show()
            },
            onClearPin = {
                viewModel.clearAppPin()
                showAppPinDialog = false
                Toast.makeText(context, "تم إيقاف قفل التطبيق", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
