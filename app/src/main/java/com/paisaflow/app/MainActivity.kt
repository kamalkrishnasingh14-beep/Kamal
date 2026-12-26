package com.paisaflow.app

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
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
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private lateinit var viewModelRef: PaisaFlowViewModel
    private lateinit var lockManagerRef: AppLockManager

    private lateinit var filePickerLauncher: ActivityResultLauncher<Intent>
    private lateinit var speechLauncher: ActivityResultLauncher<Intent>
    private lateinit var smsPermissionLauncher: ActivityResultLauncher<Array<String>>

    private val pickerErrorFlow = MutableStateFlow<String?>(null)
    private val voiceAssistantFlow = MutableStateFlow<String?>(null)
    private val voiceSearchFlow = MutableStateFlow<String?>(null)
    private var pendingVoiceTarget: String = "assistant"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PaisaFlowApp
        lockManagerRef = app.appLockManager
        viewModelRef = ViewModelProvider(this)[PaisaFlowViewModel::class.java]

        // Register activity result launchers unconditionally in onCreate (before STARTED)
        // so Compose recomposition or lock-screen transitions can never unregister them.
        filePickerLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result -> handleFilePickerResult(result.resultCode, result.data) }

        speechLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result -> handleSpeechResult(result.resultCode, result.data) }

        smsPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            viewModelRef.refreshPermissionState()
            if (results[Manifest.permission.READ_SMS] == true) {
                viewModelRef.syncSmsInbox()
            }
        }

        handleIncomingShareIntent(intent)

        val lastCrash = app.consumeLastCrashSummary()
        if (lastCrash != null) {
            viewModelRef.showStatusMessage("Previous error: $lastCrash")
        }

        setContent {
            PaisaFlowTheme {
                PaisaFlowRoot(
                    activity = this,
                    lockManager = app.appLockManager,
                    vm = viewModelRef,
                    pickerErrorFlow = pickerErrorFlow,
                    voiceAssistantFlow = voiceAssistantFlow,
                    voiceSearchFlow = voiceSearchFlow,
                    onLaunchStatementPicker = ::launchStatementPicker,
                    onLaunchSpeechToText = ::launchSpeechToText,
                    onLaunchSmsPermission = ::launchSmsPermissionSafely
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    @Deprecated("Fallback for devices where ActivityResultRegistry launch fails")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_PICK_STATEMENT -> handleFilePickerResult(resultCode, data)
            REQ_SPEECH_INPUT -> handleSpeechResult(resultCode, data)
        }
    }

    private fun handleFilePickerResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data
            ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (uri != null) {
            viewModelRef.selectTab(PaisaFlowViewModel.TAB_MESSAGES)
            viewModelRef.importStatementFromUri(contentResolver, uri)
        } else {
            viewModelRef.showStatusMessage("No file returned. Try selecting a CSV, XLSX, OFX, or JSON statement.")
        }
    }

    private fun handleSpeechResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val spoken = data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            if (pendingVoiceTarget == "search") {
                voiceSearchFlow.value = spoken
            } else {
                voiceAssistantFlow.value = spoken
            }
        }
    }

    private fun launchStatementPicker() {
        lockManagerRef.suppressNextAutoLock()
        val statementMimeTypes = arrayOf(
            "text/csv",
            "text/comma-separated-values",
            "text/tab-separated-values",
            "text/plain",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "application/json",
            "application/octet-stream",
            "*/*"
        )
        val attempts = mutableListOf<Pair<String, Intent>>(
            "OPEN_DOCUMENT */* + MIME" to Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, statementMimeTypes)
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "OPEN_DOCUMENT */*" to Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "GET_CONTENT */*" to Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "Chooser GET_CONTENT" to Intent.createChooser(
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Select Bank Statement (CSV / Excel / OFX / JSON)"
            ),
            "GET_CONTENT */* (any)" to Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "GET_CONTENT text/*" to Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "text/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
        for (pkg in listOf("com.google.android.documentsui", "com.android.documentsui")) {
            attempts += "DocumentsUI ($pkg)" to Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage(pkg)
            }
        }

        val errors = mutableListOf<String>()
        for ((label, intent) in attempts) {
            val viaRegistry = runCatching { filePickerLauncher.launch(intent) }
            if (viaRegistry.isSuccess) return
            val regErr = viaRegistry.exceptionOrNull()

            @Suppress("DEPRECATION")
            val viaActivity = runCatching { startActivityForResult(intent, REQ_PICK_STATEMENT) }
            if (viaActivity.isSuccess) return
            val actErr = viaActivity.exceptionOrNull()

            val detail = listOfNotNull(
                regErr?.let { "${it.javaClass.simpleName}: ${it.message ?: "error"}" },
                actErr?.let { "${it.javaClass.simpleName}: ${it.message ?: "error"}" }
            ).distinct().joinToString(" / ")
            errors += "$label → $detail"
        }

        lockManagerRef.clearSuppressAutoLock()
        pickerErrorFlow.value =
            "Your phone could not launch a file picker.\n\n" +
                "Best alternative (works on all phones):\n" +
                "1. Open your statement in Files, WhatsApp, Gmail, or Google Drive.\n" +
                "2. Tap Share → PaisaFlow.\n\n" +
                "Or paste CSV / OFX / JSON / SMS rows directly in the Import tab.\n\n" +
                "Details:\n${errors.take(4).joinToString("\n")}"
    }

    private fun launchSpeechToText(target: String) {
        pendingVoiceTarget = target
        lockManagerRef.suppressNextAutoLock()
        val prompt = if (target == "search") {
            "Speak merchant, bank, or category"
        } else {
            "Ask PaisaFlow AI or say 'add expense 250 Swiggy'"
        }
        val intents = listOf(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            },
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            }
        )
        for (intent in intents) {
            if (runCatching { speechLauncher.launch(intent) }.isSuccess) return
            @Suppress("DEPRECATION")
            if (runCatching { startActivityForResult(intent, REQ_SPEECH_INPUT) }.isSuccess) return
        }
        lockManagerRef.clearSuppressAutoLock()
        viewModelRef.showStatusMessage("Speech recognition is not installed on this device. Install Google app or type your question.")
    }

    private fun launchSmsPermissionSafely() {
        lockManagerRef.suppressNextAutoLock()
        runCatching {
            smsPermissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
        }.onFailure { err ->
            lockManagerRef.clearSuppressAutoLock()
            viewModelRef.showStatusMessage("Could not request SMS permission: ${err.message ?: err::class.java.simpleName}")
        }
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val streamUri: Uri? = runCatching {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        }.getOrNull() ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        when {
            streamUri != null -> {
                viewModelRef.selectTab(PaisaFlowViewModel.TAB_MESSAGES)
                viewModelRef.importStatementFromUri(contentResolver, streamUri)
            }
            !sharedText.isNullOrBlank() -> {
                viewModelRef.handleSharedText(sharedText)
            }
        }
    }

    companion object {
        private const val REQ_PICK_STATEMENT = 4101
        private const val REQ_SPEECH_INPUT = 4102
    }
}

