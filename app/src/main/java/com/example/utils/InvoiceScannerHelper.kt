package com.example.utils

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InvoiceData(
    val customerName: String? = null,
    val paidAmount: Double? = null,
    val balanceDue: Double? = null,
    val totalAmountDue: Double? = null,
    val dateStr: String? = null,
    val monthStr: String? = null,
    val receiptNo: String? = null,
    val note: String? = null,
    val rawResponse: String? = null
)

/**
 * Offline invoice scanner. Reads the selected image with the bundled Tesseract
 * Arabic + English models and parses the receipt fields locally.
 *
 * The previous implementation called Gemini over the network; that path has been
 * removed so the scanner works in airplane mode and never sends financial data
 * off the device.
 */
object InvoiceScannerHelper {

    suspend fun scanInvoiceImage(
        context: Context,
        imageUri: Uri,
        onProgress: ((InvoiceOcrEngine.Progress) -> Unit)? = null
    ): Result<InvoiceData> = withContext(Dispatchers.IO) {
        try {
            val rawText = InvoiceOcrEngine.recognize(context, imageUri, onProgress)
            if (rawText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("لم يتم العثور على نص واضح في الصورة. جرّب تصوير الفاتورة بإضاءة جيدة وبشكل مستقيم.")
                )
            }

            val parsed = InvoiceTextParser.parse(rawText)
            val invoice = InvoiceData(
                customerName = parsed.customerName,
                paidAmount = parsed.paidAmount,
                balanceDue = parsed.balanceDue,
                totalAmountDue = parsed.totalAmountDue,
                dateStr = parsed.dateStr,
                monthStr = parsed.monthStr,
                receiptNo = parsed.receiptNo,
                note = parsed.note,
                rawResponse = rawText.trim()
            )

            if (invoice.customerName == null &&
                invoice.paidAmount == null &&
                invoice.balanceDue == null &&
                invoice.totalAmountDue == null &&
                invoice.dateStr == null &&
                invoice.receiptNo == null
            ) {
                Result.failure(
                    IllegalStateException(
                        "تمت قراءة الصورة لكن لم أتعرف على حقول الفاتورة. جرّب صورة أوضح أو أدخل البيانات يدوياً."
                    )
                )
            } else {
                Result.success(invoice)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
