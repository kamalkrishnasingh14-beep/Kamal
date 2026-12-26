package com.paisaflow.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Snackbar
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.ui.components.AddManualTransactionSheet
import com.paisaflow.app.ui.components.NavTabItem
import com.paisaflow.app.ui.components.Paisa3DFloatingActionButton
import com.paisaflow.app.ui.components.Paisa3DNavBar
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PaisaFlowTheme {
                PaisaFlowRoot()
            }
        }
    }
}

@Composable
private fun PaisaFlowRoot(vm: PaisaFlowViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val categoryFilter by vm.selectedCategoryFilter.collectAsStateWithLifecycle()
    val typeFilter by vm.selectedTypeFilter.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingTransaction by remember { mutableStateOf<MoneyTransaction?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    val triggerSmsSyncOrPermission = {
        if (state.hasSmsPermission) {
            vm.syncSmsInbox()
        } else {
            smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearStatusMessage()
    }

    val navItems = remember(state.hasSmsPermission) {
        listOf(
            NavTabItem(PaisaFlowViewModel.TAB_HOME, "Flow", Icons.Rounded.Home),
            NavTabItem(PaisaFlowViewModel.TAB_TRANSACTIONS, "History", Icons.AutoMirrored.Rounded.ReceiptLong),
            NavTabItem(PaisaFlowViewModel.TAB_CATEGORIES, "Categories", Icons.Rounded.DonutLarge),
            NavTabItem(
                PaisaFlowViewModel.TAB_MESSAGES,
                "Messages",
                Icons.Rounded.Sms,
                badgeCount = if (state.hasSmsPermission) 0 else 1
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
        AnimatedContent(
            targetState = state.selectedTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tab_content",
            modifier = Modifier.fillMaxSize()
        ) { tab ->
            when (tab) {
                PaisaFlowViewModel.TAB_HOME -> HomeScreen(
                    state = state,
                    onSyncSms = triggerSmsSyncOrPermission,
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
                    onRequestPermission = {
                        smsPermissionLauncher.launch(
                            arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                        )
                    },
                    onScanInbox = vm::syncSmsInbox,
                    onToggleAutoCapture = vm::setAutoCapture,
                    onPreviewSms = vm::previewSms,
                    onSaveParsedSms = vm::saveParsedSms,
                    onDeleteRule = vm::deleteRule
                )
            }
        }

        // 3D Floating Add Button on History tab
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

        // Snackbar notifications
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

        // 3D Dock Navigation Bar
        Paisa3DNavBar(
            items = navItems,
            selectedId = state.selectedTab,
            onSelect = vm::selectTab,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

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
}