@Composable
private fun PaisaFlowRoot(
    activity: FragmentActivity,
    lockManager: AppLockManager,
    vm: PaisaFlowViewModel = viewModel(),
    pickerErrorFlow: MutableStateFlow<String?>,
    voiceAssistantFlow: MutableStateFlow<String?>,
    voiceSearchFlow: MutableStateFlow<String?>,
    onLaunchStatementPicker: () -> Unit,
    onLaunchSpeechToText: (String) -> Unit,
    onLaunchSmsPermission: () -> Unit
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
    val pickerErrorDialog by pickerErrorFlow.collectAsStateWithLifecycle()
    val voiceAssistantText by voiceAssistantFlow.collectAsStateWithLifecycle()
    val voiceSearchText by voiceSearchFlow.collectAsStateWithLifecycle()

    // Offline Text-to-Speech controller (zero permissions)
    val speechController = remember(context, vm) {
        SpeechController(context) { msg -> vm.showStatusMessage(msg) }
    }
    val isSpeaking by speechController.isSpeaking.collectAsStateWithLifecycle()
    DisposableEffect(speechController) {
        onDispose { speechController.release() }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var editingTransaction by remember { mutableStateOf<MoneyTransaction?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var pinFlowMode by remember { mutableStateOf<PinOverlayMode?>(null) }

    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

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

    val launchStatementPicker = onLaunchStatementPicker
    val launchSpeechToText = onLaunchSpeechToText
    val launchSmsPermissionSafely = onLaunchSmsPermission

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
                        onConsumeVoiceSearch = { voiceSearchFlow.value = null },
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
                        onConsumeVoiceText = { voiceAssistantFlow.value = null },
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
                    .padding(horizontal = 16.dp, vertical = if (isImeVisible && state.selectedTab == PaisaFlowViewModel.TAB_ASSISTANT) 12.dp else 92.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceCard,
                    contentColor = TextPrimary,
                    actionColor = EmeraldPrimary
                )
            }

            if (!(isImeVisible && state.selectedTab == PaisaFlowViewModel.TAB_ASSISTANT)) {
                Paisa3DNavBar(
                    items = navItems,
                    selectedId = state.selectedTab,
                    onSelect = vm::selectTab,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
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
            onDismissRequest = { pickerErrorFlow.value = null },
            containerColor = SurfaceCard,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("File Picker Unavailable") },
            text = { Text(details) },
            confirmButton = {
                TextButton(onClick = {
                    pickerErrorFlow.value = null
                    vm.selectTab(PaisaFlowViewModel.TAB_MESSAGES)
                }) {
                    Text("Use Paste / Share", color = EmeraldPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerErrorFlow.value = null }) {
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
