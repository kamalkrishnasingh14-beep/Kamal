package com.paisaflow.app

import android.app.Activity
import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.security.AppLockManager
import com.paisaflow.app.data.security.BiometricHelper
import com.paisaflow.app.ui.components.AddManualTransactionSheet
import com.paisaflow.app.ui.components.NavTabItem
import com.paisaflow.app.ui.components.Paisa3DFloatingActionButton
import com.paisaflow.app.ui.components.Paisa3DNavBar
import com.paisaflow.app.ui.components.PaisaFlowLockScreen
import com.paisaflow.app.ui.components.PinOverlayMode
import com.paisaflow.app.ui.components.SecurityProtectionSheet
import com.paisaflow.app.ui.components.TransactionDetailSheet
import com.paisaflow.app.ui.screens.CategoriesScreen
import com.paisaflow.app.ui.screens.HomeScreen
import com.paisaflow.app.ui.screens.MessagesScreen
import com.paisaflow.app.ui.screens.TransactionsScreen
import com.paisaflow.app.ui.state.PaisaFlowViewModel
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.ObsidianBg
import com.paisaflow.app.ui.theme.PaisaFlowTheme
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.TextPrimary

class MainActivity : FragmentActivity() {

    private lateinit var viewModelRef: PaisaFlowViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModelRef = ViewModelProvider(this)[PaisaFlowViewModel::class.java]
        handleIncomingShareIntent(intent)

        val app = application as PaisaFlowApp
        val lastCrash = app.consumeLastCrashSummary()
        if (lastCrash != null) {
            viewModelRef.showStatusMessage("Previous error: $lastCrash")
        }

        setContent {
            PaisaFlowTheme {
                PaisaFlowRoot(
                    activity = this,
                    lockManager = app.appLockManager,
                    vm = viewModelRef
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                viewModelRef.handleSharedText(text)
            }
        }
    }
}

