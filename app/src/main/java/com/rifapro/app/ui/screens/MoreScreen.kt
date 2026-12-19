package com.rifapro.app.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rifapro.app.BuildConfig
import com.rifapro.app.data.AppSettings
import com.rifapro.app.data.CurrencyType
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.ThemeMode
import com.rifapro.app.data.formatMoney
import com.rifapro.app.data.formatTimestamp
import com.rifapro.app.notifications.NotificationHelper
import com.rifapro.app.ui.UpdateUiState
import com.rifapro.app.ui.theme.RifaTheme

@Composable
fun MoreScreen(
    activeRaffle: Raffle?,
    allRaffles: List<Raffle>,
    settings: AppSettings,
    updateState: UpdateUiState,
    onCreateRaffle: () -> Unit,
    onSwitchRaffle: (String) -> Unit,
    onDuplicateRaffle: (Raffle) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDeleteRaffle: (Raffle) -> Unit,
    onOpenDraw: (Raffle) -> Unit,
    onNotifyWinner: (Raffle, String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDefaultCurrency: (CurrencyType) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackupJson: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallReadyUpdate: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantic = RifaTheme.colors
    var rafflePendingDelete by remember { mutableStateOf<Raffle?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showStoredTab by remember { mutableStateOf(false) }

    val activeList = remember(allRaffles) { allRaffles.filter { !it.archived } }
    val storedList = remember(allRaffles) { allRaffles.filter { it.archived } }

    val backupPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { onImportBackupJson(it) }
        }
    }

    if (rafflePendingDelete != null) {
        val target = rafflePendingDelete!!
        AlertDialog(
            onDismissRequest = { rafflePendingDelete = null },
            title = { Text("¿Eliminar rifa?") },
            text = { Text("Se eliminará \"${target.title}\" junto con todos sus números y su enlace compartido.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRaffle(target)
                        rafflePendingDelete = null
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { rafflePendingDelete = null }) { Text("Cancelar") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // OTA Update Card
        item(key = "updates") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Actualización de la app", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Versión instalada: v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    when (updateState) {
                        is UpdateUiState.Idle, is UpdateUiState.UpToDate -> {
                            if (updateState is UpdateUiState.UpToDate) {
                                Text(
                                    "✓ Estás usando la última versión disponible.",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Button(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Buscar actualización")
                            }
                        }
                        is UpdateUiState.Checking -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Buscando nueva versión en GitHub...")
                            }
                        }
                        is UpdateUiState.Available -> {
                            val rel = updateState.release
                            val mb = if (rel.apkSize > 0) String.format("%.1f MB", rel.apkSize / 1_048_576f) else ""
                            Text(
                                "¡Nueva versión disponible: ${rel.tagName}! ${if (mb.isNotEmpty()) "($mb)" else ""}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (rel.notes.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    rel.notes.take(260),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onDownloadUpdate, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Descargar e instalar ${rel.tagName}")
                            }
                        }
                        is UpdateUiState.Downloading -> {
                            val frac = if (updateState.total > 0) {
                                (updateState.downloaded.toFloat() / updateState.total.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val pct = (frac * 100).toInt()
                            val dlMb = String.format("%.1f", updateState.downloaded / 1_048_576f)
                            val totMb = if (updateState.total > 0) String.format("%.1f MB", updateState.total / 1_048_576f) else "..."
                            Text("Descargando actualización: $pct% ($dlMb / $totMb)")
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is UpdateUiState.ReadyToInstall -> {
                            Text(
                                "Descarga completa (${updateState.release.tagName}). Toca para actualizar sin perder tus rifas.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onInstallReadyUpdate, modifier = Modifier.fillMaxWidth()) {
                                Text("Instalar ahora")
                            }
                        }
                        is UpdateUiState.Error -> {
                            Text(
                                updateState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                                Text("Reintentar")
                            }
                        }
                    }
                }
            }
        }

        // Active Raffle Tools & Stats
        if (activeRaffle != null) {
            item(key = "draw_stats") {
                val stats = activeRaffle.stats()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Resumen · ${activeRaffle.title}", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        StatLine("Recaudado (Pagados)", formatMoney(stats.collectedAmount, activeRaffle.currency), MaterialTheme.colorScheme.primary)
                        StatLine("Por cobrar (Reservados)", formatMoney(stats.pendingAmount, activeRaffle.currency), semantic.reservedFg)
                        StatLine("Disponible por vender", formatMoney(stats.availableAmount, activeRaffle.currency), MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        StatLine("Potencial total (100)", formatMoney(stats.totalPotential, activeRaffle.currency), MaterialTheme.colorScheme.onSurface)

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { onOpenDraw(activeRaffle) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir ruleta / Sorteo ganador")
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { showHistory = !showHistory },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (showHistory) "Ocultar historial" else "Ver historial de actividad")
                        }

                        if (showHistory) {
                            Spacer(Modifier.height(10.dp))
                            activeRaffle.activityLog.take(15).forEach { ev ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        ev.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        formatTimestamp(ev.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Defaults Settings
        item(key = "settings") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Apariencia", style = MaterialTheme.typography.titleMedium)
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                label = { Text(mode.displayName, fontSize = 11.5.sp, maxLines = 1) }
                            )
                        }
                    }

                    HorizontalDivider()

                    Text("Moneda por defecto", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        CurrencyType.entries.forEachIndexed { idx, cur ->
                            SegmentedButton(
                                selected = settings.defaultCurrency == cur,
                                onClick = { onSetDefaultCurrency(cur) },
                                shape = SegmentedButtonDefaults.itemShape(idx, CurrencyType.entries.size),
                                label = { Text(cur.displayName, fontSize = 11.5.sp, maxLines = 1) }
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Notificaciones de solicitudes", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Avisa cuando alguien pide números desde tu enlace",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enabled ->
                                onSetNotifications(enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    onRequestNotificationPermission()
                                }
                            }
                        )
                    }
                }
            }
        }

        // My Raffles Manager (Activas vs Almacenadas / Realizadas folder)
        item(key = "raffles_mgr") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Mis rifas (${allRaffles.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        TextButton(onClick = onCreateRaffle) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nueva")
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showStoredTab,
                            onClick = { showStoredTab = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            label = { Text("Activas (${activeList.size})", maxLines = 1, fontSize = 12.sp) }
                        )
                        SegmentedButton(
                            selected = showStoredTab,
                            onClick = { showStoredTab = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            label = { Text("Realizadas (${storedList.size})", maxLines = 1, fontSize = 12.sp) }
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    val shownList = if (showStoredTab) storedList else activeList
                    if (shownList.isEmpty()) {
                        Text(
                            text = if (showStoredTab) {
                                "Aquí aparecerán tus rifas terminadas cuando pulses 'Mandar a realizadas / almacenar'."
                            } else {
                                "No tienes rifas activas. Toca 'Nueva' para crear una."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        shownList.forEach { r ->
                            val isActive = r.id == activeRaffle?.id
                            val st = r.stats()
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSwitchRaffle(r.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = r.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    val winnerSuffix = if (r.winnerNumber != null) " · 🏆 #${r.winnerNumber}" else ""
                                    Text(
                                        "${st.freeCount} libres · ${formatMoney(st.collectedAmount, r.currency)} cobrado$winnerSuffix",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (r.winnerNumber != null) {
                                    IconButton(onClick = { onNotifyWinner(r, r.winnerNumber) }) {
                                        Icon(
                                            Icons.Rounded.Message,
                                            contentDescription = "Notificar ganador",
                                            tint = semantic.whatsapp,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { onDuplicateRaffle(r) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onToggleArchive(r.id) }) {
                                    Icon(
                                        if (r.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                        contentDescription = if (r.archived) "Restaurar a activas" else "Mandar a realizadas",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { rafflePendingDelete = r }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Eliminar",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Backup & Restore
        item(key = "backup") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Respaldo de datos", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar JSON")
                        }
                        OutlinedButton(
                            onClick = { backupPicker.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restaurar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor)
    }
}
