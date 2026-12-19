package com.rifapro.app.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.rifapro.app.data.BuyerSummary
import com.rifapro.app.data.NumberStatus
import com.rifapro.app.data.Raffle
import com.rifapro.app.data.formatMoney
import com.rifapro.app.data.normalizePhoneForWhatsApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ShareImageGenerator {

    private const val WIDTH = 1080
    private const val PADDING = 48f

    private data class CardPalette(
        val bg: Int,
        val card: Int,
        val cardBorder: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val accentSoft: Int,
        val onAccent: Int,
        val reservedBg: Int,
        val reservedFg: Int,
        val reservedBorder: Int,
        val paidBg: Int,
        val paidFg: Int,
        val paidBorder: Int
    )

    private fun palette(dark: Boolean): CardPalette = if (dark) {
        CardPalette(
            bg = Color.parseColor("#0B110F"),
            card = Color.parseColor("#141F1B"),
            cardBorder = Color.parseColor("#243630"),
            text = Color.parseColor("#EEF6F3"),
            muted = Color.parseColor("#92ACA2"),
            accent = Color.parseColor("#34D399"),
            accentSoft = Color.parseColor("#14362B"),
            onAccent = Color.parseColor("#052218"),
            reservedBg = Color.parseColor("#3A2C0E"),
            reservedFg = Color.parseColor("#FCD34D"),
            reservedBorder = Color.parseColor("#926B18"),
            paidBg = Color.parseColor("#381B1D"),
            paidFg = Color.parseColor("#FCA5A5"),
            paidBorder = Color.parseColor("#7F3438")
        )
    } else {
        CardPalette(
            bg = Color.parseColor("#F1F6F3"),
            card = Color.parseColor("#FFFFFF"),
            cardBorder = Color.parseColor("#D5E1DC"),
            text = Color.parseColor("#0F201A"),
            muted = Color.parseColor("#546E64"),
            accent = Color.parseColor("#0B7A5C"),
            accentSoft = Color.parseColor("#DEF4EC"),
            onAccent = Color.WHITE,
            reservedBg = Color.parseColor("#FEF3C7"),
            reservedFg = Color.parseColor("#92400E"),
            reservedBorder = Color.parseColor("#F59E0B"),
            paidBg = Color.parseColor("#FEE2E2"),
            paidFg = Color.parseColor("#991B1B"),
            paidBorder = Color.parseColor("#EF4444")
        )
    }

    suspend fun generateAvailableNumbersCard(
        context: Context,
        raffle: Raffle,
        shareUrl: String?,
        darkTheme: Boolean
    ): File = withContext(Dispatchers.Default) {
        val pal = palette(darkTheme)
        val stats = raffle.stats()
        val freeNums = raffle.entries.filter { it.status == NumberStatus.FREE }.map { it.number }
        val photo = loadBitmapSafe(raffle.imagePath)

        // Pre-measure heights dynamically
        val contentWidth = WIDTH - (PADDING * 2f)
        val photoHeight = if (photo != null) 420f else 0f

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.text
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLayout = makeStaticLayout(raffle.title, titlePaint, (contentWidth - 64f).toInt())

        val metaParts = buildList {
            if (raffle.prize.isNotBlank()) add("Premio: ${raffle.prize}")
            if (raffle.drawDate.isNotBlank()) add("Sorteo: ${raffle.drawDate}")
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val metaLayout = if (metaParts.isNotEmpty()) {
            makeStaticLayout(metaParts.joinToString("  ·  "), metaPaint, (contentWidth - 64f).toInt())
        } else null

        val headerCardHeight = (if (photo != null) photoHeight else 36f) +
            28f + titleLayout.height +
            (if (metaLayout != null) 14f + metaLayout.height else 0f) +
            96f // price & badge row

        val statsRowHeight = 112f

        val gridCardPadding = 28f
        val cellGap = 10f
        val cellSize = ((contentWidth - (gridCardPadding * 2f) - (cellGap * 9f)) / 10f)
        val gridHeight = (cellSize * 10f) + (cellGap * 9f)
        val gridCardHeight = gridCardPadding * 2f + 56f + gridHeight + 66f

        val freeText = if (freeNums.isEmpty()) {
            "¡Todos los números están ocupados!"
        } else {
            freeNums.joinToString("  ")
        }
        val freeListPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val freeLayout = makeStaticLayout(freeText, freeListPaint, (contentWidth - 64f).toInt())
        val freeCardHeight = 88f + freeLayout.height + 28f

        val footerLines = buildList {
            val org = listOf(raffle.organizerName, raffle.organizerPhone)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (org.isNotBlank()) add("Organiza: $org")
            if (raffle.paymentInfo.isNotBlank()) add("Pago: ${raffle.paymentInfo}")
            if (!shareUrl.isNullOrBlank()) add("Elige tus números: $shareUrl")
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.text
            textSize = 26f
        }
        val footerLayout = if (footerLines.isNotEmpty()) {
            makeStaticLayout(footerLines.joinToString("\n"), footerPaint, (contentWidth - 64f).toInt())
        } else null
        val footerCardHeight = if (footerLayout != null) footerLayout.height + 76f else 64f

        val totalHeight = (
            PADDING +
                headerCardHeight + 24f +
                statsRowHeight + 24f +
                gridCardHeight + 24f +
                freeCardHeight + 24f +
                footerCardHeight + 28f +
                46f + PADDING
            ).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(pal.bg)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = PADDING

        // --- Header Card ---
        val headerRect = RectF(PADDING, y, WIDTH - PADDING, y + headerCardHeight)
        drawCard(canvas, headerRect, 34f, pal, paint)

        if (photo != null) {
            val imgRect = RectF(PADDING, y, WIDTH - PADDING, y + photoHeight)
            val clipPath = Path().apply {
                addRoundRect(
                    imgRect,
                    floatArrayOf(34f, 34f, 34f, 34f, 0f, 0f, 0f, 0f),
                    Path.Direction.CW
                )
            }
            canvas.save()
            canvas.clipPath(clipPath)
            drawCenterCrop(canvas, photo, imgRect, paint)
            // subtle bottom gradient so photo blends elegantly
            paint.shader = LinearGradient(
                0f, y + photoHeight - 130f, 0f, y + photoHeight,
                Color.TRANSPARENT, Color.argb(120, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(imgRect, paint)
            paint.shader = null
            canvas.restore()
            photo.recycle()
        }

        var innerY = y + (if (photo != null) photoHeight + 28f else 36f)
        canvas.save()
        canvas.translate(PADDING + 32f, innerY)
        titleLayout.draw(canvas)
        canvas.restore()
        innerY += titleLayout.height

        if (metaLayout != null) {
            innerY += 14f
            canvas.save()
            canvas.translate(PADDING + 32f, innerY)
            metaLayout.draw(canvas)
            canvas.restore()
            innerY += metaLayout.height
        }

        // Price pill + Available pill
        innerY += 22f
        val priceLabel = "${formatMoney(raffle.ticketPrice, raffle.currency)} c/u"
        val priceTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.onAccent
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pw = priceTextPaint.measureText(priceLabel) + 46f
        val priceRect = RectF(PADDING + 32f, innerY, PADDING + 32f + pw, innerY + 58f)
        paint.color = pal.accent
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(priceRect, 29f, 29f, paint)
        drawCenteredText(canvas, priceLabel, priceRect, priceTextPaint)

        val availLabel = "${stats.freeCount} disponibles"
        val availTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val aw = availTextPaint.measureText(availLabel) + 42f
        val availRect = RectF(priceRect.right + 16f, innerY, priceRect.right + 16f + aw, innerY + 58f)
        paint.color = pal.accentSoft
        canvas.drawRoundRect(availRect, 29f, 29f, paint)
        drawCenteredText(canvas, availLabel, availRect, availTextPaint)

        y = headerRect.bottom + 24f

        // --- Stats Strip ---
        val statGap = 16f
        val statW = (contentWidth - statGap * 2f) / 3f
        val statItems = listOf(
            Triple("${stats.freeCount}", "LIBRES", pal.accent),
            Triple("${stats.reservedCount}", "RESERVADOS", pal.reservedFg),
            Triple("${stats.paidCount}", "PAGADOS", pal.paidFg)
        )
        statItems.forEachIndexed { idx, (num, label, col) ->
            val sx = PADDING + idx * (statW + statGap)
            val rect = RectF(sx, y, sx + statW, y + statsRowHeight)
            drawCard(canvas, rect, 24f, pal, paint)
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = col
                textSize = 44f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.muted
                textSize = 20f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(num, rect.centerX(), rect.top + 56f, numPaint)
            canvas.drawText(label, rect.centerX(), rect.top + 88f, lblPaint)
        }
        y += statsRowHeight + 24f

        // --- 00–99 Grid Card ---
        val gridCardRect = RectF(PADDING, y, WIDTH - PADDING, y + gridCardHeight)
        drawCard(canvas, gridCardRect, 30f, pal, paint)

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.text
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("TABLA DE NÚMEROS (00 - 99)", PADDING + gridCardPadding, y + gridCardPadding + 28f, sectionPaint)

        val gridStartY = y + gridCardPadding + 56f
        val cellNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = cellSize * 0.39f
        }
        val strikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }

        for (i in 0..99) {
            val row = i / 10
            val col = i % 10
            val numStr = i.toString().padStart(2, '0')
            val entry = raffle.entryFor(numStr)
            val cx = PADDING + gridCardPadding + col * (cellSize + cellGap)
            val cy = gridStartY + row * (cellSize + cellGap)
            val cellRect = RectF(cx, cy, cx + cellSize, cy + cellSize)

            when (entry.status) {
                NumberStatus.FREE -> {
                    paint.style = Paint.Style.FILL
                    paint.color = pal.accentSoft
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2f
                    paint.color = pal.accent
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    cellNumPaint.color = pal.text
                    drawCenteredText(canvas, numStr, cellRect, cellNumPaint)
                }
                NumberStatus.RESERVED -> {
                    paint.style = Paint.Style.FILL
                    paint.color = pal.reservedBg
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2f
                    paint.color = pal.reservedBorder
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    cellNumPaint.color = pal.reservedFg
                    drawCenteredText(canvas, numStr, cellRect, cellNumPaint)
                }
                NumberStatus.PAID -> {
                    paint.style = Paint.Style.FILL
                    paint.color = pal.paidBg
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.5f
                    paint.color = pal.paidBorder
                    canvas.drawRoundRect(cellRect, 14f, 14f, paint)
                    cellNumPaint.color = pal.paidFg
                    drawCenteredText(canvas, numStr, cellRect, cellNumPaint)
                    strikePaint.color = pal.paidBorder
                    canvas.drawLine(
                        cellRect.left + 12f,
                        cellRect.bottom - 12f,
                        cellRect.right - 12f,
                        cellRect.top + 12f,
                        strikePaint
                    )
                }
            }
        }

        // Legend inside grid card
        val legendY = gridStartY + gridHeight + 34f
        val legendItems = listOf(
            Triple("Libre", pal.accentSoft, pal.accent),
            Triple("Reservado", pal.reservedBg, pal.reservedBorder),
            Triple("Pagado (tachado)", pal.paidBg, pal.paidBorder)
        )
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var lx = PADDING + gridCardPadding
        legendItems.forEach { (txt, fill, stroke) ->
            val box = RectF(lx, legendY - 18f, lx + 26f, legendY + 8f)
            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawRoundRect(box, 6f, 6f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = stroke
            canvas.drawRoundRect(box, 6f, 6f, paint)
            paint.style = Paint.Style.FILL
            canvas.drawText(txt, box.right + 10f, legendY + 4f, legendPaint)
            lx = box.right + 10f + legendPaint.measureText(txt) + 38f
        }

        y = gridCardRect.bottom + 24f

        // --- Available List Card ---
        val freeRect = RectF(PADDING, y, WIDTH - PADDING, y + freeCardHeight)
        drawCard(canvas, freeRect, 26f, pal, paint)
        canvas.drawText(
            "NÚMEROS DISPONIBLES (${stats.freeCount})",
            PADDING + 32f,
            y + 46f,
            sectionPaint
        )
        canvas.save()
        canvas.translate(PADDING + 32f, y + 70f)
        freeLayout.draw(canvas)
        canvas.restore()
        y = freeRect.bottom + 24f

        // --- Footer Card ---
        val footerRect = RectF(PADDING, y, WIDTH - PADDING, y + footerCardHeight)
        drawCard(canvas, footerRect, 26f, pal, paint)
        if (footerLayout != null) {
            canvas.save()
            canvas.translate(PADDING + 32f, y + 34f)
            footerLayout.draw(canvas)
            canvas.restore()
        } else {
            val emptyFooter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.muted
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("¡Apúntate antes de que se agoten!", footerRect.centerX(), footerRect.centerY() + 9f, emptyFooter)
        }
        y = footerRect.bottom + 36f

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 23f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Generado con RifaPro", WIDTH / 2f, y + 14f, brandPaint)

        saveBitmapToCache(context, bitmap, "rifa_${raffle.shareCode}_disponibles.png")
    }

    suspend fun generateBuyerReceiptCard(
        context: Context,
        raffle: Raffle,
        buyer: BuyerSummary,
        darkTheme: Boolean
    ): File = withContext(Dispatchers.Default) {
        val pal = palette(darkTheme)
        val photo = loadBitmapSafe(raffle.imagePath)
        val allPaid = buyer.reservedNumbers.isEmpty()
        val height = if (photo != null) 1180 else 940

        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(pal.bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cardRect = RectF(PADDING, PADDING, WIDTH - PADDING, height - PADDING)
        drawCard(canvas, cardRect, 36f, pal, paint)

        var y = PADDING
        if (photo != null) {
            val imgRect = RectF(PADDING, y, WIDTH - PADDING, y + 260f)
            val clipPath = Path().apply {
                addRoundRect(imgRect, floatArrayOf(36f, 36f, 36f, 36f, 0f, 0f, 0f, 0f), Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            drawCenterCrop(canvas, photo, imgRect, paint)
            canvas.restore()
            photo.recycle()
            y += 296f
        } else {
            y += 56f
        }

        val badgeText = if (allPaid) "COMPROBANTE · PAGADO" else "COMPROBANTE · RESERVADO"
        val badgeBg = if (allPaid) pal.accentSoft else pal.reservedBg
        val badgeFg = if (allPaid) pal.accent else pal.reservedFg
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeFg
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bw = badgePaint.measureText(badgeText) + 48f
        val bRect = RectF(WIDTH / 2f - bw / 2f, y, WIDTH / 2f + bw / 2f, y + 54f)
        paint.color = badgeBg
        canvas.drawRoundRect(bRect, 27f, 27f, paint)
        drawCenteredText(canvas, badgeText, bRect, badgePaint)
        y += 96f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.text
            textSize = 46f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(raffle.title.take(32), WIDTH / 2f, y, titlePaint)
        y += 66f

        val buyerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 32f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("A nombre de: ${buyer.name}", WIDTH / 2f, y, buyerPaint)
        y += 72f

        val numsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.accent
            textSize = 54f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val numsStr = buyer.numbers.joinToString("  ") { "#$it" }
        val numsLayout = StaticLayout.Builder
            .obtain(numsStr, 0, numsStr.length, numsPaint, (WIDTH - 190f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(12f, 1f)
            .build()
        val numsBox = RectF(95f, y, WIDTH - 95f, y + numsLayout.height + 52f)
        paint.color = pal.accentSoft
        canvas.drawRoundRect(numsBox, 26f, 26f, paint)
        canvas.save()
        canvas.translate(95f, y + 26f)
        numsLayout.draw(canvas)
        canvas.restore()
        y = numsBox.bottom + 54f

        val totalLabel = if (allPaid) "Total pagado" else "Total (${buyer.reservedNumbers.size} pend.)"
        val totalLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.text
            textSize = 62f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(totalLabel, WIDTH / 2f, y, totalLblPaint)
        canvas.drawText(formatMoney(buyer.grandTotal, raffle.currency), WIDTH / 2f, y + 66f, totalValPaint)
        y += 120f

        if (raffle.drawDate.isNotBlank()) {
            canvas.drawText("Sorteo: ${raffle.drawDate}", WIDTH / 2f, y, totalLblPaint)
            y += 42f
        }
        if (raffle.organizerName.isNotBlank()) {
            canvas.drawText("Organiza: ${raffle.organizerName}", WIDTH / 2f, y, totalLblPaint)
        }

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.muted
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("¡Mucha suerte! · RifaPro", WIDTH / 2f, cardRect.bottom - 38f, footPaint)

        saveBitmapToCache(context, bitmap, "comprobante_${buyer.name.filter(Char::isLetterOrDigit).take(12)}.png")
    }

    suspend fun generateWinnerCard(
        context: Context,
        raffle: Raffle,
        winnerNumber: String
    ): File = withContext(Dispatchers.Default) {
        val entry = raffle.entryFor(winnerNumber)
        val bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 1080f, 1080f,
            Color.parseColor("#0B7A5C"),
            Color.parseColor("#052E23"),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 1080f, 1080f, paint)
        paint.shader = null

        val card = RectF(64f, 64f, 1016f, 1016f)
        paint.color = Color.argb(35, 255, 255, 255)
        canvas.drawRoundRect(card, 48f, 48f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.parseColor("#FBBF24")
        canvas.drawRoundRect(card, 48f, 48f, paint)
        paint.style = Paint.Style.FILL

        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FCD34D")
            textSize = 42f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("¡NÚMERO GANADOR!", 540f, 200f, topPaint)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
        }
        canvas.drawCircle(540f, 460f, 190f, circlePaint)

        val winPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1B1200")
            textSize = 180f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(winnerNumber, 540f, 522f, winPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 48f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(raffle.title.take(28), 540f, 750f, titlePaint)

        val winnerName = entry.buyerName.ifBlank { "Sin comprador registrado" }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7F3D0")
            textSize = 42f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(winnerName, 540f, 822f, namePaint)

        if (raffle.prize.isNotBlank()) {
            val prizePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Premio: ${raffle.prize}", 540f, 886f, prizePaint)
        }

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("RifaPro", 540f, 962f, brand)

        saveBitmapToCache(context, bitmap, "ganador_${raffle.shareCode}_$winnerNumber.png")
    }

    private fun drawCard(canvas: Canvas, rect: RectF, radius: Float, pal: CardPalette, paint: Paint) {
        paint.style = Paint.Style.FILL
        paint.color = pal.card
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = pal.cardBorder
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawCenteredText(canvas: Canvas, text: String, rect: RectF, paint: Paint) {
        val oldAlign = paint.textAlign
        paint.textAlign = Paint.Align.CENTER
        val fm = paint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, rect.centerX(), baseline, paint)
        paint.textAlign = oldAlign
    }

    private fun makeStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1f)
            .build()
    }

    private fun loadBitmapSafe(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val f = File(path)
        if (!f.exists()) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dest: RectF, paint: Paint) {
        val srcRatio = src.width.toFloat() / src.height.toFloat()
        val dstRatio = dest.width() / dest.height()
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (src.height * dstRatio).toInt()
            val left = (src.width - cropW) / 2
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / dstRatio).toInt()
            val top = (src.height - cropH) / 2
            Rect(0, top, src.width, top + cropH)
        }
        canvas.drawBitmap(src, srcRect, dest, paint)
    }

    private fun saveBitmapToCache(context: Context, bitmap: Bitmap, fileName: String): File {
        val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()
        return file
    }

    fun shareImage(context: Context, file: File, caption: String? = null) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!caption.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir imagen de la rifa"))
    }

    fun shareText(context: Context, text: String, title: String = "Compartir rifa") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun openWhatsApp(context: Context, phone: String, message: String): Boolean {
        val digits = normalizePhoneForWhatsApp(phone)
        val url = if (digits.length >= 7) {
            "https://wa.me/$digits?text=${Uri.encode(message)}"
        } else {
            "https://wa.me/?text=${Uri.encode(message)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
