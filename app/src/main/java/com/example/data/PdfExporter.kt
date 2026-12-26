package com.example.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import org.json.JSONArray
import java.io.OutputStream

object PdfExporter {

    fun generatePdfReport(record: CountRecord, outputStream: OutputStream) {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 size at 72 DPI (approx)
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val paint = Paint().apply {
            isAntiAlias = true
        }

        val titlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 22f
            isFakeBoldText = true
            color = Color.parseColor("#090D16")
        }

        val subtitlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 12f
            color = Color.parseColor("#64748B")
        }

        val bodyPaint = Paint().apply {
            isAntiAlias = true
            textSize = 11f
            color = Color.parseColor("#1E293B")
        }

        val linePaint = Paint().apply {
            isAntiAlias = true
            strokeWidth = 1f
            color = Color.parseColor("#CBD5E1")
        }

        var yPos = 50f
        val leftMargin = 40f
        val rightMargin = 555f

        // App Branding Header
        paint.textSize = 16f
        paint.isFakeBoldText = true
        paint.color = Color.parseColor("#00E5FF")
        canvas.drawText("PIECECOUNT AI • INSPECTION REPORT", leftMargin, yPos, paint)
        yPos += 24f

        // Title
        canvas.drawText(record.title, leftMargin, yPos, titlePaint)
        yPos += 20f

        // Date & Category
        canvas.drawText("Date: ${record.formattedDate}  •  Category: ${record.categoryFilter}", leftMargin, yPos, subtitlePaint)
        yPos += 16f
        canvas.drawText("Detection Mode: ${record.mode}  •  Confidence Threshold: ${(record.confidenceThreshold * 100).toInt()}%", leftMargin, yPos, subtitlePaint)
        yPos += 24f

        // Divider Line
        canvas.drawLine(leftMargin, yPos, rightMargin, yPos, linePaint)
        yPos += 24f

        // Summary Box Background
        val boxPaint = Paint().apply {
            isAntiAlias = true
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 70f, 12f, 12f, boxPaint)

        // Summary Stats inside box
        paint.textSize = 28f
        paint.isFakeBoldText = true
        paint.color = Color.parseColor("#090D16")
        canvas.drawText("${record.totalCount}", leftMargin + 20f, yPos + 42f, paint)

        paint.textSize = 10f
        paint.isFakeBoldText = true
        paint.color = Color.parseColor("#64748B")
        canvas.drawText("TOTAL PIECES COUNTED", leftMargin + 20f, yPos + 58f, paint)

        if (record.breakdownSummary.isNotBlank()) {
            paint.textSize = 11f
            paint.isFakeBoldText = false
            paint.color = Color.parseColor("#1E293B")
            canvas.drawText("Breakdown: ${record.breakdownSummary}", leftMargin + 180f, yPos + 40f, paint)
        }

        yPos += 95f

        // Notes section if present
        if (record.notes.isNotBlank()) {
            paint.textSize = 13f
            paint.isFakeBoldText = true
            paint.color = Color.parseColor("#090D16")
            canvas.drawText("Inspection Notes", leftMargin, yPos, paint)
            yPos += 18f

            paint.textSize = 11f
            paint.isFakeBoldText = false
            paint.color = Color.parseColor("#334155")
            canvas.drawText(record.notes, leftMargin, yPos, paint)
            yPos += 30f
        }

        // Detailed Pieces Table Header
        paint.textSize = 13f
        paint.isFakeBoldText = true
        paint.color = Color.parseColor("#090D16")
        canvas.drawText("Detected Pieces & Coordinates Breakdown", leftMargin, yPos, paint)
        yPos += 20f

        // Table headers
        val col1 = leftMargin
        val col2 = leftMargin + 60f
        val col3 = leftMargin + 220f
        val col4 = leftMargin + 320f

        val tableHeaderBg = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        canvas.drawRect(leftMargin, yPos, rightMargin, yPos + 22f, tableHeaderBg)

        paint.textSize = 10f
        paint.isFakeBoldText = true
        paint.color = Color.parseColor("#475569")
        canvas.drawText("#", col1 + 8f, yPos + 15f, paint)
        canvas.drawText("Piece Label", col2 + 4f, yPos + 15f, paint)
        canvas.drawText("Confidence", col3 + 4f, yPos + 15f, paint)
        canvas.drawText("Position [X, Y]", col4 + 4f, yPos + 15f, paint)
        yPos += 26f

        // Parse items JSON
        try {
            val jsonArray = JSONArray(record.itemsJson)
            val maxRows = minOf(jsonArray.length(), 22) // Fit within A4 page height
            for (i in 0 until maxRows) {
                if (yPos > 780f) break
                val obj = jsonArray.getJSONObject(i)
                val label = obj.optString("label", "Piece")
                val conf = (obj.optDouble("confidence", 0.0) * 100).toInt()
                val left = obj.optDouble("left", 0.0).toInt()
                val top = obj.optDouble("top", 0.0).toInt()

                if (i % 2 == 1) {
                    val rowBg = Paint().apply { color = Color.parseColor("#F8FAFC"); style = Paint.Style.FILL }
                    canvas.drawRect(leftMargin, yPos - 14f, rightMargin, yPos + 4f, rowBg)
                }

                bodyPaint.isFakeBoldText = false
                canvas.drawText("${i + 1}", col1 + 8f, yPos, bodyPaint)
                canvas.drawText(label, col2 + 4f, yPos, bodyPaint)
                canvas.drawText("$conf%", col3 + 4f, yPos, bodyPaint)
                canvas.drawText("[$left, $top]", col4 + 4f, yPos, bodyPaint)

                yPos += 18f
                canvas.drawLine(leftMargin, yPos - 12f, rightMargin, yPos - 12f, linePaint)
            }
        } catch (_: Exception) {}

        // Footer
        paint.textSize = 9f
        paint.isFakeBoldText = false
        paint.color = Color.parseColor("#94A3B8")
        canvas.drawText("Generated by PieceCount AI on Android • Professional Object Counting & Inspection", leftMargin, 815f, paint)

        pdfDocument.finishPage(page)
        pdfDocument.writeTo(outputStream)
        pdfDocument.close()
    }
}
