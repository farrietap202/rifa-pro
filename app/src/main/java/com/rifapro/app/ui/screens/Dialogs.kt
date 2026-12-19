package com.rifapro.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.rifapro.app.data.AppSettings
import com.rifapro.app.data.CurrencyType
import com.rifapro.app.data.NumberEntry
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.buildShareSummaryText
import com.rifapro.app.data.formatMoney
import com.rifapro.app.share.ShareImageGenerator
import com.rifapro.app.ui.theme.RifaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.security.SecureRandom

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RaffleEditorDialog(
    existing: Raffle?,
    defaults: AppSettings,
    onDismiss: () -> Unit,
    onSave: (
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
        removeImage: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var prize by remember { mutableStateOf(existing?.prize.orEmpty()) }
    var drawDate by remember { mutableStateOf(existing?.drawDate.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var currency by remember { mutableStateOf(existing?.currency ?: CurrencyType.CRC) }
    var priceText by remember {
        mutableStateOf(
            if (existing != null) {
                if (existing.ticketPrice % 1.0 == 0.0) existing.ticketPrice.toLong().toString()
                else existing.ticketPrice.toString()
            } else {
                when (defaults.defaultCurrency) {
                    CurrencyType.CRC -> "2000"
                    CurrencyType.USD, CurrencyType.EUR -> "5"
                }
            }
        )
    }
    var organizerName by remember {
        mutableStateOf(existing?.organizerName ?: defaults.defaultOrganizerName)
    }
    var organizerPhone by remember {
        mutableStateOf(existing?.organizerPhone ?: defaults.defaultOrganizerPhone)
    }
    var paymentInfo by remember {
        mutableStateOf(existing?.paymentInfo ?: defaults.defaultPaymentInfo)
    }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingImage by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedImageUri = uri
            removeExistingImage = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (existing == null) "Nueva rifa" else "Editar rifa",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Optional Raffle Image Picker
                val displayModel: Any? = when {
                    pickedImageUri != null -> pickedImageUri
                    !removeExistingImage && !existing?.imagePath.isNullOrBlank() -> File(existing!!.imagePath!!)
                    else -> null
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (displayModel != null) {
                        AsyncImage(
                            model = displayModel,
                            contentDescription = "Imagen de la rifa",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                onClick = {
                                    pickedImageUri = null
                                    removeExistingImage = true
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Quitar imagen",
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp).size(18.dp)
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.6f)
                        ) {
                            Text(
                                "Toca para cambiar foto",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Agregar imagen (opcional)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Se incluirá en la imagen y en el enlace compartido",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (titleError) titleError = false
                    },
                    label = { Text("Título de la rifa *") },
                    placeholder = { Text("Ej: Rifa iPhone 16 Pro") },
                    isError = titleError,
                    supportingText = if (titleError) { { Text("Escribe un título") } } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "Moneda",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CurrencyType.entries.forEachIndexed { idx, cur ->
                        SegmentedButton(
                            selected = currency == cur,
                            onClick = { currency = cur },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = CurrencyType.entries.size
                            ),
                            label = { Text(cur.displayName, maxLines = 1, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { v ->
                        priceText = v.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text("Precio del número (${currency.symbol})") },
                    placeholder = { Text("Ej: 2000") },
                    prefix = { Text("${currency.symbol} ", fontWeight = FontWeight.Bold) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = prize,
                    onValueChange = { prize = it },
                    label = { Text("Premio (opcional)") },
                    placeholder = { Text("Ej: Canasta navideña + ₡50.000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = drawDate,
                    onValueChange = { drawDate = it },
                    label = { Text("Fecha / hora del sorteo (opcional)") },
                    placeholder = { Text("Ej: Domingo 20 Dic · 7:30 PM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción o reglas (opcional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                Text(
                    "Datos del organizador y pago",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = organizerName,
                    onValueChange = { organizerName = it },
                    label = { Text("Tu nombre (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = organizerPhone,
                    onValueChange = { organizerPhone = it },
                    label = { Text("Teléfono / WhatsApp (opcional)") },
                    placeholder = { Text("Ej: 8888-8888") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = paymentInfo,
                    onValueChange = { paymentInfo = it },
                    label = { Text("SINPE Móvil / Cuenta bancaria (opcional)") },
                    placeholder = { Text("Ej: SINPE 8888-8888 a nombre de Juan") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            if (title.trim().isBlank()) {
                                titleError = true
                                return@Button
                            }
                            val parsedPrice = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0
                            onSave(
                                title,
                                description,
                                prize,
                                drawDate,
                                currency,
                                parsedPrice,
                                organizerName,
                                organizerPhone,
                                paymentInfo,
                                pickedImageUri,
                                removeExistingImage
                            )
                        },
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (existing == null) "Crear rifa" else "Guardar")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberDetailSheet(
    raffle: Raffle,
    numbers: List<String>,
    initialEntry: NumberEntry?,
    onDismiss: () -> Unit,
    onSave: (status: NumberStatus, buyerName: String, buyerPhone: String, note: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sortedNums = remember(numbers) { numbers.sorted() }
    val semantic = RifaTheme.colors

    var status by remember {
        mutableStateOf(
            if (initialEntry != null && initialEntry.status != NumberStatus.FREE) initialEntry.status
            else NumberStatus.RESERVED
        )
    }
    var buyerName by remember { mutableStateOf(initialEntry?.buyerName.orEmpty()) }
    var buyerPhone by remember { mutableStateOf(initialEntry?.buyerPhone.orEmpty()) }
    var note by remember { mutableStateOf(initialEntry?.note.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = if (sortedNums.size == 1) "Número #${sortedNums.first()}"
                else "${sortedNums.size} números seleccionados",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sortedNums.forEach { n ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "#$n",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Total: ${formatMoney(sortedNums.size * raffle.ticketPrice, raffle.currency)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.height(14.dp))
            Text("Estado", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChoiceChip(
                    label = "Libre",
                    selected = status == NumberStatus.FREE,
                    selectedBg = semantic.freeBg,
                    selectedFg = semantic.freeFg,
                    modifier = Modifier.weight(1f),
                    onClick = { status = NumberStatus.FREE }
                )
                StatusChoiceChip(
                    label = "Reservado",
                    selected = status == NumberStatus.RESERVED,
                    selectedBg = semantic.reservedBg,
                    selectedFg = semantic.reservedFg,
                    modifier = Modifier.weight(1f),
                    onClick = { status = NumberStatus.RESERVED }
                )
                StatusChoiceChip(
                    label = "Pagado",
                    selected = status == NumberStatus.PAID,
                    selectedBg = semantic.paidBg,
                    selectedFg = semantic.paidFg,
                    modifier = Modifier.weight(1f),
                    onClick = { status = NumberStatus.PAID }
                )
            }

            if (status != NumberStatus.FREE) {
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = buyerName,
                    onValueChange = {
                        buyerName = it
                        if (nameError) nameError = false
                    },
                    label = { Text("Nombre de la persona *") },
                    placeholder = { Text("Ej: Carlos Méndez") },
                    isError = nameError,
                    supportingText = if (nameError) { { Text("Escribe el nombre del comprador") } } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = buyerPhone,
                    onValueChange = { buyerPhone = it },
                    label = { Text("Teléfono / WhatsApp (opcional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota o referencia SINPE (opcional)") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (buyerPhone.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            val totalStr = formatMoney(sortedNums.size * raffle.ticketPrice, raffle.currency)
                            val stLabel = if (status == NumberStatus.PAID) "PAGADO" else "RESERVADO"
                            val msg = "Hola $buyerName! Tus números *${sortedNums.joinToString(", ")}* " +
                                "en la rifa *${raffle.title}* están registrados como *$stLabel* ($totalStr). ¡Mucha suerte!"
                            ShareImageGenerator.openWhatsApp(context, buyerPhone, msg)
                        }
                    ) {
                        Icon(Icons.Rounded.Message, contentDescription = null, tint = semantic.whatsapp)
                        Spacer(Modifier.width(6.dp))
                        Text("Enviar mensaje por WhatsApp", color = semantic.whatsapp)
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Los números seleccionados volverán a estar disponibles para cualquier comprador.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        if (status != NumberStatus.FREE && buyerName.trim().isBlank()) {
                            nameError = true
                            return@Button
                        }
                        onSave(status, buyerName, buyerPhone, note)
                    },
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text(if (status == NumberStatus.FREE) "Liberar" else "Guardar")
                }
            }
        }
    }
}

@Composable
private fun StatusChoiceChip(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedBg else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) selectedFg else MaterialTheme.colorScheme.outlineVariant
        ),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) selectedFg else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ShareOptionsSheet(
    raffle: Raffle,
    shareUrl: String,
    darkCard: Boolean,
    isBusy: Boolean,
    onToggleDarkCard: (Boolean) -> Unit,
    onShareImage: () -> Unit,
    onShareLink: () -> Unit,
    onCopyLink: () -> Unit,
    onShareText: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stats = raffle.stats()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Compartir rifa", style = MaterialTheme.typography.titleLarge)
            Text(
                "${stats.freeCount} disponibles · ${formatMoney(raffle.ticketPrice, raffle.currency)} c/u",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            // Primary big button: Share Image
            Button(
                onClick = {
                    onShareImage()
                    onDismiss()
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Image, contentDescription = null)
                }
                Spacer(Modifier.width(10.dp))
                Text("Compartir imagen de disponibles")
            }

            Spacer(Modifier.height(8.dp))

            // Dark/Light image theme toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Usar estilo oscuro en la imagen",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(checked = darkCard, onCheckedChange = onToggleDarkCard)
            }

            Spacer(Modifier.height(10.dp))

            // Share interactive web link
            Button(
                onClick = {
                    onShareLink()
                    onDismiss()
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Compartir link para elegir números")
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "Las personas podrán seleccionar sus números desde el navegador y te llegará una notificación para agregarlos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onCopyLink()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar link", fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = {
                        onShareText()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Texto WA", fontSize = 12.5.sp)
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    onExportCsv()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Exportar tabla a CSV (Excel)")
            }

            Spacer(Modifier.height(8.dp))
            Text(
                shareUrl,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun DrawDialog(
    raffle: Raffle,
    onDismiss: () -> Unit,
    onSaveWinner: (winnerNumber: String, methodLabel: String) -> Unit,
    onNotifyWinner: (winnerNumber: String) -> Unit,
    onArchiveRaffle: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val semantic = RifaTheme.colors
    var mode by remember { mutableStateOf(0) } // 0=Pagados, 1=Pag+Res, 2=Todos
    var displayNum by remember { mutableStateOf(raffle.winnerNumber ?: "--") }
    var isSpinning by remember { mutableStateOf(false) }
    var drawnWinner by remember { mutableStateOf(raffle.winnerNumber) }
    var manualNum by remember { mutableStateOf("") }

    val pool = remember(raffle.entries, mode) {
        when (mode) {
            0 -> raffle.entries.filter { it.status == NumberStatus.PAID }.map { it.number }
            1 -> raffle.entries.filter { it.status != NumberStatus.FREE }.map { it.number }
            else -> raffle.entries.map { it.number }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSpinning) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = semantic.gold)
                        Spacer(Modifier.width(8.dp))
                        Text("Sorteo ganador", style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = { if (!isSpinning) onDismiss() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Mode selector
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Pagados", "Pag+Res", "Todos").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = mode == idx,
                            enabled = !isSpinning,
                            onClick = { mode = idx },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
                Text(
                    "${pool.size} número(s) en el bombo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))

                val circleBg by animateColorAsState(
                    targetValue = if (drawnWinner != null && !isSpinning) semantic.gold
                    else MaterialTheme.colorScheme.primaryContainer,
                    animationSpec = tween(300),
                    label = "winnerBg"
                )
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .clip(CircleShape)
                        .background(circleBg)
                        .border(4.dp, if (drawnWinner != null && !isSpinning) Color(0xFFB45309) else MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayNum,
                        fontSize = 58.sp,
                        fontWeight = FontWeight.Black,
                        color = if (drawnWinner != null && !isSpinning) Color(0xFF1F1400)
                        else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                if (drawnWinner != null && !isSpinning) {
                    val entry = raffle.entryFor(drawnWinner!!)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = entry.buyerName.ifBlank { "Sin comprador registrado" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (entry.buyerPhone.isNotBlank()) {
                        Text(entry.buyerPhone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (pool.isEmpty() || isSpinning) return@Button
                        isSpinning = true
                        drawnWinner = null
                        scope.launch {
                            val rng = SecureRandom()
                            var waitMs = 35L
                            repeat(28) {
                                displayNum = pool[rng.nextInt(pool.size)]
                                if (it > 18) waitMs += 26L
                                delay(waitMs)
                            }
                            val winner = pool[rng.nextInt(pool.size)]
                            displayNum = winner
                            drawnWinner = winner
                            isSpinning = false
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val modeName = when (mode) {
                                0 -> "Ruleta (Pagados)"
                                1 -> "Ruleta (Pag+Res)"
                                else -> "Ruleta (Todos)"
                            }
                            onSaveWinner(winner, modeName)
                        }
                    },
                    enabled = !isSpinning && pool.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSpinning) "Sorteando..." else "Girar ruleta")
                }

                if (drawnWinner != null && !isSpinning) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onNotifyWinner(drawnWinner!!) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.whatsapp,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Notificar al ganador (Imagen + WA)")
                    }
                    if (!raffle.archived) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                onArchiveRaffle()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mover a Almacenadas / Realizadas")
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                Text(
                    "O ingresa el número ganador oficial (Lotería):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualNum,
                        onValueChange = { v -> manualNum = v.filter(Char::isDigit).take(2) },
                        placeholder = { Text("00–99") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (manualNum.isNotEmpty()) {
                                val padded = manualNum.padStart(2, '0')
                                displayNum = padded
                                drawnWinner = padded
                                onSaveWinner(padded, "Sorteo oficial manual")
                            }
                        },
                        enabled = manualNum.isNotEmpty() && !isSpinning
                    ) {
                        Text("Fijar")
                    }
                }
            }
        }
    }
}

@Composable
fun WinnerNotifySheet(
    raffle: Raffle,
    winnerNumber: String,
    isBusy: Boolean,
    onSendImageWhatsApp: () -> Unit,
    onShareImage: () -> Unit,
    onSendTextWhatsApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val entry = remember(raffle.entries, winnerNumber) { raffle.entryFor(winnerNumber) }
    val semantic = RifaTheme.colors
    val winnerName = entry.buyerName.ifBlank { "Ganador oficial" }
    val prizeLabel = raffle.prize.ifBlank { raffle.title }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = semantic.goldSoft,
                border = BorderStroke(2.dp, semantic.gold),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🏆", fontSize = 30.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Notificar al ganador", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Número #$winnerNumber · $winnerName",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Premio: $prizeLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (entry.buyerPhone.isNotBlank()) {
                Text(
                    text = "Teléfono: ${entry.buyerPhone}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    onSendImageWhatsApp()
                    onDismiss()
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = semantic.whatsapp,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Message, contentDescription = null)
                }
                Spacer(Modifier.width(10.dp))
                Text("Enviar imagen por WhatsApp")
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = {
                    onShareImage()
                    onDismiss()
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Compartir imagen de felicitación")
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    onSendTextWhatsApp()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Enviar solo mensaje por WhatsApp")
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "La imagen incluye \"¡Felicidades, eres el ganador!\", el número #$winnerNumber, el nombre y el título del premio.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
