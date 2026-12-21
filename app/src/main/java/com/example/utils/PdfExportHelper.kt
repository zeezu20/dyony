package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.Debt
import com.example.data.Party
import com.example.data.Payment
import com.example.ui.components.formatAmount
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatIqd
import com.example.ui.components.formatUsd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfExportHelper {

    private const val PAGE_WIDTH = 595 // A4
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - 72)

    private var cairoRegular: Typeface? = null
    private var cairoBold: Typeface? = null
    private var appIcon: Bitmap? = null

    // Diwani 1.097 ledger palette (printed on white paper, so AA-safe tones).
    private const val INK = "#0F1110"
    private const val INK_SOFT = "#334155"
    private const val INK_MUTED = "#64748B"
    private const val GOLD = "#C9A24A"
    private const val GOLD_SOFT = "#EBCB77"
    private const val CREDIT = "#2F7D55"
    private const val DEBIT = "#9C4646"
    private const val DIVIDER = "#E2E8F0"

    private fun loadFonts(context: Context) {
        if (cairoRegular == null) {
            cairoRegular = ResourcesCompat.getFont(context, R.font.cairo_regular)
        }
        if (cairoBold == null) {
            cairoBold = ResourcesCompat.getFont(context, R.font.cairo_bold)
        }
    }

    /** Loads the real launcher artwork once so every page carries the app identity. */
    private fun loadAppIcon(context: Context) {
        if (appIcon == null) {
            appIcon = try {
                BitmapFactory.decodeResource(context.resources, R.drawable.dypn_icon)
            } catch (_: Throwable) {
                null
            }
        }
    }

    suspend fun exportAllDebtsPdf(
        context: Context,
        parties: List<Party>,
        debts: List<Debt>,
        payments: List<Payment>,
        isArabic: Boolean = true
    ): File? = withContext(Dispatchers.IO) {
        loadFonts(context)
        loadAppIcon(context)
        val doc = PdfDocument()
        try {
            val paymentsByDebt = payments.groupBy { it.debtId }
            val debtsByParty = debts.groupBy { it.partyId }

            var creditUsd = 0.0
            var debitUsd = 0.0
            var creditIqd = 0.0
            var debitIqd = 0.0

            for (d in debts) {
                val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                val rem = (d.amount - paid).coerceAtLeast(0.0)
                if (d.currency == "IQD") {
                    if (d.type == "credit") creditIqd += rem else debitIqd += rem
                } else {
                    if (d.type == "credit") creditUsd += rem else debitUsd += rem
                }
            }

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawHeaderBanner(
                canvas = canvas,
                title = if (isArabic) "تقرير سجل الديون الشامل — تطبيق ديوني" else "Full Debt Ledger Report — Diwani",
                subtitle = if (isArabic) "تاريخ التصدير: ${formatArabicDate(System.currentTimeMillis())} • عدد الجهات: ${parties.size}"
                else "Exported: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())} • Parties: ${parties.size}"
            )

            // Summary block
            y = drawRtlLine(
                canvas = canvas,
                text = if (isArabic) "ملخص المحفظة:  إعطاء الدين (لنا): ${formatUsd(creditUsd)} / ${formatIqd(creditIqd)}   |   علينا / مسدد: ${formatUsd(debitUsd)} / ${formatIqd(debitIqd)}"
                else "Portfolio summary:  Owed to us: ${formatUsd(creditUsd)} / ${formatIqd(creditIqd)}   |   Owed by us / paid: ${formatUsd(debitUsd)} / ${formatIqd(debitIqd)}",
                y = y,
                color = Color.parseColor(INK),
                size = 11f,
                bold = true
            )
            y = drawDivider(canvas, y + 4f)

            for (party in parties) {
                val pDebts = debtsByParty[party.id].orEmpty()
                if (y > PAGE_HEIGHT - 130f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }

                var netUsd = 0.0
                var netIqd = 0.0
                for (d in pDebts) {
                    val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                    val rem = (d.amount - paid).coerceAtLeast(0.0)
                    val sign = if (d.type == "credit") 1.0 else -1.0
                    if (d.currency == "IQD") netIqd += sign * rem else netUsd += sign * rem
                }

                val netStr = buildList {
                    if (netUsd != 0.0) add(formatAmount(kotlin.math.abs(netUsd), "USD") + if (netUsd > 0) " (لنا)" else " (علينا)")
                    if (netIqd != 0.0) add(formatAmount(kotlin.math.abs(netIqd), "IQD") + if (netIqd > 0) " (لنا)" else " (علينا)")
                }.ifEmpty { listOf("خالص") }.joinToString(" • ")

                y = drawRtlLine(
                    canvas = canvas,
                    text = "${party.name}  ${if (party.phone.isNotBlank()) "(${party.phone})" else ""}  —  ${if (isArabic) "الصافي" else "Net"}: $netStr",
                    y = y + 4f,
                    color = Color.parseColor(GOLD),
                    size = 12f,
                    bold = true
                )

                for (d in pDebts) {
                    if (y > PAGE_HEIGHT - 90f) {
                        drawFooter(canvas, pageNumber)
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                    val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                    val rem = (d.amount - paid).coerceAtLeast(0.0)
                    val typeLabel = if (isArabic) {
                        if (d.type == "credit") "إعطاء دين" else "دين علينا"
                    } else {
                        if (d.type == "credit") "Credit given" else "Debt owed by us"
                    }
                    val rec = if (!d.recordedBy.isNullOrBlank()) " • ${if (isArabic) "سجّله" else "by"}: ${d.recordedBy}" else ""
                    val note = if (!d.note.isNullOrBlank()) " • ${d.note}" else ""
                    y = drawRtlLine(
                        canvas = canvas,
                        text = "  • ${formatArabicDate(d.date)} | $typeLabel: ${formatAmount(d.amount, d.currency)} | ${if (isArabic) "المتبقي" else "Remaining"}: ${formatAmount(rem, d.currency)}$rec$note",
                        y = y,
                        color = Color.parseColor(INK_SOFT),
                        size = 10f,
                        bold = false
                    )
                }
                y = drawDivider(canvas, y + 4f)
            }

            drawFooter(canvas, pageNumber)
            doc.finishPage(page)
            context.cacheDir.mkdirs()
            val fileName = if (isArabic)
                "تقرير-الديون-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.pdf"
            else
                "Diwani-Debts-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.pdf"
            val outFile = File(context.cacheDir, fileName)
            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
            outFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            try { doc.close() } catch (_: Exception) {}
        }
    }

    suspend fun exportPartyStatementPdf(
        context: Context,
        party: Party,
        partyDebts: List<Debt>,
        payments: List<Payment>,
        isArabic: Boolean = true
    ): File? = withContext(Dispatchers.IO) {
        loadFonts(context)
        loadAppIcon(context)
        val doc = PdfDocument()
        try {
            val paymentsByDebt = payments.groupBy { it.debtId }
            var totalGivenUsd = 0.0
            var totalPaidUsd = 0.0
            var totalGivenIqd = 0.0
            var totalPaidIqd = 0.0

            for (d in partyDebts) {
                val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                if (d.currency == "IQD") {
                    totalGivenIqd += d.amount
                    totalPaidIqd += paid
                } else {
                    totalGivenUsd += d.amount
                    totalPaidUsd += paid
                }
            }

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawHeaderBanner(
                canvas = canvas,
                title = if (isArabic) "كشف حساب الزبون: ${party.name}" else "Customer Statement: ${party.name}",
                subtitle = if (isArabic)
                    "الهاتف: ${party.phone.ifBlank { "غير مسجل" }} • الرمز المرجعي: ${party.shareCode} • ${formatArabicDate(System.currentTimeMillis())}"
                else
                    "Phone: ${party.phone.ifBlank { "N/A" }} • Ref: ${party.shareCode} • ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}"
            )

            if (totalGivenUsd > 0 || totalPaidUsd > 0) {
                y = drawRtlLine(
                    canvas = canvas,
                    text = if (isArabic)
                        "بالدولار ($): مجموع الديون ${formatUsd(totalGivenUsd)}  |  مجموع المدفوعات ${formatUsd(totalPaidUsd)}  |  المتبقي ${(totalGivenUsd - totalPaidUsd).coerceAtLeast(0.0).let { formatUsd(it) }}"
                    else
                        "USD ($): Total debts ${formatUsd(totalGivenUsd)}  |  Total payments ${formatUsd(totalPaidUsd)}  |  Remaining ${(totalGivenUsd - totalPaidUsd).coerceAtLeast(0.0).let { formatUsd(it) }}",
                    y = y,
                    color = Color.parseColor(CREDIT),
                    size = 11f,
                    bold = true
                )
            }
            if (totalGivenIqd > 0 || totalPaidIqd > 0) {
                y = drawRtlLine(
                    canvas = canvas,
                    text = if (isArabic)
                        "بالدينار (د.ع): مجموع الديون ${formatIqd(totalGivenIqd)}  |  مجموع المدفوعات ${formatIqd(totalPaidIqd)}  |  المتبقي ${(totalGivenIqd - totalPaidIqd).coerceAtLeast(0.0).let { formatIqd(it) }}"
                    else
                        "IQD (د.ع): Total debts ${formatIqd(totalGivenIqd)}  |  Total payments ${formatIqd(totalPaidIqd)}  |  Remaining ${(totalGivenIqd - totalPaidIqd).coerceAtLeast(0.0).let { formatIqd(it) }}",
                    y = y,
                    color = Color.parseColor(GOLD),
                    size = 11f,
                    bold = true
                )
            }
            y = drawDivider(canvas, y + 6f)

            for (d in partyDebts) {
                if (y > PAGE_HEIGHT - 105f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }
                val dPayments = paymentsByDebt[d.id].orEmpty()
                val paid = dPayments.sumOf { it.amount }
                val rem = (d.amount - paid).coerceAtLeast(0.0)
                val typeLabel = if (isArabic) {
                    if (d.type == "credit") "↑ إعطاء الدين (لنا عليه)" else "↓ دين علينا (له علينا)"
                } else {
                    if (d.type == "credit") "↑ Credit given (owed to us)" else "↓ Debt owed by us"
                }
                val rec = if (!d.recordedBy.isNullOrBlank()) " | ${if (isArabic) "سجّله" else "by"}: ${d.recordedBy}" else ""

                y = drawRtlLine(
                    canvas = canvas,
                    text = "$typeLabel  —  ${formatAmount(d.amount, d.currency)}  (${if (isArabic) "المتبقي" else "Remaining"}: ${formatAmount(rem, d.currency)})",
                    y = y + 2f,
                    color = if (d.type == "credit") Color.parseColor(CREDIT) else Color.parseColor(DEBIT),
                    size = 11.5f,
                    bold = true
                )
                y = drawRtlLine(
                    canvas = canvas,
                    text = "${if (isArabic) "التاريخ" else "Date"}: ${formatArabicDate(d.date)}$rec${if (!d.note.isNullOrBlank()) " | ${if (isArabic) "ملاحظة" else "Note"}: ${d.note}" else ""}",
                    y = y,
                    color = Color.parseColor(INK_SOFT),
                    size = 10f,
                    bold = false
                )
                y = drawDivider(canvas, y + 2f)
            }

            // Payments history at the bottom (date + amount + related debt)
            val debtById = partyDebts.associateBy { it.id }
            val flatPayments = partyDebts
                .flatMap { d -> paymentsByDebt[d.id].orEmpty() }
                .sortedByDescending { it.date }
            if (flatPayments.isNotEmpty()) {
                if (y > PAGE_HEIGHT - 105f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }
                y = drawDivider(canvas, y + 4f)
                y = drawRtlLine(
                    canvas = canvas,
                    text = if (isArabic) "سجل الدفعات وتواريخها (${flatPayments.size})" else "Payments history (${flatPayments.size})",
                    y = y,
                    color = Color.parseColor(INK),
                    size = 12f,
                    bold = true
                )
                for (p in flatPayments) {
                    if (y > PAGE_HEIGHT - 78f) {
                        drawFooter(canvas, pageNumber)
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                    val linkedDebt = debtById[p.debtId]
                    val currency = linkedDebt?.currency ?: "USD"
                    val debtInfo = if (linkedDebt != null) {
                        if (isArabic) "  •  دين بتاريخ ${formatArabicDate(linkedDebt.date)} (${formatAmount(linkedDebt.amount, linkedDebt.currency)})"
                        else "  •  Debt on ${formatArabicDate(linkedDebt.date)} (${formatAmount(linkedDebt.amount, linkedDebt.currency)})"
                    } else ""
                    val by = if (!p.recordedBy.isNullOrBlank()) "  •  ${if (isArabic) "سجّله" else "by"}: ${p.recordedBy}" else ""
                    y = drawRtlLine(
                        canvas = canvas,
                        text = "  •  ${formatArabicDate(p.date)}  —  ${if (isArabic) "دفعة" else "Payment"}: ${formatAmount(p.amount, currency)}$debtInfo$by",
                        y = y,
                        color = Color.parseColor(INK_SOFT),
                        size = 10f,
                        bold = false
                    )
                }
            } else {
                y = drawDivider(canvas, y + 4f)
                y = drawRtlLine(
                    canvas = canvas,
                    text = if (isArabic) "سجل الدفعات: لا توجد دفعات مسجلة" else "Payments history: no recorded payments",
                    y = y,
                    color = Color.parseColor(INK_MUTED),
                    size = 10f,
                    bold = false
                )
            }

            drawFooter(canvas, pageNumber)
            doc.finishPage(page)
            context.cacheDir.mkdirs()
            val safeName = party.name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').take(30)
                .ifEmpty { if (isArabic) "زبون" else "Customer" }
            val dateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val fileName = if (isArabic) "كشف-حساب-${safeName}-${dateLabel}.pdf"
            else "Statement-${safeName}-${dateLabel}.pdf"
            val outFile = File(context.cacheDir, fileName)
            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
            outFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            try { doc.close() } catch (_: Exception) {}
        }
    }

    private fun drawHeaderBanner(canvas: Canvas, title: String, subtitle: String): Float {
        val bannerTop = MARGIN
        val bannerHeight = 76f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(INK) }
        canvas.drawRoundRect(MARGIN, bannerTop, PAGE_WIDTH - MARGIN, bannerTop + bannerHeight, 12f, 12f, bgPaint)

        // Thin gold accent line at the bottom of the warm dark banner (Diwani 1.097 identity).
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(GOLD) }
        canvas.drawRect(MARGIN + 12f, bannerTop + bannerHeight - 2.5f, PAGE_WIDTH - MARGIN - 12f, bannerTop + bannerHeight, accent)

        val iconSize = 40f
        val gap = 10f
        val iconX = PAGE_WIDTH - MARGIN - 12f - iconSize
        val iconY = bannerTop + (bannerHeight - iconSize) / 2f
        val icon = appIcon
        if (icon != null) {
            canvas.save()
            val clip = Path().apply {
                addRoundRect(RectF(iconX, iconY, iconX + iconSize, iconY + iconSize), 10f, 10f, Path.Direction.CW)
            }
            canvas.clipPath(clip)
            canvas.drawBitmap(icon, null, RectF(iconX, iconY, iconX + iconSize, iconY + iconSize), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }

        val textWidth = (CONTENT_WIDTH - 24 - iconSize - gap).toInt().coerceAtLeast(120)
        var y = drawRtlLine(canvas, title, bannerTop + 12f, Color.parseColor("#F2F0E9"), 14f, bold = true, width = textWidth, x = MARGIN + 12f)
        y = drawRtlLine(canvas, subtitle, y + 2f, Color.parseColor("#B9BDB6"), 9.5f, bold = false, width = textWidth, x = MARGIN + 12f)
        return kotlin.math.max(y + 14f, bannerTop + bannerHeight + 10f)
    }

    /** Footer on every page: free app for the sake of Allah + developer credit AZMZ. */
    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val lineY = PAGE_HEIGHT - 56f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(DIVIDER)
            strokeWidth = 1f
        }
        canvas.drawLine(MARGIN, lineY, PAGE_WIDTH - MARGIN, lineY, paint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(INK_MUTED)
            textSize = 8.5f
            typeface = cairoRegular ?: Typeface.DEFAULT
        }
        val footerText = "تطبيق ديوني • تطوير: AZMZ • مجاني بالكامل ولوجه الله — نسألكم الدعاء لنا • جميع الحقوق محفوظة © AZMZ"
        val rtl = StaticLayout.Builder
            .obtain(
                footerText,
                0,
                footerText.length,
                textPaint,
                PAGE_WIDTH - 140
            )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .build()
        canvas.save()
        canvas.translate(MARGIN, lineY + 7f)
        rtl.draw(canvas)
        canvas.restore()

        val pagePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(INK_MUTED)
            textSize = 8.5f
            typeface = cairoBold ?: Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("$pageNumber", PAGE_WIDTH - MARGIN, lineY + 17f, pagePaint)
    }

    private fun drawRtlLine(
        canvas: Canvas,
        text: String,
        y: Float,
        color: Int,
        size: Float,
        bold: Boolean,
        width: Int = CONTENT_WIDTH,
        x: Float = MARGIN
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            this.typeface = (if (bold) cairoBold else cairoRegular)
                ?: if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setLineSpacing(2f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height + 4f
    }

    private fun drawDivider(canvas: Canvas, y: Float): Float {
        val paint = Paint().apply {
            color = Color.parseColor(DIVIDER)
            strokeWidth = 1f
        }
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint)
        return y + 8f
    }
}
