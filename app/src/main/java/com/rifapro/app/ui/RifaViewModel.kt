package com.rifapro.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rifapro.app.BuildConfig
import com.rifapro.app.RifaProApp
import com.rifapro.app.data.ActivityEvent
import com.rifapro.app.data.AppDatabase
import com.rifapro.app.data.AppSettings
import com.rifapro.app.data.BuyerSummary
import com.rifapro.app.data.CurrencyType
import com.rifapro.app.data.NumberEntry
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.ReleaseInfo
import com.rifapro.app.data.RequestStatus
import com.rifapro.app.data.ThemeMode
import com.rifapro.app.data.TicketRequest
import com.rifapro.app.data.buildRaffleCsv
import com.rifapro.app.data.buildShareSummaryText
import com.rifapro.app.data.buildWinnerNotificationText
import com.rifapro.app.data.defaultEntries
import com.rifapro.app.data.generateAdminToken
import com.rifapro.app.data.generateShareCode
import com.rifapro.app.data.isNewerVersion
import com.rifapro.app.notifications.NotificationHelper
import com.rifapro.app.share.ShareImageGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data object UpToDate : UpdateUiState()
    data class Available(val release: ReleaseInfo) : UpdateUiState()
    data class Downloading(val release: ReleaseInfo, val downloaded: Long, val total: Long) : UpdateUiState()
    data class ReadyToInstall(val release: ReleaseInfo, val file: File) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

sealed class ShareCommand {
    data class Image(val file: File, val caption: String?) : ShareCommand()
    data class ImageToWhatsApp(val file: File, val phone: String, val caption: String) : ShareCommand()
    data class Text(val text: String, val title: String) : ShareCommand()
    data class FileExport(val file: File, val mimeType: String, val title: String) : ShareCommand()
    data class WhatsAppChat(val phone: String, val message: String) : ShareCommand()
}

class RifaViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RifaProApp
    private val repo = app.repository
    private val cloudSync = app.cloudSync
    private val updater = app.updater

    val dbState: StateFlow<AppDatabase> = repo.dbState
    val settings: StateFlow<AppSettings> = repo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings()
    )

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isGeneratingImage = MutableStateFlow(false)
    val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _shareCommands = MutableSharedFlow<ShareCommand>(extraBufferCapacity = 8)
    val shareCommands: SharedFlow<ShareCommand> = _shareCommands.asSharedFlow()

    init {
        // Silently check pending requests every 8 seconds while the app is open
        viewModelScope.launch {
            while (isActive) {
                refreshAllRequests(silent = true)
                delay(8_000L)
            }
        }
        // Silently check for app updates once at launch
        viewModelScope.launch {
            delay(2_500L)
            checkForUpdates(silentIfUpToDate = true)
        }
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index
    }

    fun openRequestsForRaffle(raffleId: String) {
        repo.mutateDatabase { it.copy(activeRaffleId = raffleId) }
        _selectedTab.value = 1
        refreshAllRequests(silent = true)
    }

    fun activeRaffle(db: AppDatabase = dbState.value): Raffle? {
        return db.raffles.find { it.id == db.activeRaffleId }
            ?: db.raffles.firstOrNull { !it.archived }
            ?: db.raffles.firstOrNull()
    }

    fun shareUrlFor(raffle: Raffle): String = cloudSync.shareUrlFor(raffle)

    fun switchRaffle(raffleId: String) {
        repo.mutateDatabase { it.copy(activeRaffleId = raffleId) }
        viewModelScope.launch {
            val r = activeRaffle()
            if (r != null && r.cloudSynced) fetchRequestsFor(r, silent = true)
        }
    }

    fun createOrUpdateRaffle(
        existingId: String?,
        title: String,
        description: String,
        prize: String,
        drawDate: String,
        currency: CurrencyType,
        ticketPrice: Double,
        organizerName: String,
        organizerPhone: String,
        paymentInfo: String,
        newImageUri: Uri?,
        removeImage: Boolean,
        syncNow: Boolean = true
    ) {
        viewModelScope.launch {
            val targetId = existingId ?: UUID.randomUUID().toString()
            val savedPath = when {
                newImageUri != null -> repo.saveRaffleImageFromUri(targetId, newImageUri)
                else -> null
            }

            var updatedRaffle: Raffle? = null
            var imageChanged = false

            repo.mutateDatabase { db ->
                if (existingId == null) {
                    val created = Raffle(
                        id = targetId,
                        title = title.trim(),
                        description = description.trim(),
                        prize = prize.trim(),
                        drawDate = drawDate.trim(),
                        currency = currency,
                        ticketPrice = ticketPrice.coerceAtLeast(0.0),
                        organizerName = organizerName.trim(),
                        organizerPhone = organizerPhone.trim(),
                        paymentInfo = paymentInfo.trim(),
                        imagePath = savedPath,
                        imageUpdatedAt = if (savedPath != null) System.currentTimeMillis() else 0L,
                        activityLog = listOf(ActivityEvent(message = "Rifa creada"))
                    )
                    updatedRaffle = created
                    imageChanged = savedPath != null
                    db.copy(
                        activeRaffleId = created.id,
                        raffles = listOf(created) + db.raffles
                    )
                } else {
                    val nextList = db.raffles.map { r ->
                        if (r.id != existingId) r else {
                            val nextImg = when {
                                removeImage -> {
                                    repo.deleteRaffleImage(r.imagePath)
                                    imageChanged = true
                                    null
                                }
                                savedPath != null -> {
                                    imageChanged = true
                                    savedPath
                                }
                                else -> r.imagePath
                            }
                            val edited = r.copy(
                                title = title.trim(),
                                description = description.trim(),
                                prize = prize.trim(),
                                drawDate = drawDate.trim(),
                                currency = currency,
                                ticketPrice = ticketPrice.coerceAtLeast(0.0),
                                organizerName = organizerName.trim(),
                                organizerPhone = organizerPhone.trim(),
                                paymentInfo = paymentInfo.trim(),
                                imagePath = nextImg,
                                imageUpdatedAt = if (imageChanged) System.currentTimeMillis() else r.imageUpdatedAt,
                                updatedAt = System.currentTimeMillis(),
                                activityLog = (listOf(ActivityEvent(message = "Datos de la rifa actualizados")) + r.activityLog).take(80)
                            )
                            updatedRaffle = edited
                            edited
                        }
                    }
                    db.copy(raffles = nextList)
                }
            }

            // Persist defaults for next raffle creation convenience
            repo.updateSettings { s ->
                s.copy(
                    defaultCurrency = currency,
                    defaultOrganizerName = organizerName.trim().ifBlank { s.defaultOrganizerName },
                    defaultOrganizerPhone = organizerPhone.trim().ifBlank { s.defaultOrganizerPhone },
                    defaultPaymentInfo = paymentInfo.trim().ifBlank { s.defaultPaymentInfo }
                )
            }

            emitMessage(if (existingId == null) "Rifa creada" else "Rifa actualizada")
            if (syncNow && updatedRaffle != null) {
                syncRaffleToCloud(updatedRaffle!!, includeImage = imageChanged, silent = true)
            }
        }
    }

    fun duplicateRaffle(raffle: Raffle) {
        val copy = raffle.copy(
            id = UUID.randomUUID().toString(),
            shareCode = generateShareCode(),
            adminToken = generateAdminToken(),
            title = "${raffle.title} (Copia)",
            cloudSynced = false,
            lastSyncedAt = 0L,
            lastImageSyncedAt = 0L,
            winnerNumber = null,
            winnerDrawnAt = null,
            archived = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            entries = defaultEntries(),
            activityLog = listOf(ActivityEvent(message = "Rifa duplicada"))
        )
        repo.mutateDatabase { db ->
            db.copy(activeRaffleId = copy.id, raffles = listOf(copy) + db.raffles)
        }
        emitMessage("Rifa duplicada con números en 00–99 libres")
    }

    fun toggleArchiveRaffle(raffleId: String) {
        var nowArchived: Boolean? = null
        repo.mutateDatabase { db ->
            val next = db.raffles.map { r ->
                if (r.id == raffleId) {
                    val arch = !r.archived
                    nowArchived = arch
                    r.copy(
                        archived = arch,
                        updatedAt = System.currentTimeMillis(),
                        activityLog = (listOf(ActivityEvent(message = if (arch) "Rifa movida a Almacenadas / Realizadas" else "Rifa restaurada a Activas")) + r.activityLog).take(80)
                    )
                } else r
            }
            val active = if (db.activeRaffleId == raffleId && nowArchived == true) {
                next.firstOrNull { !it.archived }?.id ?: raffleId
            } else {
                db.activeRaffleId
            }
            db.copy(activeRaffleId = active ?: next.firstOrNull()?.id, raffles = next)
        }
        nowArchived?.let { arch ->
            emitMessage(
                if (arch) "Rifa enviada a Almacenadas / Realizadas"
                else "Rifa restaurada a Activas"
            )
        }
    }

    fun deleteRaffle(raffle: Raffle) {
        viewModelScope.launch {
            repo.deleteRaffleImage(raffle.imagePath)
            if (raffle.cloudSynced) {
                cloudSync.deleteRaffle(raffle)
            }
            repo.mutateDatabase { db ->
                val remaining = db.raffles.filterNot { it.id == raffle.id }
                val nextActive = if (db.activeRaffleId == raffle.id) {
                    remaining.firstOrNull { !it.archived }?.id ?: remaining.firstOrNull()?.id
                } else db.activeRaffleId
                db.copy(
                    activeRaffleId = nextActive,
                    raffles = remaining,
                    cachedRequests = db.cachedRequests - raffle.id
                )
            }
            emitMessage("Rifa eliminada")
        }
    }

    fun updateNumbers(
        raffleId: String,
        numbers: Collection<String>,
        status: NumberStatus,
        buyerName: String,
        buyerPhone: String,
        note: String
    ) {
        val now = System.currentTimeMillis()
        val numsSet = numbers.toSet()
        var updatedRaffle: Raffle? = null
        repo.mutateDatabase { db ->
            val nextList = db.raffles.map { r ->
                if (r.id != raffleId) r else {
                    val nextEntries = r.entries.map { e ->
                        if (e.number !in numsSet) e else {
                            if (status == NumberStatus.FREE) {
                                NumberEntry(number = e.number, status = NumberStatus.FREE, updatedAt = now)
                            } else {
                                NumberEntry(
                                    number = e.number,
                                    status = status,
                                    buyerName = buyerName.trim(),
                                    buyerPhone = buyerPhone.trim(),
                                    note = note.trim(),
                                    updatedAt = now,
                                    paidAt = if (status == NumberStatus.PAID) (e.paidAt ?: now) else null
                                )
                            }
                        }
                    }
                    val labelNums = numsSet.sorted().joinToString(", ")
                    val logMsg = when (status) {
                        NumberStatus.FREE -> "Liberado: #$labelNums"
                        NumberStatus.RESERVED -> "Reservado #$labelNums → ${buyerName.trim()}"
                        NumberStatus.PAID -> "Pagado #$labelNums → ${buyerName.trim()}"
                    }
                    val updated = r.copy(
                        entries = nextEntries,
                        updatedAt = now,
                        activityLog = (listOf(ActivityEvent(message = logMsg)) + r.activityLog).take(80)
                    )
                    updatedRaffle = updated
                    updated
                }
            }
            db.copy(raffles = nextList)
        }
        updatedRaffle?.let { r ->
            if (r.cloudSynced) {
                viewModelScope.launch {
                    syncRaffleToCloud(r, includeImage = false, silent = true)
                }
            }
        }
    }

    fun markBuyerAllPaid(raffleId: String, buyer: BuyerSummary) {
        val nums = buyer.reservedNumbers
        if (nums.isEmpty()) return
        updateNumbers(
            raffleId = raffleId,
            numbers = nums,
            status = NumberStatus.PAID,
            buyerName = buyer.name,
            buyerPhone = buyer.phone,
            note = "Pago confirmado"
        )
        emitMessage("${buyer.name}: ${nums.size} número(s) marcados como pagados")
    }

    fun recordWinner(raffleId: String, winnerNumber: String, methodLabel: String) {
        val now = System.currentTimeMillis()
        var updatedRaffle: Raffle? = null
        repo.mutateDatabase { db ->
            val next = db.raffles.map { r ->
                if (r.id != raffleId) r else {
                    val owner = r.entryFor(winnerNumber).buyerName.ifBlank { "Sin comprador" }
                    val updated = r.copy(
                        winnerNumber = winnerNumber,
                        winnerDrawnAt = now,
                        updatedAt = now,
                        activityLog = (listOf(
                            ActivityEvent(message = "🏆 Ganador #$winnerNumber ($owner) · $methodLabel")
                        ) + r.activityLog).take(80)
                    )
                    updatedRaffle = updated
                    updated
                }
            }
            db.copy(raffles = next)
        }
        updatedRaffle?.let { r ->
            if (r.cloudSynced) {
                viewModelScope.launch { syncRaffleToCloud(r, includeImage = false, silent = true) }
            }
        }
    }

    fun syncRaffleToCloud(
        raffle: Raffle,
        includeImage: Boolean = false,
        silent: Boolean = false,
        onDone: ((Result<String>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val shouldSendImg = includeImage ||
                    (raffle.imagePath != null && raffle.imageUpdatedAt > raffle.lastImageSyncedAt) ||
                    (raffle.imagePath == null && raffle.lastImageSyncedAt > 0L)
                val imgBase64 = if (shouldSendImg) {
                    repo.encodeImageForCloud(raffle.imagePath)
                } else null

                val result = cloudSync.syncRaffle(raffle, imgBase64)
                if (result.isSuccess) {
                    val now = System.currentTimeMillis()
                    repo.mutateDatabase { db ->
                        db.copy(
                            raffles = db.raffles.map { r ->
                                if (r.id != raffle.id) r else r.copy(
                                    cloudSynced = true,
                                    lastSyncedAt = now,
                                    lastImageSyncedAt = if (shouldSendImg) r.imageUpdatedAt else r.lastImageSyncedAt
                                )
                            }
                        )
                    }
                    if (!silent) emitMessage("Enlace en vivo actualizado")
                } else if (!silent) {
                    emitMessage(result.exceptionOrNull()?.message ?: "No se pudo sincronizar")
                }
                onDone?.invoke(result)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun refreshAllRequests(silent: Boolean = false) {
        viewModelScope.launch {
            val db = repo.getCurrentDatabase()
            val synced = db.raffles.filter { it.cloudSynced && !it.archived }
            if (synced.isEmpty()) {
                if (!silent) emitMessage("Sincroniza una rifa primero para recibir solicitudes")
                return@launch
            }
            if (!silent) _isSyncing.value = true
            try {
                var totalNew = 0
                for (r in synced) {
                    totalNew += fetchRequestsFor(r, silent = true)
                }
                if (!silent) {
                    emitMessage(
                        if (totalNew > 0) "¡$totalNew nueva(s) solicitud(es)!"
                        else "Solicitudes al día"
                    )
                }
            } finally {
                if (!silent) _isSyncing.value = false
            }
        }
    }

    private suspend fun fetchRequestsFor(raffle: Raffle, silent: Boolean): Int {
        val fetched = cloudSync.fetchRequests(raffle).getOrNull() ?: return 0
        val currentSeen = repo.getCurrentDatabase().seenRequestIds
        val unseenPending = fetched.filter {
            it.status == RequestStatus.PENDING && it.id !in currentSeen
        }
        repo.mutateDatabase { db ->
            db.copy(
                cachedRequests = db.cachedRequests + (raffle.id to fetched),
                seenRequestIds = db.seenRequestIds + unseenPending.map { it.id }
            )
        }
        if (unseenPending.isNotEmpty()) {
            if (settings.value.notificationsEnabled) {
                NotificationHelper.showNewRequestsNotification(app, raffle, unseenPending)
            }
            if (silent) {
                val r = unseenPending.first()
                emitMessage("🔔 ${r.buyerName} solicitó #${r.numbers.joinToString(", ")}")
            }
        }
        return unseenPending.size
    }

    fun resolveRequest(raffle: Raffle, req: TicketRequest, action: RequestStatus) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = cloudSync.resolveRequest(raffle, req.id, action)
                if (res.isFailure) {
                    emitMessage(res.exceptionOrNull()?.message ?: "Error al procesar solicitud")
                    return@launch
                }
                val now = System.currentTimeMillis()
                repo.mutateDatabase { db ->
                    val nextReqs = db.cachedRequests[raffle.id].orEmpty().map { item ->
                        if (item.id == req.id) item.copy(status = action, resolvedAt = now) else item
                    }
                    val nextRaffles = db.raffles.map { r ->
                        if (r.id != raffle.id) r else {
                            if (action == RequestStatus.APPROVED_RESERVED || action == RequestStatus.APPROVED_PAID) {
                                val newStatus = if (action == RequestStatus.APPROVED_PAID) NumberStatus.PAID else NumberStatus.RESERVED
                                val numsSet = req.numbers.toSet()
                                val nextEntries = r.entries.map { e ->
                                    if (e.number !in numsSet) e else NumberEntry(
                                        number = e.number,
                                        status = newStatus,
                                        buyerName = req.buyerName,
                                        buyerPhone = req.buyerPhone,
                                        note = req.note,
                                        updatedAt = now,
                                        paidAt = if (newStatus == NumberStatus.PAID) now else null
                                    )
                                }
                                val label = if (newStatus == NumberStatus.PAID) "Pagado" else "Reservado"
                                r.copy(
                                    entries = nextEntries,
                                    updatedAt = now,
                                    activityLog = (listOf(
                                        ActivityEvent(message = "Solicitud aprobada ($label): #${req.numbers.joinToString(", ")} → ${req.buyerName}")
                                    ) + r.activityLog).take(80)
                                )
                            } else {
                                r.copy(
                                    updatedAt = now,
                                    activityLog = (listOf(
                                        ActivityEvent(message = "Solicitud rechazada: #${req.numbers.joinToString(", ")} (${req.buyerName})")
                                    ) + r.activityLog).take(80)
                                )
                            }
                        }
                    }
                    db.copy(
                        raffles = nextRaffles,
                        cachedRequests = db.cachedRequests + (raffle.id to nextReqs)
                    )
                }
                val msg = when (action) {
                    RequestStatus.APPROVED_RESERVED -> "Agregado como reservado"
                    RequestStatus.APPROVED_PAID -> "Agregado como pagado"
                    else -> "Solicitud rechazada"
                }
                emitMessage(msg)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun shareAvailableImage(raffle: Raffle, darkCard: Boolean) {
        emitMessage("Generando imagen...")
        viewModelScope.launch {
            _isGeneratingImage.value = true
            try {
                val url = if (raffle.cloudSynced) shareUrlFor(raffle) else null
                val file = ShareImageGenerator.generateAvailableNumbersCard(app, raffle, url, darkCard)
                val caption = buildShareSummaryText(raffle, url)
                _shareCommands.emit(ShareCommand.Image(file, caption))
            } catch (e: Throwable) {
                emitMessage("No se pudo generar la imagen: ${e.message}")
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun shareBuyerReceipt(raffle: Raffle, buyer: BuyerSummary, darkCard: Boolean) {
        viewModelScope.launch {
            _isGeneratingImage.value = true
            try {
                val file = ShareImageGenerator.generateBuyerReceiptCard(app, raffle, buyer, darkCard)
                _shareCommands.emit(
                    ShareCommand.Image(file, "Comprobante de ${buyer.name} · ${raffle.title}")
                )
            } catch (e: Throwable) {
                emitMessage("No se pudo generar el comprobante: ${e.message}")
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun shareWinnerCard(raffle: Raffle, winnerNumber: String) {
        viewModelScope.launch {
            _isGeneratingImage.value = true
            try {
                val file = ShareImageGenerator.generateWinnerCard(app, raffle, winnerNumber)
                val caption = buildWinnerNotificationText(raffle, winnerNumber)
                _shareCommands.emit(ShareCommand.Image(file, caption))
            } catch (e: Throwable) {
                emitMessage("Error al generar tarjeta: ${e.message}")
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun notifyWinnerByWhatsApp(raffle: Raffle, winnerNumber: String, includeImage: Boolean) {
        val entry = raffle.entryFor(winnerNumber)
        val caption = buildWinnerNotificationText(raffle, winnerNumber)
        if (!includeImage) {
            _shareCommands.tryEmit(ShareCommand.WhatsAppChat(entry.buyerPhone, caption))
            return
        }
        viewModelScope.launch {
            _isGeneratingImage.value = true
            try {
                val file = ShareImageGenerator.generateWinnerCard(app, raffle, winnerNumber)
                _shareCommands.emit(
                    ShareCommand.ImageToWhatsApp(file, entry.buyerPhone, caption)
                )
            } catch (e: Throwable) {
                emitMessage("Error al generar tarjeta del ganador: ${e.message}")
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun syncAndShareLink(raffle: Raffle, copyOnly: Boolean = false) {
        val url = shareUrlFor(raffle)
        if (copyOnly) {
            ShareImageGenerator.copyToClipboard(app, "Enlace RifaPro", url)
            emitMessage("Enlace copiado")
        } else {
            emitMessage("Sincronizando enlace para compartir...")
        }
        syncRaffleToCloud(raffle, includeImage = false, silent = true) { result ->
            if (result.isSuccess) {
                val finalUrl = result.getOrDefault(url)
                if (copyOnly) {
                    ShareImageGenerator.copyToClipboard(app, "Enlace RifaPro", finalUrl)
                    emitMessage("Enlace sincronizado y copiado")
                } else {
                    val text = buildShareSummaryText(raffle, finalUrl)
                    _shareCommands.tryEmit(ShareCommand.Text(text, "Compartir enlace de rifa"))
                }
            } else {
                // Even if offline, let user share the link text directly with a clear notice
                if (!copyOnly) {
                    val text = buildShareSummaryText(raffle, url)
                    _shareCommands.tryEmit(ShareCommand.Text(text, "Compartir enlace de rifa"))
                }
                emitMessage(result.exceptionOrNull()?.message ?: "Sin conexión para sincronizar el enlace")
            }
        }
    }

    fun exportRaffleCsv(raffle: Raffle) {
        viewModelScope.launch {
            runCatching {
                val csv = buildRaffleCsv(raffle)
                val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                val safeName = raffle.title.filter(Char::isLetterOrDigit).ifBlank { "rifa" }.take(20)
                val file = File(dir, "${safeName}_numeros.csv")
                file.writeText(csv, Charsets.UTF_8)
                _shareCommands.emit(ShareCommand.FileExport(file, "text/csv", "Exportar CSV"))
            }.onFailure {
                emitMessage("Error al exportar CSV")
            }
        }
    }

    fun exportBackupJson() {
        viewModelScope.launch {
            runCatching {
                val jsonText = repo.exportFullBackupJson()
                val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                val file = File(dir, "rifapro_respaldo.json")
                file.writeText(jsonText, Charsets.UTF_8)
                _shareCommands.emit(
                    ShareCommand.FileExport(file, "application/json", "Exportar respaldo RifaPro")
                )
            }.onFailure {
                emitMessage("Error al exportar respaldo")
            }
        }
    }

    fun importBackupJson(rawJson: String) {
        val result = repo.importFullBackupJson(rawJson)
        result.onSuccess { count ->
            emitMessage("Respaldo restaurado ($count rifas)")
        }.onFailure {
            emitMessage("Respaldo inválido: ${it.message}")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.updateSettings { it.copy(themeMode = mode) } }
    }

    fun cycleThemeQuick() {
        val next = when (settings.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun setShareCardDark(dark: Boolean) {
        viewModelScope.launch { repo.updateSettings { it.copy(shareCardDarkTheme = dark) } }
    }

    fun setDefaultCurrency(currency: CurrencyType) {
        viewModelScope.launch { repo.updateSettings { it.copy(defaultCurrency = currency) } }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateSettings { it.copy(notificationsEnabled = enabled) }
            NotificationHelper.scheduleBackgroundSync(app, enabled)
        }
    }

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        viewModelScope.launch {
            if (!silentIfUpToDate) _updateState.value = UpdateUiState.Checking
            val result = updater.checkForUpdate()
            result.onSuccess { release ->
                if (release != null && release.downloadUrl.isNotBlank() &&
                    isNewerVersion(release.version, BuildConfig.VERSION_NAME)
                ) {
                    _updateState.value = UpdateUiState.Available(release)
                } else {
                    _updateState.value = if (silentIfUpToDate) UpdateUiState.Idle else UpdateUiState.UpToDate
                    if (!silentIfUpToDate) emitMessage("Ya tienes la última versión (v${BuildConfig.VERSION_NAME})")
                }
            }.onFailure { err ->
                if (!silentIfUpToDate) {
                    _updateState.value = UpdateUiState.Error(err.message ?: "No se pudo verificar actualizaciones")
                }
            }
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        viewModelScope.launch {
            _updateState.value = UpdateUiState.Downloading(release, 0L, release.apkSize)
            val result = updater.downloadApk(release) { downloaded, total ->
                _updateState.value = UpdateUiState.Downloading(release, downloaded, total)
            }
            result.onSuccess { file ->
                _updateState.value = UpdateUiState.ReadyToInstall(release, file)
                triggerInstall(file)
            }.onFailure { err ->
                _updateState.value = UpdateUiState.Error(err.message ?: "Error al descargar la actualización")
            }
        }
    }

    fun triggerInstall(apkFile: File) {
        if (!updater.canInstallPackages()) {
            emitMessage("Permite 'Instalar apps desconocidas' para RifaPro y vuelve a tocar Instalar")
            updater.openInstallPermissionSettings()
            return
        }
        updater.installApk(apkFile).onFailure {
            emitMessage("No se pudo abrir el instalador: ${it.message}")
        }
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}
