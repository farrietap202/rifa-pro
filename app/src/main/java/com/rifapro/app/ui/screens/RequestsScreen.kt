package com.rifapro.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.RequestStatus
import com.rifapro.app.data.TicketRequest
import com.rifapro.app.data.formatMoneyByCode
import com.rifapro.app.data.formatTimestamp
import com.rifapro.app.share.ShareImageGenerator
import com.rifapro.app.ui.theme.RifaTheme

@Composable
fun RequestsScreen(
    raffle: Raffle?,
    requests: List<TicketRequest>,
    isSyncing: Boolean,
    onRefresh: () -> Unit,
    onShareLink: (Raffle) -> Unit,
    onResolve: (Raffle, TicketRequest, RequestStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    if (raffle == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Crea o selecciona una rifa primero",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val pending = requests.filter { it.status == RequestStatus.PENDING }
    val resolved = requests.filter { it.status != RequestStatus.PENDING }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Solicitudes del enlace", style = MaterialTheme.typography.titleLarge)
                    Text(
                        raffle.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isSyncing
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Actualizar")
                }
            }
        }

        if (!raffle.cloudSynced) {
            item(key = "not_synced") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Activa tu enlace interactivo",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Comparte el enlace de esta rifa para que las personas elijan sus números y recibas aquí sus solicitudes con notificación instantánea.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { onShareLink(raffle) }) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Publicar y compartir enlace")
                        }
                    }
                }
            }
        }

        if (pending.isEmpty() && raffle.cloudSynced) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RifaTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("📬", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("No hay solicitudes pendientes", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Cuando alguien elija números desde tu enlace compartido aparecerán aquí automáticamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            item(key = "pending_title") {
                Text(
                    "Pendientes (${pending.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(pending, key = { it.id }) { req ->
                RequestCard(
                    raffle = raffle,
                    request = req,
                    onResolve = { action -> onResolve(raffle, req, action) }
                )
            }
        }

        if (resolved.isNotEmpty()) {
            item(key = "resolved_title") {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Historial reciente (${resolved.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(resolved.take(25), key = { it.id }) { req ->
                RequestCard(
                    raffle = raffle,
                    request = req,
                    onResolve = { action -> onResolve(raffle, req, action) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestCard(
    raffle: Raffle,
    request: TicketRequest,
    onResolve: (RequestStatus) -> Unit
) {
    val context = LocalContext.current
    val semantic = RifaTheme.colors
    val isPending = request.status == RequestStatus.PENDING

    val conflicts = if (isPending) {
        request.numbers.filter { raffle.entryFor(it).status != NumberStatus.FREE }
    } else emptyList()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isPending) 1.5.dp else 1.dp,
            color = if (isPending) MaterialTheme.colorScheme.primary else semantic.cardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(request.buyerName, style = MaterialTheme.typography.titleMedium)
                    if (request.buyerPhone.isNotBlank()) {
                        Text(
                            request.buyerPhone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        formatTimestamp(request.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatMoneyByCode(request.totalAmount, request.currency),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val (badgeTxt, badgeBg, badgeFg) = when (request.status) {
                        RequestStatus.PENDING -> Triple("PENDIENTE", semantic.requestedBg, semantic.requestedFg)
                        RequestStatus.APPROVED_RESERVED -> Triple("RESERVADO", semantic.reservedBg, semantic.reservedFg)
                        RequestStatus.APPROVED_PAID -> Triple("PAGADO", semantic.paidBg, semantic.paidFg)
                        RequestStatus.REJECTED -> Triple("RECHAZADA", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg
                    ) {
                        Text(
                            badgeTxt,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                request.numbers.forEach { n ->
                    val isConf = n in conflicts
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isConf) semantic.paidBg else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "#$n",
                            fontWeight = FontWeight.Bold,
                            color = if (isConf) semantic.paidFg else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (request.note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nota: ${request.note}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (conflicts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = semantic.paidFg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Atención: #${conflicts.joinToString(", ")} ya está ocupado.",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.paidFg
                    )
                }
            }

            if (request.buyerPhone.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        val msg = "Hola ${request.buyerName}! Recibí tu solicitud en RifaPro por los números " +
                            "*${request.numbers.joinToString(", ")}* para *${raffle.title}*."
                        ShareImageGenerator.openWhatsApp(context, request.buyerPhone, msg)
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Message, contentDescription = null, tint = semantic.whatsapp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Escribir por WhatsApp", color = semantic.whatsapp)
                }
            }

            if (isPending) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onResolve(RequestStatus.APPROVED_RESERVED) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.reservedBg,
                            contentColor = semantic.reservedFg
                        ),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reservado", maxLines = 1)
                    }
                    Button(
                        onClick = { onResolve(RequestStatus.APPROVED_PAID) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pagado", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { onResolve(RequestStatus.REJECTED) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rechazar")
                }
            }
        }
    }
}
