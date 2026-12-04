package com.qdash.presentation.simulator

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a clean, print-ready A4 PDF document for the active Algérie Poste
 * simulator form (Chèque Postal or SFP 01 / Chèque Secours).
 */
object PostalDocumentPdfExporter {

    suspend fun exportToPdf(
        context: Context,
        uiState: DocumentSimulatorUiState,
        amountInWords: String?
    ): File = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val isCheque = uiState.selectedDocType == DocumentType.CHEQUE
        val prefix = if (isCheque) "qdash_cheque_ccp" else "qdash_sfp01"
        val file = File(reportsDir, "${prefix}_${System.currentTimeMillis()}.pdf")

        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            // Algérie Poste Authentic Colors
            val posteBlue = Color.parseColor("#1565C0")
            val posteYellow = Color.parseColor("#F8C91C")
            val creamBg = Color.parseColor(if (isCheque) "#FCF8E3" else "#FEF8CE")
            val inkBlue = Color.parseColor("#0F2B8C")
            val darkText = Color.parseColor("#1E293B")
            val mutedText = Color.parseColor("#475569")

            // Outer frame
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = creamBg }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = posteBlue
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            val cardRect = RectF(32f, 40f, 563f, if (isCheque) 440f else 660f)
            canvas.drawRoundRect(cardRect, 14f, 14f, bgPaint)
            canvas.drawRoundRect(cardRect, 14f, 14f, borderPaint)

            // Header stripe
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = posteBlue }
            canvas.drawRoundRect(RectF(32f, 40f, 563f, 102f), 14f, 14f, headerPaint)
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = posteYellow }
            canvas.drawRect(32f, 96f, 563f, 104f, accentPaint)

            val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = posteYellow
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val docTitle = if (isCheque) "بريد الجزائر — نموذج الصك البريدي (Chèque CCP)" else "بريد الجزائر — استمارة شاك سوكور (SFP 01)"
            canvas.drawText(docTitle, 297.5f, 68f, headerTitlePaint)
            canvas.drawText("ALGÉRIE POSTE • نموذج توضيحي جاهز للطباعة من تطبيق قداشّ", 297.5f, 88f, headerSubPaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedText
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkBlue
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1f
            }

            var y = 140f
            fun drawRow(label: String, value: String) {
                canvas.drawText(label, 540f, y, labelPaint)
                canvas.drawText(value.ifBlank { "—" }, 540f, y + 20f, valuePaint)
                canvas.drawLine(52f, y + 30f, 543f, y + 30f, linePaint)
                y += 48f
            }

            if (isCheque) {
                drawRow("المبلغ بالأرقام (دج):", if (uiState.chequeAmount.isNotBlank()) "${uiState.chequeAmount} DA" else "—")
                drawRow("المبلغ بالحروف:", amountInWords ?: "—")
                drawRow("لأمر المستفيد (À l'ordre de):", uiState.chequeBeneficiary)
                val ccpCombined = buildString {
                    append(uiState.chequeCcp)
                    if (uiState.chequeKey.isNotBlank()) append("  /  المفتاح: ${uiState.chequeKey}")
                }
                drawRow("رقم الحساب البريدي (CCP):", ccpCombined)
                drawRow("صاحب الحساب:", uiState.chequeAccountHolder)
                drawRow("المكان والتاريخ:", "${uiState.chequePlace.ifBlank { "الجزائر" }} — ${uiState.chequeDate.ifBlank { "اليوم" }}")
            } else {
                val opLabel = when (uiState.sfpOperation) {
                    SfpOperationType.VERSEMENT -> "إيداع (Versement)"
                    SfpOperationType.RETRAIT -> "سحب (Retrait)"
                    SfpOperationType.VIREMENT -> "تحويل (Virement)"
                }
                drawRow("نوع العملية:", opLabel)
                drawRow("المبلغ بالأرقام (دج):", if (uiState.sfpAmount.isNotBlank()) "${uiState.sfpAmount} DA" else "—")
                drawRow("المبلغ بالحروف:", amountInWords ?: "—")
                val ccpCombined = buildString {
                    append(uiState.sfpCcp)
                    if (uiState.sfpKey.isNotBlank()) append("  /  المفتاح: ${uiState.sfpKey}")
                }
                drawRow("رقم الحساب البريدي (CCP):", ccpCombined)
                drawRow("المستفيد:", "${uiState.sfpBeneficiaryNom} ${uiState.sfpBeneficiaryPrenom}".trim())
                drawRow("المرسل / المودع:", "${uiState.sfpSenderNom} ${uiState.sfpSenderPrenom}".trim())
                drawRow("السبب / الملاحظة:", uiState.sfpMotif)
                drawRow("المكان والتاريخ:", "${uiState.sfpPlace.ifBlank { "الجزائر" }} — ${uiState.sfpDate.ifBlank { "اليوم" }}")
            }

            // Footer note
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkText
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "تنبيه: هذه الوثيقة مرجع مساعد لملء الاستمارة الرسمية في مكتب بريد الجزائر بدقة دون أخطاء.",
                297.5f,
                790f,
                footerPaint
            )

            pdf.finishPage(page)
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }
        } finally {
            pdf.close()
        }
        file
    }
}
