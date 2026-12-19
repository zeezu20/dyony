package com.example.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

    private fun loadFonts(context: Context) {
        if (cairoRegular == null) {
            cairoRegular = ResourcesCompat.getFont(context, R.font.cairo_regular)
        }
        if (cairoBold == null) {
            cairoBold = ResourcesCompat.getFont(context, R.font.cairo_bold)
        }
    }

    suspend fun exportAllDebtsPdf(
        context: Context,
        parties: List<Party>,
        debts: List<Debt>,
        payments: List<Payment>
    ): File? = withContext(Dispatchers.IO) {
        loadFonts(context)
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
                title = "تقرير سجل الديون الشامل — تطبيق ديوني",
                subtitle = "تاريخ التصدير: ${formatArabicDate(System.currentTimeMillis())} • عدد الجهات: ${parties.size}"
            )

            // Summary block
            y = drawRtlLine(
                canvas = canvas,
                text = "ملخص المحفظة:  إعطاء الدين (لنا): ${formatUsd(creditUsd)} / ${formatIqd(creditIqd)}   |   علينا / مسدد: ${formatUsd(debitUsd)} / ${formatIqd(debitIqd)}",
                y = y,
                color = Color.parseColor("#0F172A"),
                size = 11f,
                bold = true
            )
            y = drawDivider(canvas, y + 4f)

            for (party in parties) {
                val pDebts = debtsByParty[party.id].orEmpty()
                if (y > PAGE_HEIGHT - 120f) {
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
                    text = "${party.name}  ${if (party.phone.isNotBlank()) "(${party.phone})" else ""}  —  الصافي: $netStr",
                    y = y + 4f,
                    color = Color.parseColor("#1565C0"),
                    size = 12f,
                    bold = true
                )

                for (d in pDebts) {
                    if (y > PAGE_HEIGHT - 70f) {
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                    val paid = paymentsByDebt[d.id].orEmpty().sumOf { it.amount }
                    val rem = (d.amount - paid).coerceAtLeast(0.0)
                    val typeLabel = if (d.type == "credit") "إعطاء دين" else "دين علينا"
                    val rec = if (!d.recordedBy.isNullOrBlank()) " • سجّله: ${d.recordedBy}" else ""
                    val note = if (!d.note.isNullOrBlank()) " • ${d.note}" else ""
                    y = drawRtlLine(
                        canvas = canvas,
                        text = "  • ${formatArabicDate(d.date)} | $typeLabel: ${formatAmount(d.amount, d.currency)} | المتبقي: ${formatAmount(rem, d.currency)}$rec$note",
                        y = y,
                        color = Color.parseColor("#334155"),
                        size = 10f,
                        bold = false
                    )
                }
                y = drawDivider(canvas, y + 4f)
            }

            doc.finishPage(page)
            context.cacheDir.mkdirs()
            val fileName = "تقرير-الديون-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.pdf"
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
        payments: List<Payment>
    ): File? = withContext(Dispatchers.IO) {
        loadFonts(context)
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
                title = "كشف حساب الزبون: ${party.name}",
                subtitle = "الهاتف: ${party.phone.ifBlank { "غير مسجل" }} • الرمز المرجعي: ${party.shareCode} • ${formatArabicDate(System.currentTimeMillis())}"
            )

            if (totalGivenUsd > 0 || totalPaidUsd > 0) {
                y = drawRtlLine(
                    canvas = canvas,
                    text = "بالدولار ($): مجموع الديون ${formatUsd(totalGivenUsd)}  |  مجموع المدفوعات ${formatUsd(totalPaidUsd)}  |  المتبقي ${(totalGivenUsd - totalPaidUsd).coerceAtLeast(0.0).let { formatUsd(it) }}",
                    y = y,
                    color = Color.parseColor("#0F9D58"),
                    size = 11f,
                    bold = true
                )
            }
            if (totalGivenIqd > 0 || totalPaidIqd > 0) {
                y = drawRtlLine(
                    canvas = canvas,
                    text = "بالدينار (د.ع): مجموع الديون ${formatIqd(totalGivenIqd)}  |  مجموع المدفوعات ${formatIqd(totalPaidIqd)}  |  المتبقي ${(totalGivenIqd - totalPaidIqd).coerceAtLeast(0.0).let { formatIqd(it) }}",
                    y = y,
                    color = Color.parseColor("#1565C0"),
                    size = 11f,
                    bold = true
                )
            }
            y = drawDivider(canvas, y + 6f)

            for (d in partyDebts) {
                if (y > PAGE_HEIGHT - 90f) {
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }
                val dPayments = paymentsByDebt[d.id].orEmpty()
                val paid = dPayments.sumOf { it.amount }
                val rem = (d.amount - paid).coerceAtLeast(0.0)
                val typeLabel = if (d.type == "credit") "↑ إعطاء الدين (لنا عليه)" else "↓ دين علينا (له علينا)"
                val rec = if (!d.recordedBy.isNullOrBlank()) " | سجّله: ${d.recordedBy}" else ""

                y = drawRtlLine(
                    canvas = canvas,
                    text = "$typeLabel  —  ${formatAmount(d.amount, d.currency)}  (المتبقي: ${formatAmount(rem, d.currency)})",
                    y = y + 2f,
                    color = if (d.type == "credit") Color.parseColor("#0F9D58") else Color.parseColor("#E11D48"),
                    size = 11.5f,
                    bold = true
                )
                y = drawRtlLine(
                    canvas = canvas,
                    text = "التاريخ: ${formatArabicDate(d.date)}$rec${if (!d.note.isNullOrBlank()) " | ملاحظة: ${d.note}" else ""}",
                    y = y,
                    color = Color.parseColor("#475569"),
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
                if (y > PAGE_HEIGHT - 90f) {
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }
                y = drawDivider(canvas, y + 4f)
                y = drawRtlLine(
                    canvas = canvas,
                    text = "سجل الدفعات وتواريخها (${flatPayments.size})",
                    y = y,
                    color = Color.parseColor("#0F172A"),
                    size = 12f,
                    bold = true
                )
                for (p in flatPayments) {
                    if (y > PAGE_HEIGHT - 60f) {
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                    val linkedDebt = debtById[p.debtId]
                    val currency = linkedDebt?.currency ?: "USD"
                    val debtInfo = if (linkedDebt != null) {
                        "  •  دين بتاريخ ${formatArabicDate(linkedDebt.date)} (${formatAmount(linkedDebt.amount, linkedDebt.currency)})"
                    } else ""
                    val by = if (!p.recordedBy.isNullOrBlank()) "  •  سجّله: ${p.recordedBy}" else ""
                    y = drawRtlLine(
                        canvas = canvas,
                        text = "  •  ${formatArabicDate(p.date)}  —  دفعة: ${formatAmount(p.amount, currency)}$debtInfo$by",
                        y = y,
                        color = Color.parseColor("#334155"),
                        size = 10f,
                        bold = false
                    )
                }
            } else {
                y = drawDivider(canvas, y + 4f)
                y = drawRtlLine(
                    canvas = canvas,
                    text = "سجل الدفعات: لا توجد دفعات مسجلة",
                    y = y,
                    color = Color.parseColor("#64748B"),
                    size = 10f,
                    bold = false
                )
            }

            doc.finishPage(page)
            context.cacheDir.mkdirs()
            val safeName = party.name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').take(30).ifEmpty { "زبون" }
            val dateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val fileName = "كشف-حساب-${safeName}-${dateLabel}.pdf"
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
        val bgPaint = Paint().apply { color = Color.parseColor("#1565C0") }
        canvas.drawRoundRect(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 68f, 12f, 12f, bgPaint)
        var y = drawRtlLine(canvas, title, MARGIN + 10f, Color.WHITE, 14f, bold = true, width = CONTENT_WIDTH - 24, x = MARGIN + 12f)
        y = drawRtlLine(canvas, subtitle, y + 2f, Color.parseColor("#DBEAFE"), 10f, bold = false, width = CONTENT_WIDTH - 24, x = MARGIN + 12f)
        return kotlin.math.max(y + 18f, MARGIN + 82f)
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
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paint)
        return y + 8f
    }
}
