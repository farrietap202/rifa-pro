package com.rifapro.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rifapro.app.data.NumberEntry
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.RequestStatus
import com.rifapro.app.data.ThemeMode
import com.rifapro.app.data.buildShareSummaryText
import com.rifapro.app.notifications.NotificationHelper
import com.rifapro.app.share.ShareImageGenerator
import com.rifapro.app.ui.RifaViewModel
import com.rifapro.app.ui.ShareCommand
import com.rifapro.app.ui.UpdateUiState
import com.rifapro.app.ui.screens.BuyersScreen
import com.rifapro.app.ui.screens.DrawDialog
import com.rifapro.app.ui.screens.MoreScreen
import com.rifapro.app.ui.screens.NumberDetailSheet
import com.rifapro.app.ui.screens.RaffleBoardScreen
import com.rifapro.app.ui.screens.RaffleEditorDialog
import com.rifapro.app.ui.screens.RequestsScreen
import com.rifapro.app.ui.screens.ShareOptionsSheet
import com.rifapro.app.ui.screens.WinnerNotifySheet
import com.rifapro.app.ui.theme.RifaProTheme
import kotlinx.coroutines.flow.collectLatest
import kotlin.system.exitProcess

class MainActivity : ComponentActivity() {
    private val viewModel: RifaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            RifaProTheme(themeMode = settings.themeMode) {
                RifaProRootScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val raffleId = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_REQUESTS_RAFFLE_ID)
        if (!raffleId.isNullOrBlank()) {
            viewModel.openRequestsForRaffle(raffleId)
        }
    }
}

