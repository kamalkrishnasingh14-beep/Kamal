package com.paisaflow.app

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.paisaflow.app.data.model.TransactionType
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
import com.paisaflow.app.ui.screens.AssistantScreen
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
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters
import com.paisaflow.app.ui.util.SpeechController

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
    val selectedBank by vm.selectedBank.collectAsStateWithLifecycle()
    val touchToSpeak by vm.touchToSpeakEnabled.collectAsStateWithLifecycle()
    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val categoryFilter by vm.selectedCategoryFilter.collectAsStateWithLifecycle()
    val typeFilter by vm.selectedTypeFilter.collectAsStateWithLifecycle()

    // Offline Text-to-Speech controller (zero permissions)
    val speechController = remember(context) { SpeechController(context) }
    val isSpeaking by speechController.isSpeaking.collectAsStateWithLifecycle()
    DisposableEffect(speechController) {
        onDispose { speechController.release() }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var editingTransaction by remember { mutableStateOf<MoneyTransaction?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var pinFlowMode by remember { mutableStateOf<PinOverlayMode?>(null) }
    var pickerErrorDialog by remember { mutableStateOf<String?>(null) }
    var pendingVoiceTarget by remember { mutableStateOf("assistant") }
    var voiceAssistantText by remember { mutableStateOf<String?>(null) }
    var voiceSearchText by remember { mutableStateOf<String?>(null) }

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
                Lifecycle.Event.ON_STOP -> {
                    speechController.stop()
                    lockManager.onAppBackgrounded()
                }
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

    // Zero-permission Speech-to-Text via Android's built-in RecognizerIntent
    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                if (pendingVoiceTarget == "search") {
                    voiceSearchText = spoken
                } else {
                    voiceAssistantText = spoken
                }
            }
        }
    }

    val launchSpeechToText: (String) -> Unit = { target ->
        pendingVoiceTarget = target
        lockManager.suppressNextAutoLock()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (target == "search") "Speak merchant, bank, or category" else "Ask PaisaFlow AI or say 'add expense 250 Swiggy'"
            )
        }
        runCatching {
            speechRecognizerLauncher.launch(intent)
        }.onFailure {
            lockManager.clearSuppressAutoLock()
            vm.showStatusMessage("Speech recognition is not available on this device.")
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        vm.refreshPermissionState()
        if (results[Manifest.permission.READ_SMS] == true) {
            vm.syncSmsInbox()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: result.data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri != null) {
                vm.importStatementFromUri(context.contentResolver, uri)
            } else {
                vm.showStatusMessage("No file returned. Try selecting a CSV, XLSX, OFX, or JSON statement.")
            }
        }
    }

    val launchStatementPicker: () -> Unit = {
        lockManager.suppressNextAutoLock()
        val attempts = listOf(
            "Chooser GET_CONTENT" to Intent.createChooser(
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                },
                "Select Bank Statement (CSV / Excel / OFX / JSON)"
            ),
            "OPEN_DOCUMENT" to Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            },
            "GET_CONTENT text/*" to Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "text/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
        )
        var launched = false
        val errors = mutableListOf<String>()
        for ((label, intent) in attempts) {
            val res = runCatching { filePickerLauncher.launch(intent) }
            if (res.isSuccess) {
                launched = true
                break
            } else {
                errors += "$label: ${res.exceptionOrNull()?.javaClass?.simpleName ?: "error"}"
            }
        }
        if (!launched) {
            lockManager.clearSuppressAutoLock()
            pickerErrorDialog = "Could not open file picker.\n\n${errors.joinToString("\n")}\n\nTip: Paste CSV, OFX, JSON, or SMS rows directly in the Import tab."
        }
    }

    val launchSmsPermissionSafely: () -> Unit = {
        lockManager.suppressNextAutoLock()
        runCatching {
            smsPermissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
        }.onFailure { err ->
            lockManager.clearSuppressAutoLock()
            vm.showStatusMessage("Could not request SMS permission: ${err.message ?: err::class.java.simpleName}")
        }
    }

    val triggerRefresh: () -> Unit = {
        if (!state.isSmsInboxEnabled) {
            vm.refreshLocalData()
            val clipboardText = runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip
                if (clip != null && clip.itemCount > 0) clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim() else null
            }.getOrNull()

            if (!clipboardText.isNullOrBlank() &&
                (vm.previewSms("", clipboardText) != null || vm.previewCsv(clipboardText).isNotEmpty())
            ) {
                vm.handleSharedText(clipboardText)
                vm.showStatusMessage("Found transaction text in clipboard — review & import.")
            } else {
                vm.showStatusMessage("Refreshed. Upload CSV/Excel/OFX/JSON or ask AI to add a transaction.")
            }
        } else if (state.hasSmsPermission) {
            vm.syncSmsInbox()
        } else {
            launchSmsPermissionSafely()
        }
    }

    val openTransactionWithSpeech: (MoneyTransaction) -> Unit = { txn ->
        if (touchToSpeak) {
            val dir = if (txn.type == TransactionType.CREDIT) "Income" else "Expense"
            val bankPart = txn.bankName?.let { " from $it" }.orEmpty()
            speechController.speak(
                "$dir of ${Formatters.formatInr(txn.amount)} at ${txn.merchant}, category ${txn.category.displayName}, via ${txn.paymentMode.label}$bankPart."
            )
        }
        editingTransaction = txn
    }

    LaunchedEffect(state.statusMessageId) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Long)
        vm.clearStatusMessage()
    }

    val navItems = remember(state.isSmsInboxEnabled, state.hasSmsPermission) {
        listOf(
            NavTabItem(PaisaFlowViewModel.TAB_HOME, "Flow", Icons.Rounded.Home),
            NavTabItem(PaisaFlowViewModel.TAB_TRANSACTIONS, "History", Icons.AutoMirrored.Rounded.ReceiptLong),
            NavTabItem(PaisaFlowViewModel.TAB_ASSISTANT, "AI", Icons.Rounded.AutoAwesome),
            NavTabItem(
                PaisaFlowViewModel.TAB_MESSAGES,
                "Import",
                Icons.Rounded.UploadFile,
                badgeCount = if (state.isSmsInboxEnabled && !state.hasSmsPermission) 1 else 0
            ),
            NavTabItem(PaisaFlowViewModel.TAB_CATEGORIES, "Stats", Icons.Rounded.DonutLarge)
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
                        touchToSpeakEnabled = touchToSpeak,
                        onToggleHideBalances = { lockManager.setHideBalances(!security.hideBalances) },
                        onToggleTouchToSpeak = { vm.setTouchToSpeak(!touchToSpeak) },
                        onSpeakText = speechController::speak,
                        onOpenProtection = { showSecuritySheet = true },
                        onSyncSms = triggerRefresh,
                        onImportCsv = launchStatementPicker,
                        onOpenAssistant = { vm.selectTab(PaisaFlowViewModel.TAB_ASSISTANT) },
                        onOpenMessages = { vm.selectTab(PaisaFlowViewModel.TAB_MESSAGES) },
                        onAddManual = { showAddSheet = true },
                        onPrevMonth = { vm.shiftMonth(-1) },
                        onNextMonth = { vm.shiftMonth(1) },
                        onOpenTransaction = openTransactionWithSpeech,
                        onOpenCategory = { cat -> vm.openTransactionsForCategory(cat, null) },
                        onSeeAllTransactions = { vm.selectTab(PaisaFlowViewModel.TAB_TRANSACTIONS) }
                    )

                    PaisaFlowViewModel.TAB_TRANSACTIONS -> TransactionsScreen(
                        state = state,
                        selectedCategory = categoryFilter,
                        selectedType = typeFilter,
                        voiceSearchText = voiceSearchText,
                        onConsumeVoiceSearch = { voiceSearchText = null },
                        onStartVoiceSearch = { launchSpeechToText("search") },
                        onSelectCategory = vm::setCategoryFilter,
                        onSelectType = vm::setTypeFilter,
                        onOpenTransaction = openTransactionWithSpeech
                    )

                    PaisaFlowViewModel.TAB_ASSISTANT -> AssistantScreen(
                        messages = chatMessages,
                        touchToSpeakEnabled = touchToSpeak,
                        isSpeaking = isSpeaking,
                        voiceInputText = voiceAssistantText,
                        onConsumeVoiceText = { voiceAssistantText = null },
                        onToggleTouchToSpeak = { vm.setTouchToSpeak(!touchToSpeak) },
                        onStartVoiceInput = { launchSpeechToText("assistant") },
                        onSendMessage = { q ->
                            vm.sendAssistantMessage(q) { reply ->
                                if (touchToSpeak) speechController.speak(reply)
                            }
                        },
                        onSpeakText = speechController::speak,
                        onStopSpeaking = speechController::stop,
                        onClearChat = vm::clearChat
                    )

                    PaisaFlowViewModel.TAB_MESSAGES -> MessagesScreen(
                        state = state,
                        selectedBank = selectedBank,
                        sharedText = sharedText,
                        onSelectBank = vm::selectBank,
                        onConsumeSharedText = vm::consumeSharedText,
                        onRequestPermission = launchSmsPermissionSafely,
                        onScanInbox = vm::syncSmsInbox,
                        onImportStatement = launchStatementPicker,
                        onToggleAutoCapture = vm::setAutoCapture,
                        onPreviewSms = vm::previewSms,
                        onPreviewCsv = vm::previewCsv,
                        onImportCsvText = vm::importCsvContent,
                        onSaveParsedSms = vm::saveParsedSms,
                        onDeleteRule = vm::deleteRule
                    )

                    PaisaFlowViewModel.TAB_CATEGORIES -> CategoriesScreen(
                        state = state,
                        onPrevMonth = { vm.shiftMonth(-1) },
                        onNextMonth = { vm.shiftMonth(1) },
                        onOpenCategory = { cat, type -> vm.openTransactionsForCategory(cat, type) }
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
                        PinOverlayMode.VERIFY_TO_CHANGE -> pinFlowMode = PinOverlayMode.SETUP
                        PinOverlayMode.UNLOCK -> pinFlowMode = null
                    }
                },
                onCancel = { pinFlowMode = null }
            )
        }
    }

    pickerErrorDialog?.let { details ->
        AlertDialog(
            onDismissRequest = { pickerErrorDialog = null },
            containerColor = SurfaceCard,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("File Picker Unavailable") },
            text = { Text(details) },
            confirmButton = {
                TextButton(onClick = {
                    pickerErrorDialog = null
                    vm.selectTab(PaisaFlowViewModel.TAB_MESSAGES)
                }) {
                    Text("Use Paste / Share", color = EmeraldPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerErrorDialog = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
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
                    pinFlowMode = if (enable) PinOverlayMode.SETUP else PinOverlayMode.VERIFY_TO_DISABLE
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