@Composable
private fun PaisaFlowRoot(
    activity: FragmentActivity,
    lockManager: AppLockManager,
    vm: PaisaFlowViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val security by lockManager.settings.collectAsStateWithLifecycle()
    val isLocked by lockManager.isLocked.collectAsStateWithLifecycle()
    val sharedText by vm.pendingSharedText.collectAsStateWithLifecycle()
    val categoryFilter by vm.selectedCategoryFilter.collectAsStateWithLifecycle()
    val typeFilter by vm.selectedTypeFilter.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingTransaction by remember { mutableStateOf<MoneyTransaction?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var pinFlowMode by remember { mutableStateOf<PinOverlayMode?>(null) }

    val biometricAvailable = remember {
        runCatching { BiometricHelper.isBiometricAvailable(context) }.getOrDefault(false)
    }

    LaunchedEffect(security.screenshotProtectionEnabled) {
        if (security.screenshotProtectionEnabled) {
            activity.window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> lockManager.onAppBackgrounded()
                Lifecycle.Event.ON_START -> lockManager.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> vm.refreshPermissionState()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launchBiometricUnlock = remember(activity) {
        {
            runCatching {
                BiometricHelper.showPrompt(
                    activity = activity,
                    onSuccess = { lockManager.unlock() }
                )
            }
            Unit
        }
    }

    LaunchedEffect(isLocked, security.biometricEnabled, biometricAvailable) {
        if (isLocked && security.biometricEnabled && biometricAvailable && security.lockoutUntilMillis <= System.currentTimeMillis()) {
            launchBiometricUnlock()
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        vm.refreshPermissionState()
        val readGranted = results[Manifest.permission.READ_SMS] == true
        if (readGranted) {
            vm.syncSmsInbox()
        }
    }

    // Primary SAF document picker (reads off main thread inside ViewModel with size cap)
    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importCsvFromUri(context.contentResolver, uri)
        }
    }

    // Fallback ACTION_GET_CONTENT picker for devices/ROMs where OpenDocument is unavailable
    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                vm.importCsvFromUri(context.contentResolver, uri)
            }
        }
    }

    val launchCsvPicker: () -> Unit = {
        lockManager.suppressNextAutoLock()
        val primaryLaunched = runCatching {
            openDocLauncher.launch(arrayOf("*/*"))
        }.isSuccess

        if (!primaryLaunched) {
            val fallbackIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            val fallbackLaunched = runCatching {
                getContentFallbackLauncher.launch(fallbackIntent)
            }.isSuccess

            if (!fallbackLaunched) {
                vm.showStatusMessage("No file picker found on this device. Use Share or Paste SMS instead.")
            }
        }
    }

    val launchSmsPermissionSafely: () -> Unit = {
        lockManager.suppressNextAutoLock()
        runCatching {
            smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        }.onFailure { err ->
            vm.showStatusMessage("Could not request SMS permission: ${err.message ?: err::class.java.simpleName}")
        }
    }

    // Refresh button: Play-Safe refreshes local DB + checks clipboard for copied UPI/bank SMS (zero permissions, zero crash)
    val triggerRefresh: () -> Unit = {
        if (!state.isSmsInboxEnabled) {
            vm.refreshLocalData()
            val clipboardText = runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                } else {
                    null
                }
            }.getOrNull()

            if (!clipboardText.isNullOrBlank() && vm.previewSms("", clipboardText) != null) {
                vm.handleSharedText(clipboardText)
                vm.showStatusMessage("Found a bank/UPI message in clipboard — review & tap Save.")
            } else {
                vm.showStatusMessage("Refreshed. Copy a bank SMS or tap Import CSV to add transactions.")
            }
        } else if (state.hasSmsPermission) {
            vm.syncSmsInbox()
        } else {
            launchSmsPermissionSafely()
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Long
        )
        vm.clearStatusMessage()
    }

    val navItems = remember(state.isSmsInboxEnabled, state.hasSmsPermission) {
        listOf(
            NavTabItem(PaisaFlowViewModel.TAB_HOME, "Flow", Icons.Rounded.Home),
            NavTabItem(PaisaFlowViewModel.TAB_TRANSACTIONS, "History", Icons.AutoMirrored.Rounded.ReceiptLong),
            NavTabItem(PaisaFlowViewModel.TAB_CATEGORIES, "Categories", Icons.Rounded.DonutLarge),
            NavTabItem(
                PaisaFlowViewModel.TAB_MESSAGES,
                if (state.isSmsInboxEnabled) "Messages" else "Import",
                if (state.isSmsInboxEnabled) Icons.Rounded.Sms else Icons.Rounded.UploadFile,
                badgeCount = if (state.isSmsInboxEnabled && !state.hasSmsPermission) 1 else 0
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (!isLocked && pinFlowMode == null) {
            AnimatedContent(
                targetState = state.selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "tab_content",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                    PaisaFlowViewModel.TAB_HOME -> HomeScreen(
                        state = state,
                        isAppLockEnabled = security.appLockEnabled,
                        hideBalances = security.hideBalances,
                        onToggleHideBalances = { lockManager.setHideBalances(!security.hideBalances) },
                        onOpenProtection = { showSecuritySheet = true },
                        onSyncSms = triggerRefresh,
                        onImportCsv = launchCsvPicker,
                        onOpenMessages = { vm.selectTab(PaisaFlowViewModel.TAB_MESSAGES) },
                        onAddManual = { showAddSheet = true },
                        onPrevMonth = { vm.shiftMonth(-1) },
                        onNextMonth = { vm.shiftMonth(1) },
                        onOpenTransaction = { editingTransaction = it },
                        onOpenCategory = { cat -> vm.openTransactionsForCategory(cat, null) },
                        onSeeAllTransactions = { vm.selectTab(PaisaFlowViewModel.TAB_TRANSACTIONS) }
                    )

                    PaisaFlowViewModel.TAB_TRANSACTIONS -> TransactionsScreen(
                        state = state,
                        selectedCategory = categoryFilter,
                        selectedType = typeFilter,
                        onSelectCategory = vm::setCategoryFilter,
                        onSelectType = vm::setTypeFilter,
                        onOpenTransaction = { editingTransaction = it }
                    )

                    PaisaFlowViewModel.TAB_CATEGORIES -> CategoriesScreen(
                        state = state,
                        onPrevMonth = { vm.shiftMonth(-1) },
                        onNextMonth = { vm.shiftMonth(1) },
                        onOpenCategory = { cat, type -> vm.openTransactionsForCategory(cat, type) }
                    )

                    PaisaFlowViewModel.TAB_MESSAGES -> MessagesScreen(
                        state = state,
                        sharedText = sharedText,
                        onConsumeSharedText = vm::consumeSharedText,
                        onRequestPermission = launchSmsPermissionSafely,
                        onScanInbox = vm::syncSmsInbox,
                        onImportCsv = launchCsvPicker,
                        onToggleAutoCapture = vm::setAutoCapture,
                        onPreviewSms = vm::previewSms,
                        onSaveParsedSms = vm::saveParsedSms,
                        onDeleteRule = vm::deleteRule
                    )
                }
            }

            if (state.selectedTab == PaisaFlowViewModel.TAB_TRANSACTIONS) {
                Paisa3DFloatingActionButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Add transaction",
                    onClick = { showAddSheet = true },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 92.dp)
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 92.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceCard,
                    contentColor = TextPrimary,
                    actionColor = EmeraldPrimary
                )
            }

            Paisa3DNavBar(
                items = navItems,
                selectedId = state.selectedTab,
                onSelect = vm::selectTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (isLocked) {
            PaisaFlowLockScreen(
                mode = PinOverlayMode.UNLOCK,
                lockoutUntilMillis = security.lockoutUntilMillis,
                showBiometricButton = security.biometricEnabled && biometricAvailable,
                onBiometricClick = launchBiometricUnlock,
                onVerifyPin = { pin -> lockManager.verifyPin(pin, unlockOnSuccess = true) }
            )
        } else if (pinFlowMode != null) {
            val activeMode = pinFlowMode!!
            PaisaFlowLockScreen(
                mode = activeMode,
                lockoutUntilMillis = security.lockoutUntilMillis,
                onVerifyPin = { pin -> lockManager.verifyPin(pin, unlockOnSuccess = false) },
                onPinConfirmed = { confirmedPin ->
                    when (activeMode) {
                        PinOverlayMode.SETUP -> {
                            lockManager.setPinAndEnableLock(confirmedPin)
                            pinFlowMode = null
                        }

                        PinOverlayMode.VERIFY_TO_DISABLE -> {
                            lockManager.disableAppLock()
                            pinFlowMode = null
                        }

                        PinOverlayMode.VERIFY_TO_CHANGE -> {
                            pinFlowMode = PinOverlayMode.SETUP
                        }

                        PinOverlayMode.UNLOCK -> pinFlowMode = null
                    }
                },
                onCancel = { pinFlowMode = null }
            )
        }
    }

    if (!isLocked && pinFlowMode == null) {
        editingTransaction?.let { txn ->
            TransactionDetailSheet(
                transaction = txn,
                onDismiss = { editingTransaction = null },
                onSaveDetails = { merchant, cat, note, rememberRule ->
                    vm.updateTransactionDetails(txn, merchant, cat, note, rememberRule)
                    editingTransaction = null
                },
                onDelete = {
                    vm.deleteTransaction(txn.id)
                    editingTransaction = null
                }
            )
        }

        if (showAddSheet) {
            AddManualTransactionSheet(
                onDismiss = { showAddSheet = false },
                onAdd = { txn ->
                    vm.addManualTransaction(txn)
                    showAddSheet = false
                }
            )
        }

        if (showSecuritySheet) {
            SecurityProtectionSheet(
                settings = security,
                biometricAvailable = biometricAvailable,
                onDismiss = { showSecuritySheet = false },
                onToggleAppLock = { enable ->
                    showSecuritySheet = false
                    pinFlowMode = if (enable) {
                        PinOverlayMode.SETUP
                    } else {
                        PinOverlayMode.VERIFY_TO_DISABLE
                    }
                },
                onChangePin = {
                    showSecuritySheet = false
                    pinFlowMode = PinOverlayMode.VERIFY_TO_CHANGE
                },
                onToggleBiometric = lockManager::setBiometricEnabled,
                onSelectAutoLock = lockManager::setAutoLockTimeout,
                onToggleScreenshotProtection = lockManager::setScreenshotProtectionEnabled,
                onToggleHideBalances = lockManager::setHideBalances,
                onLockNow = {
                    showSecuritySheet = false
                    lockManager.lockNow()
                }
            )
        }
    }
}
