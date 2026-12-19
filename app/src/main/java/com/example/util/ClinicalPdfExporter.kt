package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.ClinicalEngine
import com.example.data.model.DietPlanEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object ClinicalPdfExporter {
    fun exportAndSharePlan(
        context: Context,
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = plan.opdId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Sunkita_${safeId}_${plan.versionTag}.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val primaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5D7227") }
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

        var y = 48f
        // Header Bar
        canvas.drawRect(36f, 28f, 559f, 76f, primaryPaint)
        val whiteText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            isFakeBoldText = true
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EEF3E2")
            textSize = 10f
        }
        canvas.drawText("Sunkita Clinical Diet Plan", 52f, 52f, whiteText)
        canvas.drawText("Offline-First · ${plan.equation} · ${plan.versionTag}", 52f, 67f, whiteSub)
        y = 104f

        // Patient Summary
        canvas.drawText("${plan.patientName} · ${plan.opdId}", 40f, y, inkPaint)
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

        // Meal Schedule
        canvas.drawText("Daily Meal Schedule", 40f, y, titlePaint)
        y += 18f
        val grouped = meals.groupBy { it.slotName }
        for ((slot, slotItems) in grouped) {
            if (y > 760f) break
            val slotKcal = slotItems.sumOf { it.kcal }.roundToInt()
            canvas.drawText("$slot · $slotKcal kcal", 40f, y, titlePaint)
            y += 15f
            for (item in slotItems) {
                if (y > 775f) break
                canvas.drawText(
                    "• ${item.foodName} [${item.state}] — ${item.grams.roundToInt()} g (${item.measureLabel}) · ${item.kcal.roundToInt()} kcal",
                    50f, y, bodyPaint,
                )
                y += 14f
            }
            y += 10f
        }

        // Footer
        canvas.drawLine(40f, 795f, 555f, 795f, dividerPaint)
        canvas.drawText(
            "Generated offline by Sunkita v2.4 · IFCT 2017 & Anuvaad INDB · ${if (plan.passwordProtectPdf) "PIN Protection Requested" else "Patient-Ready Copy"}",
            40f, 814f, bodyPaint,
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { out -> pdf.writeTo(out) }
        pdf.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Sunkita Diet Plan — ${plan.patientName} (${plan.opdId})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Clinical Diet Plan PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        file
    }
}
