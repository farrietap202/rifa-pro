package com.rifapro.app.data

import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

@Serializable
enum class CurrencyType(val code: String, val symbol: String, val displayName: String) {
    CRC("CRC", "₡", "Colones (₡)"),
    USD("USD", "$", "Dólares ($)"),
    EUR("EUR", "€", "Euros (€)")
}

@Serializable
enum class NumberStatus {
    FREE,
    RESERVED,
    PAID
}

@Serializable
enum class RequestStatus {
    PENDING,
    APPROVED_RESERVED,
    APPROVED_PAID,
    REJECTED
}

@Serializable
enum class ThemeMode(val displayName: String) {
    SYSTEM("Seguir sistema"),
    LIGHT("Claro"),
    DARK("Oscuro")
}

@Serializable
data class NumberEntry(
    val number: String,
    val status: NumberStatus = NumberStatus.FREE,
    val buyerName: String = "",
    val buyerPhone: String = "",
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val paidAt: Long? = null
)

@Serializable
data class TicketRequest(
    val id: String,
    val shareCode: String,
    val numbers: List<String> = emptyList(),
    val buyerName: String = "",
    val buyerPhone: String = "",
    val note: String = "",
    val totalAmount: Double = 0.0,
    val currency: String = "CRC",
    val status: RequestStatus = RequestStatus.PENDING,
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null
)

@Serializable
data class ActivityEvent(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class Raffle(
    val id: String = UUID.randomUUID().toString(),
    val shareCode: String = generateShareCode(),
    val adminToken: String = generateAdminToken(),
    val title: String,
    val description: String = "",
    val prize: String = "",
    val drawDate: String = "",
    val currency: CurrencyType = CurrencyType.CRC,
    val ticketPrice: Double = 2000.0,
    val organizerName: String = "",
    val organizerPhone: String = "",
    val paymentInfo: String = "",
    val imagePath: String? = null,
    val imageUpdatedAt: Long = 0L,
    val cloudSynced: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastImageSyncedAt: Long = 0L,
    val winnerNumber: String? = null,
    val winnerDrawnAt: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val entries: List<NumberEntry> = defaultEntries(),
    val activityLog: List<ActivityEvent> = listOf(
        ActivityEvent(message = "Rifa creada")
    )
) {
    fun entryFor(number: String): NumberEntry {
        return entries.find { it.number == number } ?: NumberEntry(number = number)
    }

    fun stats(): RaffleStats {
        var free = 0
        var reserved = 0
        var paid = 0
        for (e in entries) {
            when (e.status) {
                NumberStatus.FREE -> free++
                NumberStatus.RESERVED -> reserved++
                NumberStatus.PAID -> paid++
            }
        }
        return RaffleStats(
            freeCount = free,
            reservedCount = reserved,
            paidCount = paid,
            collectedAmount = paid * ticketPrice,
            pendingAmount = reserved * ticketPrice,
            availableAmount = free * ticketPrice,
            totalPotential = 100 * ticketPrice
        )
    }

    fun buyerSummaries(): List<BuyerSummary> {
        val grouped = entries
            .filter { it.status != NumberStatus.FREE && it.buyerName.isNotBlank() }
            .groupBy { it.buyerName.trim().lowercase(Locale.getDefault()) }

        return grouped.values.map { list ->
            val displayName = list.first().buyerName.trim()
            val phone = list.firstOrNull { it.buyerPhone.isNotBlank() }?.buyerPhone?.trim().orEmpty()
            val sorted = list.sortedBy { it.number }
            val paidNums = sorted.filter { it.status == NumberStatus.PAID }.map { it.number }
            val reservedNums = sorted.filter { it.status == NumberStatus.RESERVED }.map { it.number }
            BuyerSummary(
                name = displayName,
                phone = phone,
                numbers = sorted.map { it.number },
                paidNumbers = paidNums,
                reservedNumbers = reservedNums,
                paidTotal = paidNums.size * ticketPrice,
                reservedTotal = reservedNums.size * ticketPrice,
                grandTotal = sorted.size * ticketPrice
            )
        }.sortedWith(
            compareByDescending<BuyerSummary> { it.reservedNumbers.size }
                .thenByDescending { it.numbers.size }
                .thenBy { it.name.lowercase(Locale.getDefault()) }
        )
    }
}

data class RaffleStats(
    val freeCount: Int,
    val reservedCount: Int,
    val paidCount: Int,
    val collectedAmount: Double,
    val pendingAmount: Double,
    val availableAmount: Double,
    val totalPotential: Double
) {
    val soldCount: Int get() = reservedCount + paidCount
    val progressFraction: Float get() = soldCount / 100f
}

data class BuyerSummary(
    val name: String,
    val phone: String,
    val numbers: List<String>,
    val paidNumbers: List<String>,
    val reservedNumbers: List<String>,
    val paidTotal: Double,
    val reservedTotal: Double,
    val grandTotal: Double
)

@Serializable
data class AppDatabase(
    val activeRaffleId: String? = null,
    val raffles: List<Raffle> = emptyList(),
    val cachedRequests: Map<String, List<TicketRequest>> = emptyMap(),
    val seenRequestIds: Set<String> = emptySet()
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultCurrency: CurrencyType = CurrencyType.CRC,
    val defaultOrganizerName: String = "",
    val defaultOrganizerPhone: String = "",
    val defaultPaymentInfo: String = "",
    val notificationsEnabled: Boolean = true,
    val shareCardDarkTheme: Boolean = false
)

data class ReleaseInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkName: String,
    val apkSize: Long,
    val downloadUrl: String
)

