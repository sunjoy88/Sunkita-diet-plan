package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.ClinicalEngine
import com.example.data.model.DietPlanEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.roundToInt

object ClinicalPdfExporter {

    fun generatePlanPdf(
        context: Context,
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = ClinicalEngine.safePdfFileSlug(plan.patientName, plan.opdId, plan.id)
        val safeVer = plan.versionTag.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val file = File(dir, "Sunkita_${safeId}_${safeVer}.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181C14")
            textSize = 18f
            isFakeBoldText = true
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181C14")
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4E5647")
            textSize = 11f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E4D8")
            strokeWidth = 1f
        }

        // Header Bar with official Sunkita logo
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EEF3E2") }
        canvas.drawRoundRect(RectF(36f, 28f, 559f, 82f), 10f, 10f, headerBgPaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E4D8")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(RectF(36f, 28f, 559f, 82f), 10f, 10f, borderPaint)
        val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.sunkita_logo)
        if (logoBitmap != null) {
            val targetH = 32f
            val targetW = targetH * (logoBitmap.width.toFloat() / logoBitmap.height.toFloat())
            val logoRect = RectF(52f, 39f, 52f + targetW, 39f + targetH)
            canvas.drawBitmap(logoBitmap, null, logoRect, null)
            logoBitmap.recycle()
        } else {
            canvas.drawText("Sunkita", 52f, 60f, inkPaint)
        }
        val rightMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4E5647")
            textSize = 10f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Clinical Diet Plan · ${plan.versionTag}", 543f, 52f, rightMetaPaint)
        canvas.drawText("Offline-First · ${plan.equation}", 543f, 67f, rightMetaPaint)
        var y = 112f

