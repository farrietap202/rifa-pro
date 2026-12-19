package com.rifapro.app

import com.rifapro.app.data.CurrencyType
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.buildRaffleCsv
import com.rifapro.app.data.buildShareSummaryText
import com.rifapro.app.data.buildWinnerNotificationText
import com.rifapro.app.data.formatMoney
import com.rifapro.app.data.isNewerVersion
import com.rifapro.app.data.normalizePhoneForWhatsApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    @Test
    fun defaultRaffleHas100NumbersAndCrcCurrency() {
        val r = Raffle(title = "Rifa Navideña")
        assertEquals(CurrencyType.CRC, r.currency)
        assertEquals(100, r.entries.size)
        assertEquals("00", r.entries.first().number)
        assertEquals("99", r.entries.last().number)
        assertEquals(100, r.stats().freeCount)
        assertEquals(0, r.stats().soldCount)
    }

    @Test
    fun moneyFormattingWorksForAllCurrencies() {
        assertEquals("₡2.000", formatMoney(2000.0, CurrencyType.CRC))
        assertEquals("₡150.000", formatMoney(150000.0, CurrencyType.CRC))
        assertEquals("$5.00", formatMoney(5.0, CurrencyType.USD))
        assertEquals("$1,250.50", formatMoney(1250.5, CurrencyType.USD))
        assertEquals("€10.00", formatMoney(10.0, CurrencyType.EUR))
    }

    @Test
    fun statsAndBuyerSummariesComputeCorrectly() {
        val base = Raffle(title = "Test", currency = CurrencyType.CRC, ticketPrice = 2000.0)
        val entries = base.entries.map { e ->
            when (e.number) {
                "07" -> e.copy(status = NumberStatus.PAID, buyerName = "Ana", buyerPhone = "8888-1111")
                "15" -> e.copy(status = NumberStatus.RESERVED, buyerName = "ana", buyerPhone = "8888-1111")
                "42" -> e.copy(status = NumberStatus.RESERVED, buyerName = "Luis", buyerPhone = "7000-2222")
                else -> e
            }
        }
        val raffle = base.copy(entries = entries)
        val stats = raffle.stats()
        assertEquals(97, stats.freeCount)
        assertEquals(2, stats.reservedCount)
        assertEquals(1, stats.paidCount)
        assertEquals(2000.0, stats.collectedAmount, 0.001)
        assertEquals(4000.0, stats.pendingAmount, 0.001)

        val buyers = raffle.buyerSummaries()
        assertEquals(2, buyers.size)
        val ana = buyers.first { it.name.equals("Ana", ignoreCase = true) }
        assertEquals(listOf("07", "15"), ana.numbers)
        assertEquals(2000.0, ana.paidTotal, 0.001)
        assertEquals(2000.0, ana.reservedTotal, 0.001)
        assertEquals(4000.0, ana.grandTotal, 0.001)
    }

    @Test
    fun shareTextAndCsvContainExpectedData() {
        val r = Raffle(
            title = "Rifa \"Especial\"",
            prize = "Bicicleta",
            currency = CurrencyType.USD,
            ticketPrice = 10.0
        )
        val text = buildShareSummaryText(r, "https://example.com/r/abc")
        assertTrue(text.contains("Rifa \"Especial\""))
        assertTrue(text.contains("$10.00"))
        assertTrue(text.contains("https://example.com/r/abc"))

        val csv = buildRaffleCsv(r)
        assertTrue(csv.startsWith("Numero,Estado,Comprador"))
        assertEquals(101, csv.trim().lines().size)
    }

    @Test
    fun semanticVersionComparisonWorks() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(isNewerVersion("2.0.0", "1.99.99"))
        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("1.0.0", "1.0.1"))
    }

    @Test
    fun whatsappPhoneNormalizationAddsCostaRicaCodeFor8Digits() {
        assertEquals("50688889999", normalizePhoneForWhatsApp("8888-9999"))
        assertEquals("13055550123", normalizePhoneForWhatsApp("+1 (305) 555-0123"))
    }

    @Test
    fun winnerNotificationTextIncludesPrizeAndWinnerName() {
        val base = Raffle(title = "Rifa Navideña", prize = "Smart TV 65 pulgadas", organizerName = "Francisco")
        val entries = base.entries.map { e ->
            if (e.number == "23") e.copy(status = NumberStatus.PAID, buyerName = "María") else e
        }
        val msg = buildWinnerNotificationText(base.copy(entries = entries), "23")
        assertTrue(msg.contains("María"))
        assertTrue(msg.contains("#23"))
        assertTrue(msg.contains("Smart TV 65 pulgadas"))
        assertTrue(msg.contains("GANADOR"))
    }
}
