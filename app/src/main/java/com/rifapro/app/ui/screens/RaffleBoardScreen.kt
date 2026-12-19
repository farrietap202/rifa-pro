package com.rifapro.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.ViewComfy
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rifapro.app.data.NumberEntry
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.RequestStatus
import com.rifapro.app.data.TicketRequest
import com.rifapro.app.data.formatMoney
import com.rifapro.app.ui.theme.RifaTheme
import java.io.File
import java.util.Locale

enum class GridFilter(val label: String) {
    ALL("Todos"),
    FREE("Libres"),
    RESERVED("Reservados"),
    PAID("Pagados")
}

@Composable
fun RaffleBoardScreen(
    raffle: Raffle?,
    pendingRequests: List<TicketRequest>,
    onCreateRaffle: () -> Unit,
    onEditRaffle: (Raffle) -> Unit,
    onShareRaffle: (Raffle) -> Unit,
    onOpenDraw: (Raffle) -> Unit,
    onNotifyWinner: (Raffle, String) -> Unit,
    onToggleArchive: (Raffle) -> Unit,
    onOpenRequests: () -> Unit,
    onEditNumbers: (numbers: List<String>, initialEntry: NumberEntry?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (raffle == null) {
        EmptyRafflesState(onCreateRaffle = onCreateRaffle, modifier = modifier)
        return
    }

    val semantic = RifaTheme.colors
    val stats = remember(raffle.entries, raffle.ticketPrice) { raffle.stats() }
    val pendingRequestedNumbers = remember(pendingRequests) {
        pendingRequests
            .filter { it.status == RequestStatus.PENDING }
            .flatMap { it.numbers }
            .toSet()
    }

    var searchQuery by remember(raffle.id) { mutableStateOf("") }
    var filter by remember(raffle.id) { mutableStateOf(GridFilter.ALL) }
    var compact10 by remember { mutableStateOf(false) }
    var multiSelectMode by remember(raffle.id) { mutableStateOf(false) }
    var selectedNums by remember(raffle.id) { mutableStateOf(setOf<String>()) }

    val filteredNumbers = remember(raffle.entries, searchQuery, filter) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        raffle.entries.filter { e ->
            val matchFilter = when (filter) {
                GridFilter.ALL -> true
                GridFilter.FREE -> e.status == NumberStatus.FREE
                GridFilter.RESERVED -> e.status == NumberStatus.RESERVED
                GridFilter.PAID -> e.status == NumberStatus.PAID
            }
            val matchQuery = if (q.isEmpty()) true else {
                e.number.contains(q) ||
                    e.buyerName.lowercase(Locale.getDefault()).contains(q) ||
                    e.buyerPhone.contains(q)
            }
            matchFilter && matchQuery
        }.map { it.number }.toSet()
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Card with Optional Photo
            item(key = "hero") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        if (!raffle.imagePath.isNullOrBlank() && File(raffle.imagePath).exists()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(155.dp)
                            ) {
                                AsyncImage(
                                    model = File(raffle.imagePath),
                                    contentDescription = raffle.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                            )
                                        )
                                )
                                Text(
                                    text = raffle.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(14.dp)
                                )
                                IconButton(
                                    onClick = { onEditRaffle(raffle) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.5f))
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar rifa", tint = Color.White)
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(14.dp)) {
                            if (raffle.imagePath.isNullOrBlank() || !File(raffle.imagePath).exists()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = raffle.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onEditRaffle(raffle) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Editar rifa")
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${formatMoney(raffle.ticketPrice, raffle.currency)} c/u",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (raffle.prize.isNotBlank()) {
                                    Text(
                                        text = "🎁 ${raffle.prize}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (raffle.drawDate.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "📅 ${raffle.drawDate}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (raffle.archived) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "📁 En Almacenadas / Realizadas",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { onToggleArchive(raffle) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Restaurar", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            if (raffle.winnerNumber != null) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = semantic.goldSoft,
                                    border = BorderStroke(1.dp, semantic.gold),
                                    onClick = { onOpenDraw(raffle) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = semantic.gold)
                                            Spacer(Modifier.width(8.dp))
                                            val wEntry = raffle.entryFor(raffle.winnerNumber)
                                            Text(
                                                text = "Ganador #${raffle.winnerNumber}" +
                                                    if (wEntry.buyerName.isNotBlank()) " · ${wEntry.buyerName}" else "",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = semantic.reservedFg,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = semantic.whatsapp,
                                                onClick = { onNotifyWinner(raffle, raffle.winnerNumber) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(Icons.Rounded.Message, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        "Notificar ganador",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                            if (!raffle.archived) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, semantic.gold),
                                                    onClick = { onToggleArchive(raffle) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Rounded.Archive, contentDescription = null, tint = semantic.reservedFg, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "Realizada",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = semantic.reservedFg
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { stats.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MiniStatBadge("Libres", stats.freeCount.toString(), semantic.freeBg, semantic.freeFg, Modifier.weight(1f))
                                MiniStatBadge("Reserv.", stats.reservedCount.toString(), semantic.reservedBg, semantic.reservedFg, Modifier.weight(1f))
                                MiniStatBadge("Pagados", stats.paidCount.toString(), semantic.paidBg, semantic.paidFg, Modifier.weight(1f))
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Cobrado: ${formatMoney(stats.collectedAmount, raffle.currency)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Por cobrar: ${formatMoney(stats.pendingAmount, raffle.currency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.reservedFg
                                )
                            }
                        }
                    }
                }
            }

            // Pending Requests Alert Banner
            val pendingCount = pendingRequests.count { it.status == RequestStatus.PENDING }
            if (pendingCount > 0) {
                item(key = "pending_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = semantic.requestedBg,
                        onClick = onOpenRequests,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🔔 $pendingCount solicitud(es) pendiente(s) del enlace",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.requestedFg,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Revisar",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.requestedFg,
                                textDecoration = TextDecoration.Underline
                            )
                        }
                    }
                }
            }

            // Search + Controls
            item(key = "controls") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar número o nombre...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Limpiar")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GridFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f.label, fontSize = 11.5.sp, maxLines = 1) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = multiSelectMode,
                                onClick = {
                                    multiSelectMode = !multiSelectMode
                                    if (!multiSelectMode) selectedNums = emptySet()
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.CheckBox,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Varios a la vez", fontSize = 12.sp) }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onToggleArchive(raffle) }) {
                                Icon(
                                    if (raffle.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                    contentDescription = if (raffle.archived) "Restaurar rifa" else "Mandar a realizadas"
                                )
                            }
                            IconButton(onClick = { onShareRaffle(raffle) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartir")
                            }
                            IconButton(onClick = { compact10 = !compact10 }) {
                                Icon(
                                    if (compact10) Icons.Rounded.GridView else Icons.Rounded.ViewComfy,
                                    contentDescription = "Cambiar vista"
                                )
                            }
                        }
                    }
                }
            }

            // 00–99 Grid Card
            item(key = "grid") {
                val cols = if (compact10) 10 else 5
                val gap = if (compact10) 4.dp else 7.dp
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(if (compact10) 8.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        val rows = raffle.entries.chunked(cols)
                        rows.forEach { rowEntries ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gap)
                            ) {
                                rowEntries.forEach { entry ->
                                    val isDimmed = entry.number !in filteredNumbers
                                    val isSelected = entry.number in selectedNums
                                    val isRequested = entry.status == NumberStatus.FREE && entry.number in pendingRequestedNumbers
                                    NumberCell(
                                        entry = entry,
                                        compact = compact10,
                                        selected = isSelected,
                                        requested = isRequested,
                                        dimmed = isDimmed,
                                        isWinner = raffle.winnerNumber == entry.number,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (multiSelectMode) {
                                                selectedNums = if (isSelected) selectedNums - entry.number
                                                else selectedNums + entry.number
                                            } else {
                                                onEditNumbers(listOf(entry.number), entry)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Multi-Select Action Bar
        if (multiSelectMode && selectedNums.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedNums.size} seleccionado(s)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = formatMoney(selectedNums.size * raffle.ticketPrice, raffle.currency),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                        )
                    }
                    TextButton(onClick = { selectedNums = emptySet() }) {
                        Text("Limpiar", color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        onClick = {
                            val list = selectedNums.sorted()
                            onEditNumbers(list, null)
                            selectedNums = emptySet()
                            multiSelectMode = false
                        }
                    ) {
                        Text(
                            text = "Asignar",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberCell(
    entry: NumberEntry,
    compact: Boolean,
    selected: Boolean,
    requested: Boolean,
    dimmed: Boolean,
    isWinner: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val semantic = RifaTheme.colors
    val bg: Color
    val fg: Color
    val border: Color

    when {
        selected -> {
            bg = MaterialTheme.colorScheme.primary
            fg = MaterialTheme.colorScheme.onPrimary
            border = MaterialTheme.colorScheme.primary
        }
        isWinner -> {
            bg = semantic.gold
            fg = Color(0xFF1F1400)
            border = Color(0xFFB45309)
        }
        entry.status == NumberStatus.PAID -> {
            bg = semantic.paidBg
            fg = semantic.paidFg
            border = semantic.paidBorder
        }
        entry.status == NumberStatus.RESERVED -> {
            bg = semantic.reservedBg
            fg = semantic.reservedFg
            border = semantic.reservedBorder
        }
        requested -> {
            bg = semantic.requestedBg
            fg = semantic.requestedFg
            border = semantic.requestedFg
        }
        else -> {
            bg = semantic.freeBg
            fg = semantic.freeFg
            border = semantic.freeBorder
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(if (compact) 0.92f else 1.0f)
            .alpha(if (dimmed) 0.22f else 1f)
            .clip(RoundedCornerShape(if (compact) 7.dp else 12.dp))
            .background(bg)
            .border(if (selected || isWinner) 2.dp else 1.dp, border, RoundedCornerShape(if (compact) 7.dp else 12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 1.dp else 3.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(if (compact) 8.dp else 12.dp)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = entry.number,
                fontSize = if (compact) 11.5.sp else 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = fg,
                textDecoration = if (!compact && entry.status == NumberStatus.PAID && !isWinner) TextDecoration.LineThrough else TextDecoration.None
            )
            if (!compact) {
                val sub = when {
                    isWinner -> "🏆"
                    entry.status != NumberStatus.FREE -> entry.buyerName.trim().substringBefore(" ").take(8)
                    requested -> "SOLIC."
                    else -> "LIBRE"
                }
                Text(
                    text = sub,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = fg.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniStatBadge(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun EmptyRafflesState(
    onCreateRaffle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("🎟️", fontSize = 38.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "¡Bienvenido a RifaPro!",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Crea tu primera rifa del 00 al 99, elige la moneda (₡, $ o €), agrega una foto opcional y comparte los números por imagen o enlace en vivo.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onCreateRaffle,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.height(52.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Crear mi primera rifa")
        }
    }
}