        // Patient Summary
        canvas.drawText(ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId), 40f, y, inkPaint)
        y += 18f
        val bmi = ClinicalEngine.computeAsianIndianBmi(plan.heightCm, plan.weightKg)
        canvas.drawText(
            "Age: ${plan.age} yr · ${plan.sex} · ${plan.activityLevel} · Height: ${plan.heightCm.roundToInt()} cm · Weight: ${plan.weightKg.roundToInt()} kg · BMI: ${bmi.value} (${bmi.category})",
            40f, y, bodyPaint,
        )
        y += 16f
        canvas.drawText("Conditions: ${plan.conditionsCsv.replace(",", ", ")}", 40f, y, bodyPaint)
        y += 16f
        canvas.drawLine(40f, y, 555f, y, dividerPaint)
        y += 22f

        // Macro Totals
        val totals = ClinicalEngine.sumMeals(meals)
        canvas.drawText("Daily Nutrient Summary", 40f, y, titlePaint)
        y += 18f
        canvas.drawText(
            "Energy: ${totals.kcal.roundToInt()} / ${plan.targetKcal} kcal   |   Carbs: ${totals.carbsG.roundToInt()}/${plan.targetCarbsG} g   |   Protein: ${totals.proteinG.roundToInt()}/${plan.targetProteinG} g   |   Fat: ${totals.fatG.roundToInt()}/${plan.targetFatG} g   |   Fibre: ${totals.fibreG.roundToInt()}/${plan.targetFibreG} g",
            40f, y, bodyPaint,
        )
        y += 16f
        canvas.drawText(
            "Sodium: ${totals.sodiumMg.roundToInt()} / ${plan.sodiumLimitMg} mg   |   Potassium: ${totals.potassiumMg.roundToInt()} / ${plan.potassiumLimitMg} mg",
            40f, y, bodyPaint,
        )
        y += 20f
        canvas.drawLine(40f, y, 555f, y, dividerPaint)
        y += 22f

        // Optional Lab Values (Respects privacy toggle!)
        if (!plan.hideLabsOnPdf && labs.isNotEmpty()) {
            canvas.drawText("Lab Parameters (Clinician Copy)", 40f, y, titlePaint)
            y += 16f
            labs.forEach { lab ->
                canvas.drawText("• ${lab.name}: ${lab.value} ${lab.unit} (${lab.flag} · Ref ${lab.refRange})", 48f, y, bodyPaint)
                y += 15f
            }
            y += 8f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)
            y += 22f
        } else {
            canvas.drawText("Privacy Note: Lab values hidden from patient-facing PDF.", 40f, y, bodyPaint)
            y += 22f
        }

        // Meal Schedule with pagination support
        canvas.drawText("Daily Meal Schedule", 40f, y, titlePaint)
        y += 18f
        var activePage = page
        var activeCanvas = canvas
        var pageNum = 1

        val grouped = meals.groupBy { it.slotName }
        for ((slot, slotItems) in grouped) {
            if (y > 750f) {
                drawFooter(activeCanvas, dividerPaint, bodyPaint, plan.passwordProtectPdf, pageNum)
                pdf.finishPage(activePage)
                pageNum += 1
                activePage = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                activeCanvas = activePage.canvas
                y = 48f
            }
            val slotKcal = slotItems.sumOf { it.kcal }.roundToInt()
            activeCanvas.drawText("$slot · $slotKcal kcal", 40f, y, titlePaint)
            y += 15f
            for (item in slotItems) {
                if (y > 768f) {
                    drawFooter(activeCanvas, dividerPaint, bodyPaint, plan.passwordProtectPdf, pageNum)
                    pdf.finishPage(activePage)
                    pageNum += 1
                    activePage = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                    activeCanvas = activePage.canvas
                    y = 48f
                }
                activeCanvas.drawText(
                    "• ${item.foodName} [${item.state}] — ${item.grams.roundToInt()} g (${item.measureLabel}) · ${item.kcal.roundToInt()} kcal",
                    50f, y, bodyPaint,
                )
                y += 14f
            }
            y += 10f
        }

        drawFooter(activeCanvas, dividerPaint, bodyPaint, plan.passwordProtectPdf, pageNum)
        pdf.finishPage(activePage)
        FileOutputStream(file).use { out -> pdf.writeTo(out) }
        pdf.close()
        file
    }

    private fun drawFooter(
        canvas: Canvas,
        dividerPaint: Paint,
        bodyPaint: Paint,
        passwordProtectPdf: Boolean,
        pageNumber: Int,
    ) {
        canvas.drawLine(40f, 795f, 555f, 795f, dividerPaint)
        canvas.drawText(
            "Generated offline by Sunkita v2.4 · IFCT 2017 & Anuvaad INDB · ${if (passwordProtectPdf) "PIN Protection Requested" else "Patient-Ready Copy"} · Page $pageNumber",
            40f, 814f, bodyPaint,
        )
    }

    fun sharePdfFile(context: Context, file: File, patientName: String, opdId: String): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            val subjectName = if (opdId.isNotBlank()) "$patientName (${opdId.trim()})" else patientName.ifBlank { "Untitled Draft" }
            putExtra(Intent.EXTRA_SUBJECT, "Sunkita Diet Plan — $subjectName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Clinical Diet Plan PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun exportAndSharePlan(
        context: Context,
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
    ): Result<File> = generatePlanPdf(context, plan, meals, labs).onSuccess { file ->
        sharePdfFile(context, file, plan.patientName, plan.opdId)
    }

    fun printPdfFile(context: Context, file: File, jobName: String): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Android Print Service unavailable on this device.")
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?,
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Unable to open print destination.")
                    return
                }
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            while (input.read(buffer).also { bytesRead = it } > 0) {
                                if (cancellationSignal?.isCanceled == true) {
                                    callback?.onWriteCancelled()
                                    return
                                }
                                output.write(buffer, 0, bytesRead)
                            }
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message ?: "Print failed")
                }
            }
        }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        printManager.print(jobName, adapter, attributes)
        Unit
    }
}