fun defaultEntries(): List<NumberEntry> =
    (0..99).map { NumberEntry(number = it.toString().padStart(2, '0')) }

private val secureRandom = SecureRandom()
private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"

fun generateShareCode(length: Int = 10): String {
    val sb = StringBuilder(length)
    repeat(length) {
        sb.append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
    }
    return sb.toString()
}

fun generateAdminToken(): String {
    val bytes = ByteArray(24)
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

fun formatMoney(amount: Double, currency: CurrencyType): String {
    return when (currency) {
        CurrencyType.CRC -> {
            val rounded = amount.roundToLong()
            val sign = if (rounded < 0) "-" else ""
            val absDigits = kotlin.math.abs(rounded).toString()
            val grouped = absDigits.reversed().chunked(3).joinToString(".").reversed()
            "$sign${currency.symbol}$grouped"
        }
        CurrencyType.USD, CurrencyType.EUR -> {
            val isNeg = amount < 0
            val absVal = kotlin.math.abs(amount)
            val fixed = String.format(Locale.US, "%.2f", absVal)
            val parts = fixed.split(".")
            val grouped = parts[0].reversed().chunked(3).joinToString(",").reversed()
            val sign = if (isNeg) "-" else ""
            "$sign${currency.symbol}$grouped.${parts[1]}"
        }
    }
}

fun formatMoneyByCode(amount: Double, code: String): String {
    val cur = CurrencyType.entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
        ?: CurrencyType.CRC
    return formatMoney(amount, cur)
}

fun formatTimestamp(ts: Long): String {
    if (ts <= 0L) return ""
    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return fmt.format(Date(ts))
}

fun normalizePhoneForWhatsApp(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length == 8) "506$digits" else digits
}

fun buildWinnerNotificationText(raffle: Raffle, winnerNumber: String): String {
    val entry = raffle.entryFor(winnerNumber)
    val sb = StringBuilder()
    sb.append("🎉🏆 ")
    if (entry.buyerName.isNotBlank()) {
        sb.append("¡Felicidades *${entry.buyerName.trim()}*! ")
    } else {
        sb.append("¡Felicidades! ")
    }
    sb.appendLine("Eres el GANADOR de la rifa *${raffle.title}* con el número *#$winnerNumber*.")
    if (raffle.prize.isNotBlank()) {
        sb.appendLine("🎁 Premio: *${raffle.prize}*")
    }
    if (raffle.drawDate.isNotBlank()) {
        sb.appendLine("📅 Sorteo: ${raffle.drawDate}")
    }
    if (raffle.organizerName.isNotBlank()) {
        sb.appendLine("Organiza: ${raffle.organizerName}")
    }
    sb.append("¡Gracias por participar! 🙌")
    return sb.toString().trim()
}

fun buildShareUrl(baseUrl: String, shareCode: String): String =
    "${baseUrl.trimEnd('/')}/r/$shareCode"

fun buildShareSummaryText(raffle: Raffle, shareUrl: String?): String {
    val stats = raffle.stats()
    val freeNums = raffle.entries.filter { it.status == NumberStatus.FREE }.map { it.number }
    val sb = StringBuilder()
    sb.appendLine("🎟️ *${raffle.title}*")
    if (raffle.prize.isNotBlank()) sb.appendLine("🎁 Premio: ${raffle.prize}")
    if (raffle.drawDate.isNotBlank()) sb.appendLine("📅 Sorteo: ${raffle.drawDate}")
    sb.appendLine("💵 Valor: *${formatMoney(raffle.ticketPrice, raffle.currency)}* cada número")
    sb.appendLine()
    sb.appendLine("✅ Disponibles: *${stats.freeCount}* de 100")
    if (freeNums.isNotEmpty()) {
        sb.appendLine(freeNums.joinToString("  "))
    } else {
        sb.appendLine("¡Todos los números están vendidos o reservados!")
    }
    if (raffle.paymentInfo.isNotBlank()) {
        sb.appendLine()
        sb.appendLine("💳 Pago: ${raffle.paymentInfo}")
    }
    if (!shareUrl.isNullOrBlank()) {
        sb.appendLine()
        sb.appendLine("👉 Escoge tus números en vivo aquí:")
        sb.appendLine(shareUrl)
    }
    return sb.toString().trim()
}

fun buildRaffleCsv(raffle: Raffle): String {
    val sb = StringBuilder()
    sb.appendLine("Numero,Estado,Comprador,Telefono,Nota,Precio,Moneda")
    for (e in raffle.entries.sortedBy { it.number }) {
        val statusText = when (e.status) {
            NumberStatus.FREE -> "Libre"
            NumberStatus.RESERVED -> "Reservado"
            NumberStatus.PAID -> "Pagado"
        }
        fun csvCell(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        sb.appendLine(
            "${e.number},$statusText,${csvCell(e.buyerName)},${csvCell(e.buyerPhone)},${csvCell(e.note)},${raffle.ticketPrice},${raffle.currency.code}"
        )
    }
    return sb.toString()
}

fun isNewerVersion(latest: String, current: String): Boolean {
    fun parse(v: String): List<Int> =
        v.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .split(".")
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

    val l = parse(latest)
    val c = parse(current)
    val max = maxOf(l.size, c.size)
    for (i in 0 until max) {
        val lv = l.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (lv > cv) return true
        if (lv < cv) return false
    }
    return false
}