@Composable
private fun RifaProRootScreen(viewModel: RifaViewModel) {
    val context = LocalContext.current
    val db by viewModel.dbState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val isGeneratingImage by viewModel.isGeneratingImage.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    val activeRaffle = remember(db) { viewModel.activeRaffle(db) }
    val activeRequests = remember(db, activeRaffle?.id) {
        activeRaffle?.let { db.cachedRequests[it.id].orEmpty() } ?: emptyList()
    }
    val totalPendingRequests = remember(db.cachedRequests) {
        db.cachedRequests.values.flatten().count { it.status == RequestStatus.PENDING }
    }

    // Dialog states
    var showRaffleEditor by remember { mutableStateOf(false) }
    var editingRaffle by remember { mutableStateOf<Raffle?>(null) }
    var shareTargetRaffle by remember { mutableStateOf<Raffle?>(null) }
    var drawTargetRaffle by remember { mutableStateOf<Raffle?>(null) }
    var winnerNotifyTarget by remember { mutableStateOf<Pair<Raffle, String>?>(null) }
    var archiveConfirmRaffle by remember { mutableStateOf<Raffle?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var editingNumbers by remember { mutableStateOf<Pair<List<String>, NumberEntry?>?>(null) }

    val activity = context as? Activity

    // Handle Back button: return to Home tab, or confirm full app exit
    BackHandler {
        if (selectedTab != 0) {
            viewModel.selectTab(0)
        } else {
            showExitConfirm = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.emitMessage("Notificaciones activadas")
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context) &&
            settings.notificationsEnabled
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Launch all Android share intents from the Activity context (fixes silent failure on Android 9+)
    LaunchedEffect(activity) {
        viewModel.shareCommands.collectLatest { cmd ->
            val host = activity ?: context
            val ok = when (cmd) {
                is ShareCommand.Image -> ShareImageGenerator.shareImage(host, cmd.file, cmd.caption)
                is ShareCommand.ImageToWhatsApp -> ShareImageGenerator.shareImageToWhatsApp(host, cmd.file, cmd.phone, cmd.caption)
                is ShareCommand.Text -> ShareImageGenerator.shareText(host, cmd.text, cmd.title)
                is ShareCommand.FileExport -> ShareImageGenerator.shareFile(host, cmd.file, cmd.mimeType, cmd.title)
                is ShareCommand.WhatsAppChat -> ShareImageGenerator.openWhatsApp(host, cmd.phone, cmd.message)
            }
            if (!ok) {
                viewModel.emitMessage("No se encontró una aplicación para compartir")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "RifaPro",
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (updateState is UpdateUiState.Available) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = { viewModel.selectTab(3) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        "Update",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.cycleThemeQuick() }) {
                        Icon(
                            imageVector = if (settings.themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Cambiar modo claro/oscuro"
                        )
                    }
                    IconButton(
                        onClick = {
                            editingRaffle = null
                            showRaffleEditor = true
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nueva rifa")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 && activeRaffle != null) {
                ExtendedFloatingActionButton(
                    onClick = { shareTargetRaffle = activeRaffle },
                    icon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                    text = { Text("Compartir") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    icon = { Icon(Icons.Rounded.GridOn, contentDescription = "Rifa") },
                    label = { Text("Rifa") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        viewModel.selectTab(1)
                        viewModel.refreshAllRequests(silent = true)
                    },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (totalPendingRequests > 0) {
                                    Badge { Text(totalPendingRequests.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = "Solicitudes")
                        }
                    },
                    label = { Text("Solicitudes") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { viewModel.selectTab(2) },
                    icon = { Icon(Icons.Rounded.People, contentDescription = "Compradores") },
                    label = { Text("Gente") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { viewModel.selectTab(3) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (updateState is UpdateUiState.Available) {
                                    Badge()
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.MoreHoriz, contentDescription = "Más")
                        }
                    },
                    label = { Text("Más") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> RaffleBoardScreen(
                    raffle = activeRaffle,
                    pendingRequests = activeRequests,
                    onCreateRaffle = {
                        editingRaffle = null
                        showRaffleEditor = true
                    },
                    onEditRaffle = { r ->
                        editingRaffle = r
                        showRaffleEditor = true
                    },
                    onShareRaffle = { r -> shareTargetRaffle = r },
                    onOpenDraw = { r -> drawTargetRaffle = r },
                    onNotifyWinner = { r, winNum -> winnerNotifyTarget = r to winNum },
                    onToggleArchive = { r ->
                        if (r.archived) viewModel.toggleArchiveRaffle(r.id)
                        else archiveConfirmRaffle = r
                    },
                    onOpenRequests = { viewModel.selectTab(1) },
                    onEditNumbers = { nums, entry -> editingNumbers = nums to entry }
                )
                1 -> RequestsScreen(
                    raffle = activeRaffle,
                    requests = activeRequests,
                    isSyncing = isSyncing,
                    onRefresh = { viewModel.refreshAllRequests(silent = false) },
                    onShareLink = { r -> shareTargetRaffle = r },
                    onResolve = { r, req, action -> viewModel.resolveRequest(r, req, action) }
                )
                2 -> BuyersScreen(
                    raffle = activeRaffle,
                    onMarkAllPaid = { r, buyer -> viewModel.markBuyerAllPaid(r.id, buyer) },
                    onShareReceipt = { r, buyer -> viewModel.shareBuyerReceipt(r, buyer, settings.shareCardDarkTheme) }
                )
                3 -> MoreScreen(
                    activeRaffle = activeRaffle,
                    allRaffles = db.raffles,
                    settings = settings,
                    updateState = updateState,
                    onCreateRaffle = {
                        editingRaffle = null
                        showRaffleEditor = true
                    },
                    onSwitchRaffle = { id ->
                        viewModel.switchRaffle(id)
                        viewModel.selectTab(0)
                    },
                    onDuplicateRaffle = { r -> viewModel.duplicateRaffle(r) },
                    onToggleArchive = { id -> viewModel.toggleArchiveRaffle(id) },
                    onDeleteRaffle = { r -> viewModel.deleteRaffle(r) },
                    onOpenDraw = { r -> drawTargetRaffle = r },
                    onNotifyWinner = { r, winNum -> winnerNotifyTarget = r to winNum },
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetDefaultCurrency = { viewModel.setDefaultCurrency(it) },
                    onSetNotifications = { viewModel.setNotificationsEnabled(it) },
                    onExportBackup = { viewModel.exportBackupJson() },
                    onImportBackupJson = { viewModel.importBackupJson(it) },
                    onCheckUpdates = { viewModel.checkForUpdates(silentIfUpToDate = false) },
                    onDownloadUpdate = {
                        val st = updateState
                        if (st is UpdateUiState.Available) viewModel.downloadAndInstallUpdate(st.release)
                    },
                    onInstallReadyUpdate = {
                        val st = updateState
                        if (st is UpdateUiState.ReadyToInstall) viewModel.triggerInstall(st.file)
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
        }
    }

    // Dialogs & Sheets
    if (showRaffleEditor) {
        RaffleEditorDialog(
            existing = editingRaffle,
            defaults = settings,
            onDismiss = { showRaffleEditor = false },
            onSave = { title, desc, prize, drawDate, currency, price, orgName, orgPhone, payInfo, imgUri, removeImg ->
                viewModel.createOrUpdateRaffle(
                    existingId = editingRaffle?.id,
                    title = title,
                    description = desc,
                    prize = prize,
                    drawDate = drawDate,
                    currency = currency,
                    ticketPrice = price,
                    organizerName = orgName,
                    organizerPhone = orgPhone,
                    paymentInfo = payInfo,
                    newImageUri = imgUri,
                    removeImage = removeImg
                )
                showRaffleEditor = false
                viewModel.selectTab(0)
            }
        )
    }

    editingNumbers?.let { (nums, entry) ->
        if (activeRaffle != null) {
            NumberDetailSheet(
                raffle = activeRaffle,
                numbers = nums,
                initialEntry = entry,
                onDismiss = { editingNumbers = null },
                onSave = { status, buyerName, buyerPhone, note ->
                    viewModel.updateNumbers(activeRaffle.id, nums, status, buyerName, buyerPhone, note)
                    editingNumbers = null
                }
            )
        }
    }

    shareTargetRaffle?.let { target ->
        val url = viewModel.shareUrlFor(target)
        ShareOptionsSheet(
            raffle = target,
            shareUrl = url,
            darkCard = settings.shareCardDarkTheme,
            isBusy = isGeneratingImage || isSyncing,
            onToggleDarkCard = { viewModel.setShareCardDark(it) },
            onShareImage = { viewModel.shareAvailableImage(target, settings.shareCardDarkTheme) },
            onShareLink = { viewModel.syncAndShareLink(target, copyOnly = false) },
            onCopyLink = { viewModel.syncAndShareLink(target, copyOnly = true) },
            onShareText = {
                val txt = buildShareSummaryText(target, if (target.cloudSynced) url else null)
                ShareImageGenerator.shareText(context, txt, "Compartir resumen por WhatsApp")
            },
            onExportCsv = { viewModel.exportRaffleCsv(target) },
            onDismiss = { shareTargetRaffle = null }
        )
    }

    drawTargetRaffle?.let { target ->
        DrawDialog(
            raffle = target,
            onDismiss = { drawTargetRaffle = null },
            onSaveWinner = { num, method -> viewModel.recordWinner(target.id, num, method) },
            onNotifyWinner = { num ->
                val latest = db.raffles.find { it.id == target.id } ?: target
                winnerNotifyTarget = latest to num
            },
            onArchiveRaffle = { viewModel.toggleArchiveRaffle(target.id) }
        )
    }

    winnerNotifyTarget?.let { (target, winNum) ->
        WinnerNotifySheet(
            raffle = target,
            winnerNumber = winNum,
            isBusy = isGeneratingImage,
            onSendImageWhatsApp = { viewModel.notifyWinnerByWhatsApp(target, winNum, includeImage = true) },
            onShareImage = { viewModel.shareWinnerCard(target, winNum) },
            onSendTextWhatsApp = { viewModel.notifyWinnerByWhatsApp(target, winNum, includeImage = false) },
            onDismiss = { winnerNotifyTarget = null }
        )
    }

    archiveConfirmRaffle?.let { target ->
        AlertDialog(
            onDismissRequest = { archiveConfirmRaffle = null },
            title = { Text("¿Enviar a Realizadas?") },
            text = {
                Text("\"${target.title}\" se moverá a la carpeta de Almacenadas / Realizadas (en la pestaña Más). Podrás consultarla, notificar al ganador o restaurarla cuando quieras.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.toggleArchiveRaffle(target.id)
                        archiveConfirmRaffle = null
                    }
                ) {
                    Text("Sí, almacenar")
                }
            },
            dismissButton = {
                TextButton(onClick = { archiveConfirmRaffle = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("¿Salir de RifaPro?") },
            text = { Text("Todas tus rifas están guardadas automáticamente.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        activity?.finishAndRemoveTask()
                        exitProcess(0)
                    }
                ) {
                    Text("Salir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
