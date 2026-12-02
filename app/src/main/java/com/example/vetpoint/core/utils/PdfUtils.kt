package com.example.vetpoint.core.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfUtils {

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        for (paragraph in clean.split("\n")) {
            val words = paragraph.split(" ")
            var current = ""
            for (word in words) {
                if (word.isEmpty()) continue
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    current = word
                }
            }
            if (current.isNotEmpty()) lines.add(current)
        }
        return lines
    }

    fun generatePrescriptionPdf(
        context: Context,
        clinicName: String,
        vetName: String,
        license: String,
        petName: String,
        species: String,
        weightKg: Double,
        diagnosis: String,
        prescription: String
    ): File? {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val tealPrimary = Color.rgb(0, 106, 96)
        val tealSoft = Color.rgb(232, 245, 243)
        val slateDark = Color.rgb(28, 35, 34)
        val slateMuted = Color.rgb(92, 108, 105)
        val borderGray = Color.rgb(214, 224, 222)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Franja superior institucional
        paint.color = tealPrimary
        canvas.drawRect(0f, 0f, 595f, 112f, paint)

        paint.color = Color.WHITE
        paint.textSize = 20f
        paint.isFakeBoldText = true
        canvas.drawText(
            clinicName.ifBlank { "CLÍNICA VETERINARIA VETPOINT" }.uppercase(Locale("es", "MX")),
            36f,
            44f,
            paint
        )

        paint.textSize = 11.5f
        paint.isFakeBoldText = false
        canvas.drawText("RECETA MÉDICA VETERINARIA · EXPEDIENTE DIGITAL", 36f, 65f, paint)

        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "MX")).format(Date())
        canvas.drawText(
            "Médico: Dr(a). ${vetName.ifBlank { "Tratante" }}  |  Céd. Prof.: ${license.ifBlank { "Verificada" }}",
            36f,
            88f,
            paint
        )
        canvas.drawText("Emisión: $dateStr", 385f, 88f, paint)

        // Tarjeta Datos del Paciente
        val patientBox = RectF(36f, 132f, 559f, 212f)
        paint.color = tealSoft
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(patientBox, 10f, 10f, paint)
        paint.color = borderGray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        canvas.drawRoundRect(patientBox, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        paint.color = tealPrimary
        paint.textSize = 12.5f
        paint.isFakeBoldText = true
        canvas.drawText("DATOS DEL PACIENTE", 52f, 154f, paint)

        paint.color = slateDark
        paint.textSize = 12f
        paint.isFakeBoldText = false
        canvas.drawText("Paciente: ${petName.ifBlank { "Mascota" }}", 52f, 178f, paint)
        canvas.drawText("Especie: ${species.ifBlank { "No especificada" }}", 240f, 178f, paint)
        canvas.drawText("Peso: ${String.format(Locale("es", "MX"), "%.2f", weightKg)} kg", 420f, 178f, paint)

        // Diagnóstico Clínico
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateDark
            textSize = 12f
        }
        val diagLines = wrapText(diagnosis, bodyPaint, 480f)
        val diagBoxHeight = (44f + (diagLines.size.coerceAtLeast(1) * 18f)).coerceAtLeast(90f)
        val diagBox = RectF(36f, 232f, 559f, 232f + diagBoxHeight)

        paint.color = Color.WHITE
        canvas.drawRoundRect(diagBox, 10f, 10f, paint)
        paint.color = borderGray
        paint.style = Paint.Style.STROKE
        canvas.drawRoundRect(diagBox, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        paint.color = tealPrimary
        paint.textSize = 12.5f
        paint.isFakeBoldText = true
        canvas.drawText("DIAGNÓSTICO Y OBSERVACIONES CLÍNICAS", 52f, 255f, paint)

        var yCursor = 278f
        if (diagLines.isEmpty()) {
            canvas.drawText("Sin diagnóstico registrado.", 52f, yCursor, bodyPaint)
        } else {
            for (line in diagLines) {
                canvas.drawText(line, 52f, yCursor, bodyPaint)
                yCursor += 18f
            }
        }

        // Indicaciones Farmacológicas
        val rxTop = diagBox.bottom + 18f
        val rxLines = wrapText(prescription, bodyPaint, 480f)
        val rxBoxHeight = (48f + (rxLines.size.coerceAtLeast(1) * 19f)).coerceAtLeast(130f)
        val rxBox = RectF(36f, rxTop, 559f, rxTop + rxBoxHeight)

        paint.color = Color.WHITE
        canvas.drawRoundRect(rxBox, 10f, 10f, paint)
        paint.color = borderGray
        paint.style = Paint.Style.STROKE
        canvas.drawRoundRect(rxBox, 10f, 10f, paint)
        paint.style = Paint.Style.FILL

        paint.color = tealPrimary
        paint.textSize = 12.5f
        paint.isFakeBoldText = true
        canvas.drawText("PRESCRIPCIÓN, DOSIS E INDICACIONES", 52f, rxTop + 23f, paint)

        yCursor = rxTop + 46f
        if (rxLines.isEmpty()) {
            canvas.drawText("Sin indicaciones registradas.", 52f, yCursor, bodyPaint)
        } else {
            for (line in rxLines) {
                canvas.drawText(line, 52f, yCursor, bodyPaint)
                yCursor += 19f
            }
        }

        // Pie de página y firma
        paint.color = slateMuted
        paint.strokeWidth = 1.2f
        canvas.drawLine(185f, 745f, 410f, 745f, paint)

        paint.color = slateDark
        paint.textSize = 11.5f
        paint.isFakeBoldText = true
        canvas.drawText("Dr(a). ${vetName.ifBlank { "Médico Veterinario" }}", 215f, 763f, paint)

        paint.color = slateMuted
        paint.textSize = 10.5f
        paint.isFakeBoldText = false
        canvas.drawText("Firma y Cédula Profesional · Emitido por VetPoint", 185f, 780f, paint)

        pdfDocument.finishPage(page)

        val file = File(context.cacheDir, "Receta_${petName.ifBlank { "Paciente" }}_${System.currentTimeMillis()}.pdf")
        return try {
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
            file
        } catch (_: Exception) {
            pdfDocument.close()
            null
        }
    }

    fun generatePaymentReceiptPdf(
        context: Context,
        folio: String,
        clinicName: String,
        clientName: String,
        petName: String,
        serviceName: String,
        amount: Double,
        paymentMethod: String,
        paymentStatus: String,
        appointmentDate: String,
        timeSlot: String
    ): File? {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val tealPrimary = Color.rgb(0, 106, 96)
        val tealSoft = Color.rgb(232, 245, 243)
        val slateDark = Color.rgb(28, 35, 34)
        val slateMuted = Color.rgb(88, 102, 99)
        val borderGray = Color.rgb(210, 222, 220)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val formattedAmount = "$${String.format(Locale("es", "MX"), "%.2f", amount)} MXN"
        val emitDate = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "MX")).format(Date())

        // Encabezado superior legible
        paint.color = tealPrimary
        canvas.drawRect(0f, 0f, 595f, 114f, paint)

        paint.color = Color.WHITE
        paint.textSize = 21f
        paint.isFakeBoldText = true
        canvas.drawText("VETPOINT · COMPROBANTE DE PAGO", 36f, 44f, paint)

        paint.textSize = 12.5f
        paint.isFakeBoldText = false
        canvas.drawText("Folio: $folio", 36f, 72f, paint)
        canvas.drawText("Expedición: $emitDate", 36f, 95f, paint)

        // Bloque de reservación
        val infoBox = RectF(36f, 134f, 559f, 272f)
        paint.color = Color.WHITE
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(infoBox, 12f, 12f, paint)
        paint.color = borderGray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        canvas.drawRoundRect(infoBox, 12f, 12f, paint)
        paint.style = Paint.Style.FILL

        paint.color = tealPrimary
        paint.textSize = 13.5f
        paint.isFakeBoldText = true
        canvas.drawText("DETALLE DE LA CITA Y PACIENTE", 52f, 160f, paint)

        paint.color = slateDark
        paint.textSize = 13f
        paint.isFakeBoldText = false
        canvas.drawText("Clínica: ${clinicName.ifBlank { "Clínica Veterinaria" }}", 52f, 186f, paint)
        canvas.drawText("Tutor: ${clientName.ifBlank { "Cliente" }}", 52f, 210f, paint)
        canvas.drawText("Paciente: ${petName.ifBlank { "Mascota" }}", 52f, 234f, paint)
        canvas.drawText("Fecha y hora: $appointmentDate · $timeSlot hrs", 52f, 258f, paint)

        // Bloque de cobro y total destacado
        val payBox = RectF(36f, 290f, 559f, 474f)
        paint.color = tealSoft
        canvas.drawRoundRect(payBox, 12f, 12f, paint)
        paint.color = borderGray
        paint.style = Paint.Style.STROKE
        canvas.drawRoundRect(payBox, 12f, 12f, paint)
        paint.style = Paint.Style.FILL

        paint.color = tealPrimary
        paint.textSize = 13.5f
        paint.isFakeBoldText = true
        canvas.drawText("RESUMEN DEL PAGO", 52f, 316f, paint)

        paint.color = slateDark
        paint.textSize = 13f
        paint.isFakeBoldText = false
        val serviceLines = wrapText("Servicio: $serviceName", paint, 455f)
        var currentY = 342f
        for (line in serviceLines) {
            canvas.drawText(line, 52f, currentY, paint)
            currentY += 18f
        }

        val totalY = (currentY + 12f).coerceAtLeast(372f)
        paint.color = tealPrimary
        paint.textSize = 16.5f
        paint.isFakeBoldText = true
        canvas.drawText("TOTAL PAGADO: $formattedAmount", 52f, totalY, paint)

        paint.color = slateDark
        paint.textSize = 13f
        paint.isFakeBoldText = false
        canvas.drawText("Método de pago: $paymentMethod", 52f, totalY + 28f, paint)
        canvas.drawText("Estatus: $paymentStatus", 52f, totalY + 50f, paint)

        // QR centrado con etiqueta legible
        val qrSize = 184
        val qrLeft = (595f - qrSize) / 2f
        val qrTop = 496f
        val qrBitmap = QrUtils.generateQrBitmap("VETPOINT-TICKET|$folio|$clinicName|$amount", 400)
        if (qrBitmap != null) {
            val scaledQr = Bitmap.createScaledBitmap(qrBitmap, qrSize, qrSize, true)
            canvas.drawBitmap(scaledQr, qrLeft, qrTop, null)

            val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slateMuted
                textSize = 12f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "Presenta o escanea este código QR en recepción",
                297.5f,
                qrTop + qrSize + 24f,
                centerPaint
            )
            centerPaint.textSize = 11f
            canvas.drawText(
                "Folio de validación: $folio · VetPoint",
                297.5f,
                qrTop + qrSize + 44f,
                centerPaint
            )
        }

        pdfDocument.finishPage(page)

        val file = File(context.cacheDir, "Ticket_${folio}_${System.currentTimeMillis()}.pdf")
        return try {
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
            file
        } catch (_: Exception) {
            pdfDocument.close()
            null
        }
    }
}