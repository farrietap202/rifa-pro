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
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.rifapro.app.data.BuyerSummary
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.formatMoney
import com.rifapro.app.share.ShareImageGenerator
import com.rifapro.app.ui.theme.RifaTheme
import java.util.Locale

@Composable
fun BuyersScreen(
    raffle: Raffle?,
    onMarkAllPaid: (Raffle, BuyerSummary) -> Unit,
    onShareReceipt: (Raffle, BuyerSummary) -> Unit,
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

    var query by remember(raffle.id) { mutableStateOf("") }
    val allBuyers = remember(raffle.entries, raffle.ticketPrice) { raffle.buyerSummaries() }
    val buyers = remember(allBuyers, query) {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) allBuyers else allBuyers.filter { b ->
            b.name.lowercase(Locale.getDefault()).contains(q) ||
                b.phone.contains(q) ||
                b.numbers.any { it.contains(q) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Compradores (${allBuyers.size})", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar por nombre, teléfono o número...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Limpiar")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (buyers.isEmpty()) {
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
                        Text("👥", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("Aún no hay compradores", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Asigna números en la pestaña Rifa para llevar el control por persona.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(buyers, key = { "${raffle.id}_${it.name}" }) { buyer ->
            BuyerCard(
                raffle = raffle,
                buyer = buyer,
                onMarkAllPaid = { onMarkAllPaid(raffle, buyer) },
                onShareReceipt = { onShareReceipt(raffle, buyer) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuyerCard(
    raffle: Raffle,
    buyer: BuyerSummary,
    onMarkAllPaid: () -> Unit,
    onShareReceipt: () -> Unit
) {
    val context = LocalContext.current
    val semantic = RifaTheme.colors
    val hasPending = buyer.reservedNumbers.isNotEmpty()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(buyer.name, style = MaterialTheme.typography.titleMedium)
                    if (buyer.phone.isNotBlank()) {
                        Text(
                            buyer.phone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "${buyer.numbers.size} número(s) · Total ${formatMoney(buyer.grandTotal, raffle.currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasPending) semantic.reservedBg else semantic.freeBg
                ) {
                    Text(
                        text = if (hasPending) "Debe ${formatMoney(buyer.reservedTotal, raffle.currency)}"
                        else "Al día",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasPending) semantic.reservedFg else semantic.freeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                buyer.numbers.forEach { n ->
                    val isPaid = n in buyer.paidNumbers
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isPaid) semantic.paidBg else semantic.reservedBg
                    ) {
                        Text(
                            text = if (isPaid) "#$n ✓" else "#$n",
                            fontWeight = FontWeight.Bold,
                            color = if (isPaid) semantic.paidFg else semantic.reservedFg,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasPending) {
                    Button(
                        onClick = onMarkAllPaid,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Marcar pagado", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onShareReceipt,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 9.dp)
                ) {
                    Icon(Icons.Rounded.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Comprobante", maxLines = 1)
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    val msg = if (hasPending) {
                        "Hola ${buyer.name}! Te recuerdo tus números reservados en *${raffle.title}*: " +
                            "*${buyer.reservedNumbers.joinToString(", ")}* " +
                            "(total pendiente: *${formatMoney(buyer.reservedTotal, raffle.currency)}*)." +
                            if (raffle.paymentInfo.isNotBlank()) "\nPago: ${raffle.paymentInfo}" else ""
                    } else {
                        "Hola ${buyer.name}! Gracias por participar en *${raffle.title}*. " +
                            "Tus números pagados son: *${buyer.paidNumbers.joinToString(", ")}*. ¡Mucha suerte!"
                    }
                    ShareImageGenerator.openWhatsApp(context, buyer.phone, msg)
                },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Message, contentDescription = null, tint = semantic.whatsapp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (hasPending) "Recordar pago por WhatsApp" else "Enviar mensaje por WhatsApp",
                    color = semantic.whatsapp
                )
            }
        }
    }
}
