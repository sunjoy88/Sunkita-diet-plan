package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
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
import com.example.data.ClinicalSettings
import com.example.data.MeasurementSystem
import com.example.data.NutrientTotals
import com.example.data.model.DietPlanEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ClinicalPdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_L = 36f
    private const val MARGIN_R = 559f
    private const val CONTENT_W = MARGIN_R - MARGIN_L

    // Sunkita olive-sage clinical PDF palette
    private val COL_INK = Color.parseColor("#181C14")
    private val COL_MUTED = Color.parseColor("#4E5647")
    private val COL_BORDER = Color.parseColor("#DCE2D2")
    private val COL_SURFACE = Color.parseColor("#F4F7EE")
    private val COL_CARBS = Color.parseColor("#546E2A")      // Olive sage primary
    private val COL_PROTEIN = Color.parseColor("#2B7A78")    // Deep teal accent
    private val COL_FAT = Color.parseColor("#C77B2E")        // Warm amber
    private val COL_FIBRE = Color.parseColor("#7D8A70")      // Muted sage
    private val COL_SAFE = Color.parseColor("#2E7D32")
    private val COL_ALERT = Color.parseColor("#B3261E")
    private val COL_TRACK = Color.parseColor("#E6EBE0")

    private val DEFAULT_SLOT_ORDER = listOf("Early", "Breakfast", "Lunch", "Evening", "Dinner")

    fun generatePlanPdf(
        context: Context,
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
        measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
        settings: ClinicalSettings = ClinicalSettings(),
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = ClinicalEngine.safePdfFileSlug(plan.patientName, plan.opdId, plan.id)
        val safeVer = plan.versionTag.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val file = File(dir, "Sunkita_${safeId}_${safeVer}.pdf")

        val maxMealDay = meals.maxOfOrNull { it.dayNumber.coerceAtLeast(1) } ?: 1
        val totalDays = maxOf(plan.totalDays, maxMealDay).coerceIn(1, 7)

        val pdf = PdfDocument()
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_INK
            textSize = 17f
            isFakeBoldText = true
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_INK
            textSize = 12.5f
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_MUTED
            textSize = 10f
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_MUTED
            textSize = 8.8f
        }
        val boldSmallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_INK
            textSize = 9.5f
            isFakeBoldText = true
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BORDER
            strokeWidth = 1f
        }

        // === PAGE 1: EXECUTIVE SUMMARY PAGE ===
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas

        var y = drawHeader(
            context = context,
            canvas = canvas,
            rightTop = "Clinical Diet Plan · ${plan.versionTag}" + if (totalDays > 1) " · $totalDays Days" else "",
            rightBottom = "Offline-First · ${plan.equation}",
            inkPaint = inkPaint,
            bodyPaint = bodyPaint,
        )

        // Patient Summary Block
        canvas.drawText(ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId), MARGIN_L + 4f, y, inkPaint)
        y += 16f
        val bmi = ClinicalEngine.computeAsianIndianBmi(plan.heightCm, plan.weightKg)
        val heightLabel = ClinicalEngine.formatHeight(plan.heightCm, measurementSystem)
        val weightLabel = ClinicalEngine.formatWeight(plan.weightKg, measurementSystem)
        val demoLine = buildList {
            if (plan.age > 0) add("Age: ${plan.age} yr")
            add(plan.sex)
            add(plan.activityLevel)
            add("Ht: $heightLabel")
            add("Wt: $weightLabel")
            if (bmi.value > 0.0) add("BMI: ${bmi.value} (${bmi.category})")
        }.joinToString(" · ")
        canvas.drawText(demoLine, MARGIN_L + 4f, y, bodyPaint)
        y += 14f
        val condLine = plan.conditionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").ifBlank { "General Wellness" }
        canvas.drawText("Conditions: $condLine", MARGIN_L + 4f, y, bodyPaint)
        y += 14f
        canvas.drawLine(MARGIN_L, y, MARGIN_R, y, dividerPaint)
        y += 16f

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_SURFACE }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        if (plan.showMacrosOnPdf) {
            // Macro Donut + Energy Split Card (Average Daily when multi-day)
            val summaryTotals = ClinicalEngine.averageDailyTotals(meals, totalDays)
            val summaryTitle = if (totalDays > 1) "Daily Average Macro Breakdown ($totalDays-Day Plan)" else "Daily Macro Breakdown"
            canvas.drawText(summaryTitle, MARGIN_L + 4f, y, titlePaint)
            y += 10f

            val cardTop = y
            val cardBottom = y + 132f
            canvas.drawRoundRect(RectF(MARGIN_L, cardTop, MARGIN_R, cardBottom), 10f, 10f, cardBg)
            canvas.drawRoundRect(RectF(MARGIN_L, cardTop, MARGIN_R, cardBottom), 10f, 10f, cardStroke)

            drawMacroDonut(
                canvas = canvas,
                cx = MARGIN_L + 68f,
                cy = cardTop + 66f,
                radius = 44f,
                strokeW = 13f,
                totals = summaryTotals,
            )

            val legendX = MARGIN_L + 138f
            val legendRight = MARGIN_R - 16f
            val energyHeadline = if (plan.targetKcal > 0) {
                "Energy: ${summaryTotals.kcal.roundToInt()} / ${plan.targetKcal} kcal/day"
            } else {
                "Energy: ${summaryTotals.kcal.roundToInt()} kcal/day"
            }
            canvas.drawText(energyHeadline, legendX, cardTop + 26f, boldSmallPaint)

            // Horizontal Energy Split Bar
            drawEnergySplitBar(canvas, legendX, cardTop + 36f, legendRight - legendX, 12f, summaryTotals)

            // Legend Rows
            val rowY0 = cardTop + 66f
            drawLegendItem(canvas, legendX, rowY0, COL_CARBS, "Carbohydrates", "${summaryTotals.carbsG.roundToInt()} / ${plan.targetCarbsG} g", "${summaryTotals.carbsPct}%")
            drawLegendItem(canvas, legendX + 185f, rowY0, COL_PROTEIN, "Protein", "${summaryTotals.proteinG.roundToInt()} / ${plan.targetProteinG} g", "${summaryTotals.proteinPct}%")
            drawLegendItem(canvas, legendX, rowY0 + 22f, COL_FAT, "Fat", "${summaryTotals.fatG.roundToInt()} / ${plan.targetFatG} g", "${summaryTotals.fatPct}%")
            drawLegendItem(canvas, legendX + 185f, rowY0 + 22f, COL_FIBRE, "Dietary Fibre", "${summaryTotals.fibreG.roundToInt()} / ${plan.targetFibreG} g", "")

            // Electrolyte Mini Meters inside summary card
            drawMeterBar(
                canvas = canvas,
                x = legendX,
                y = rowY0 + 42f,
                w = 172f,
                label = "Na+ ${summaryTotals.sodiumMg.roundToInt()}/${plan.sodiumLimitMg} mg",
                fraction = if (plan.sodiumLimitMg > 0) (summaryTotals.sodiumMg / plan.sodiumLimitMg).toFloat() else 0f,
            )
            drawMeterBar(
                canvas = canvas,
                x = legendX + 185f,
                y = rowY0 + 42f,
                w = 172f,
                label = "K+ ${summaryTotals.potassiumMg.roundToInt()}/${plan.potassiumLimitMg} mg",
                fraction = if (plan.potassiumLimitMg > 0) (summaryTotals.potassiumMg / plan.potassiumLimitMg).toFloat() else 0f,
            )

            y = cardBottom + 18f

            // Multi-day Energy Comparison Bar Chart (when totalDays > 1)
            if (totalDays > 1) {
                canvas.drawText("Day-by-Day Energy Comparison (kcal)", MARGIN_L + 4f, y, titlePaint)
                y += 10f
                val chartTop = y
                val chartBottom = y + 108f
                canvas.drawRoundRect(RectF(MARGIN_L, chartTop, MARGIN_R, chartBottom), 10f, 10f, cardBg)
                canvas.drawRoundRect(RectF(MARGIN_L, chartTop, MARGIN_R, chartBottom), 10f, 10f, cardStroke)
                drawMultiDayBarChart(
                    canvas = canvas,
                    left = MARGIN_L + 18f,
                    top = chartTop + 16f,
                    right = MARGIN_R - 18f,
                    bottom = chartBottom - 22f,
                    totalDays = totalDays,
                    meals = meals,
                    targetKcal = plan.targetKcal,
                    smallPaint = smallPaint,
                )
                y = chartBottom + 18f
            }
        } else {
            // Patient-friendly Plan Overview (macros intentionally hidden)
            val oTop = y
            val oBottom = y + 54f
            canvas.drawRoundRect(RectF(MARGIN_L, oTop, MARGIN_R, oBottom), 10f, 10f, cardBg)
            canvas.drawRoundRect(RectF(MARGIN_L, oTop, MARGIN_R, oBottom), 10f, 10f, cardStroke)
            val durationLabel = if (totalDays > 1) "$totalDays-Day Personalized Meal Schedule" else "1-Day Personalized Meal Schedule"
            canvas.drawText(durationLabel, MARGIN_L + 14f, oTop + 22f, titlePaint)
            canvas.drawText("Follow portion measures and meal timings listed on the following pages.", MARGIN_L + 14f, oTop + 40f, bodyPaint)
            y = oBottom + 18f
        }

        // Oil, Water & Nutritionist Advice Card
        val hasGuidance = plan.recommendedOil.isNotBlank() ||
            plan.recommendedWater.isNotBlank() ||
            plan.nutritionistAdvice.isNotBlank()
        if (hasGuidance) {
            canvas.drawText("Clinical Guidance & Lifestyle Notes", MARGIN_L + 4f, y, titlePaint)
            y += 10f
            val wrappedAdvice = if (plan.nutritionistAdvice.isNotBlank()) {
                wrapText(plan.nutritionistAdvice, bodyPaint, CONTENT_W - 28f)
            } else emptyList()
            val intakeLines = if (plan.recommendedOil.isNotBlank() || plan.recommendedWater.isNotBlank()) 1 else 0
            val boxH = 24f + intakeLines * 18f + wrappedAdvice.size * 13f + if (wrappedAdvice.isNotEmpty()) 12f else 0f
            canvas.drawRoundRect(RectF(MARGIN_L, y, MARGIN_R, y + boxH), 10f, 10f, cardBg)
            canvas.drawRoundRect(RectF(MARGIN_L, y, MARGIN_R, y + boxH), 10f, 10f, cardStroke)
            var gy = y + 18f
            if (plan.recommendedOil.isNotBlank() || plan.recommendedWater.isNotBlank()) {
                val intakeLine = buildList {
                    if (plan.recommendedOil.isNotBlank()) add("Cooking Oil: ${plan.recommendedOil.trim()}")
                    if (plan.recommendedWater.isNotBlank()) add("Water Intake: ${plan.recommendedWater.trim()}")
                }.joinToString("    |    ")
                canvas.drawText(intakeLine, MARGIN_L + 14f, gy, boldSmallPaint)
                gy += 18f
            }
            if (wrappedAdvice.isNotEmpty()) {
                canvas.drawText("Nutritionist Comments:", MARGIN_L + 14f, gy, smallPaint)
                gy += 13f
                wrappedAdvice.forEach { line ->
                    canvas.drawText(line, MARGIN_L + 14f, gy, bodyPaint)
                    gy += 13f
                }
            }
            y += boxH + 18f
        }

        // Optional Labs Block
        if (!plan.hideLabsOnPdf && labs.isNotEmpty()) {
            if (y > 670f) {
                drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                y = 48f
            }
            canvas.drawText("Lab Parameters (Clinician Copy)", MARGIN_L + 4f, y, titlePaint)
            y += 15f
            labs.forEach { lab ->
                if (y > 748f) {
                    drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
                    pdf.finishPage(page)
                    pageNum += 1
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                }
                val labColor = when (lab.flag) {
                    "High" -> COL_ALERT
                    "Low" -> COL_FAT
                    else -> COL_SAFE
                }
                val flagPaint = Paint(bodyPaint).apply { color = labColor; isFakeBoldText = true }
                canvas.drawText("• ${lab.name}: ${lab.value} ${lab.unit} (Ref ${lab.refRange})", MARGIN_L + 8f, y, bodyPaint)
                canvas.drawText(lab.flag, MARGIN_R - 46f, y, flagPaint)
                y += 14f
            }
        } else {
            canvas.drawText("Privacy Note: Lab values hidden from patient-facing PDF.", MARGIN_L + 4f, y, smallPaint)
        }

        drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
        pdf.finishPage(page)

        // === DEDICATED PAGE PER DAY (Day 1 ... Day N) ===
        for (day in 1..totalDays) {
            pageNum += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            canvas = page.canvas

            val dayMeals = ClinicalEngine.mealsForDay(meals, day)
            val dayTotals = ClinicalEngine.sumMeals(dayMeals)

            y = drawHeader(
                context = context,
                canvas = canvas,
                rightTop = "Day $day of $totalDays",
                rightBottom = ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId),
                inkPaint = inkPaint,
                bodyPaint = bodyPaint,
            )

            if (plan.showMacrosOnPdf) {
                // Mini Macro Donut + Day Totals Card
                val dCardTop = y - 6f
                val dCardBottom = dCardTop + 92f
                canvas.drawRoundRect(RectF(MARGIN_L, dCardTop, MARGIN_R, dCardBottom), 10f, 10f, cardBg)
                canvas.drawRoundRect(RectF(MARGIN_L, dCardTop, MARGIN_R, dCardBottom), 10f, 10f, cardStroke)

                drawMacroDonut(
                    canvas = canvas,
                    cx = MARGIN_L + 50f,
                    cy = dCardTop + 46f,
                    radius = 30f,
                    strokeW = 9.5f,
                    totals = dayTotals,
                )

                val dx = MARGIN_L + 100f
                canvas.drawText("Day $day Nutrient Summary · ${dayTotals.kcal.roundToInt()} kcal", dx, dCardTop + 22f, titlePaint)
                drawEnergySplitBar(canvas, dx, dCardTop + 31f, (MARGIN_R - 16f) - dx, 9f, dayTotals)
                canvas.drawText(
                    "C: ${dayTotals.carbsG.roundToInt()} g (${dayTotals.carbsPct}%)   ·   P: ${dayTotals.proteinG.roundToInt()} g (${dayTotals.proteinPct}%)   ·   F: ${dayTotals.fatG.roundToInt()} g (${dayTotals.fatPct}%)   ·   Fibre: ${dayTotals.fibreG.roundToInt()} g",
                    dx, dCardTop + 57f, bodyPaint,
                )
                canvas.drawText(
                    "Sodium: ${dayTotals.sodiumMg.roundToInt()} / ${plan.sodiumLimitMg} mg   ·   Potassium: ${dayTotals.potassiumMg.roundToInt()} / ${plan.potassiumLimitMg} mg",
                    dx, dCardTop + 74f, smallPaint,
                )

                y = dCardBottom + 20f
            } else {
                canvas.drawText("Day $day Meal Schedule", MARGIN_L + 4f, y, titlePaint)
                y += 18f
            }

            // Meal Schedule ordered starting with Early
            val orderedSlots = (DEFAULT_SLOT_ORDER + dayMeals.map { it.slotName }).distinct()
            val grouped = dayMeals.groupBy { it.slotName }
            val nonEmptySlots = orderedSlots.filter { !grouped[it].isNullOrEmpty() }

            if (nonEmptySlots.isEmpty()) {
                canvas.drawText("No meal items recorded for Day $day.", MARGIN_L + 6f, y, bodyPaint)
            } else {
                for (slot in nonEmptySlots) {
                    val slotItems = grouped[slot].orEmpty()
                    if (y > 720f) {
                        drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
                        pdf.finishPage(page)
                        pageNum += 1
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                        canvas = page.canvas
                        y = 48f
                    }
                    val slotKcal = slotItems.sumOf { it.kcal }.roundToInt()
                    val slotPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_SURFACE }
                    canvas.drawRoundRect(RectF(MARGIN_L, y - 12f, MARGIN_R, y + 8f), 6f, 6f, slotPillBg)
                    canvas.drawText(slot, MARGIN_L + 8f, y + 1f, titlePaint)
                    if (plan.showMacrosOnPdf) {
                        val rightPaint = Paint(boldSmallPaint).apply { textAlign = Paint.Align.RIGHT }
                        canvas.drawText("$slotKcal kcal", MARGIN_R - 8f, y + 1f, rightPaint)
                    }
                    y += 22f

                    for (item in slotItems) {
                        if (y > 748f) {
                            drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
                            pdf.finishPage(page)
                            pageNum += 1
                            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                            canvas = page.canvas
                            y = 48f
                        }
                        if (plan.showMacrosOnPdf) {
                            canvas.drawText(
                                "• ${item.foodName} [${item.state}] — ${item.grams.roundToInt()} g (${item.measureLabel})",
                                MARGIN_L + 12f, y, bodyPaint,
                            )
                            val macroText = "${item.kcal.roundToInt()} kcal · C ${"%.0f".format(item.carbsG)} P ${"%.0f".format(item.proteinG)} F ${"%.0f".format(item.fatG)}"
                            val mr = Paint(smallPaint).apply { textAlign = Paint.Align.RIGHT }
                            canvas.drawText(macroText, MARGIN_R - 6f, y, mr)
                        } else {
                            canvas.drawText(
                                "• ${item.foodName} [${item.state}]",
                                MARGIN_L + 12f, y, bodyPaint,
                            )
                            val portionText = "${item.grams.roundToInt()} g (${item.measureLabel})"
                            val mr = Paint(smallPaint).apply { textAlign = Paint.Align.RIGHT }
                            canvas.drawText(portionText, MARGIN_R - 6f, y, mr)
                        }
                        y += 15f
                    }
                    y += 8f
                }
            }

            drawFooter(canvas, dividerPaint, smallPaint, plan.passwordProtectPdf, pageNum, settings)
            pdf.finishPage(page)
        }

        FileOutputStream(file).use { out -> pdf.writeTo(out) }
        pdf.close()
        file
    }

    private fun drawHeader(
        context: Context,
        canvas: Canvas,
        rightTop: String,
        rightBottom: String,
        inkPaint: Paint,
        bodyPaint: Paint,
    ): Float {
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_SURFACE }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(RectF(MARGIN_L, 26f, MARGIN_R, 76f), 10f, 10f, headerBg)
        canvas.drawRoundRect(RectF(MARGIN_L, 26f, MARGIN_R, 76f), 10f, 10f, border)
        val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.sunkita_logo)
        if (logoBitmap != null) {
            val targetH = 28f
            val targetW = targetH * (logoBitmap.width.toFloat() / logoBitmap.height.toFloat())
            val logoRect = RectF(50f, 37f, 50f + targetW, 37f + targetH)
            canvas.drawBitmap(logoBitmap, null, logoRect, null)
            logoBitmap.recycle()
        } else {
            canvas.drawText("Sunkita", 50f, 57f, inkPaint)
        }
        val rightMeta = Paint(bodyPaint).apply {
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(rightTop, MARGIN_R - 14f, 47f, rightMeta)
        canvas.drawText(rightBottom, MARGIN_R - 14f, 62f, rightMeta)
        return 102f
    }

    private fun drawMacroDonut(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        strokeW: Float,
        totals: NutrientTotals,
    ) {
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_TRACK
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawOval(rect, trackPaint)

        val cK = (totals.carbsG * 4.0).toFloat()
        val pK = (totals.proteinG * 4.0).toFloat()
        val fK = (totals.fatG * 9.0).toFloat()
        val fibK = (totals.fibreG * 2.0).toFloat()
        val sum = cK + pK + fK + fibK
        if (sum > 0f) {
            val slices = listOf(
                cK / sum to COL_CARBS,
                pK / sum to COL_PROTEIN,
                fK / sum to COL_FAT,
                fibK / sum to COL_FIBRE,
            )
            var startAngle = -90f
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.BUTT
            }
            for ((frac, color) in slices) {
                if (frac <= 0.005f) continue
                arcPaint.color = color
                canvas.drawArc(rect, startAngle, frac * 360f, false, arcPaint)
                startAngle += frac * 360f
            }
        }
        val kcalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_INK
            textSize = if (radius > 36f) 14f else 11f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_MUTED
            textSize = if (radius > 36f) 8.5f else 7.2f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(totals.kcal.roundToInt().toString(), cx, cy + 2f, kcalPaint)
        canvas.drawText("kcal", cx, cy + (if (radius > 36f) 13f else 10f), unitPaint)
    }

    private fun drawEnergySplitBar(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        totals: NutrientTotals,
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_TRACK }
        val r = height / 2f
        canvas.drawRoundRect(RectF(x, y, x + width, y + height), r, r, bg)
        val cK = (totals.carbsG * 4.0).toFloat()
        val pK = (totals.proteinG * 4.0).toFloat()
        val fK = (totals.fatG * 9.0).toFloat()
        val sum = cK + pK + fK
        if (sum <= 0f) return
        val segments = listOf(cK / sum to COL_CARBS, pK / sum to COL_PROTEIN, fK / sum to COL_FAT)
        var cx = x
        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((frac, col) in segments) {
            val w = (width * frac).coerceAtLeast(0f)
            if (w <= 0.5f) continue
            segPaint.color = col
            canvas.drawRect(cx, y, cx + w, y + height, segPaint)
            cx += w
        }
    }

    private fun drawLegendItem(
        canvas: Canvas,
        x: Float,
        y: Float,
        dotColor: Int,
        label: String,
        gramsLabel: String,
        pctLabel: String,
    ) {
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor }
        canvas.drawCircle(x + 4f, y - 3f, 4f, dotPaint)
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_MUTED; textSize = 9f }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 9.2f; isFakeBoldText = true }
        canvas.drawText(label, x + 12f, y, lblPaint)
        val suffix = if (pctLabel.isNotEmpty()) "$gramsLabel ($pctLabel)" else gramsLabel
        canvas.drawText(suffix, x + 82f, y, valPaint)
    }

    private fun drawMeterBar(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        label: String,
        fraction: Float,
    ) {
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (fraction > 1f) COL_ALERT else COL_MUTED
            textSize = 8.4f
        }
        canvas.drawText(label, x, y, lblPaint)
        val barTop = y + 4f
        val barH = 5f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_TRACK }
        val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (fraction > 1f) COL_ALERT else COL_SAFE }
        canvas.drawRoundRect(RectF(x, barTop, x + w, barTop + barH), 2.5f, 2.5f, bg)
        val fillW = (w * fraction.coerceIn(0f, 1f))
        if (fillW > 0.5f) {
            canvas.drawRoundRect(RectF(x, barTop, x + fillW, barTop + barH), 2.5f, 2.5f, fg)
        }
    }

    private fun drawMultiDayBarChart(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        totalDays: Int,
        meals: List<MealItemEntity>,
        targetKcal: Int,
        smallPaint: Paint,
    ) {
        val dayKcals = (1..totalDays).map { d -> ClinicalEngine.sumMealsForDay(meals, d).kcal }
        val maxVal = max(
            max(dayKcals.maxOrNull() ?: 0.0, targetKcal.toDouble()),
            100.0,
        ) * 1.15
        val chartH = bottom - top
        val chartW = right - left

        // Target dashed line
        if (targetKcal > 0) {
            val targetY = bottom - ((targetKcal / maxVal) * chartH).toFloat()
            val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COL_CARBS
                strokeWidth = 1f
                pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            }
            canvas.drawLine(left, targetY, right, targetY, dashPaint)
            val tPaint = Paint(smallPaint).apply {
                color = COL_CARBS
                textSize = 7.5f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Target $targetKcal", right, targetY - 2f, tPaint)
        }

        val slotW = chartW / totalDays
        val barW = (slotW * 0.52f).coerceAtMost(48f)
        val centerPaint = Paint(smallPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8.2f }
        val valPaint = Paint(smallPaint).apply {
            color = COL_INK
            textAlign = Paint.Align.CENTER
            textSize = 7.8f
            isFakeBoldText = true
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        dayKcals.forEachIndexed { idx, kcal ->
            val cx = left + slotW * idx + slotW / 2f
            val h = ((kcal / maxVal) * chartH).toFloat().coerceAtLeast(if (kcal > 0) 3f else 0f)
            val barTop = bottom - h
            barPaint.color = if (targetKcal > 0 && kcal > targetKcal * 1.1) COL_ALERT else COL_CARBS
            if (h > 0f) {
                canvas.drawRoundRect(RectF(cx - barW / 2f, barTop, cx + barW / 2f, bottom), 4f, 4f, barPaint)
                canvas.drawText(kcal.roundToInt().toString(), cx, barTop - 3f, valPaint)
            }
            canvas.drawText("Day ${idx + 1}", cx, bottom + 13f, centerPaint)
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = StringBuilder(candidate)
                } else {
                    if (line.isNotEmpty()) result.add(line.toString())
                    line = StringBuilder(word)
                }
            }
            if (line.isNotEmpty()) result.add(line.toString())
        }
        return result.take(8)
    }

    private fun drawFooter(
        canvas: Canvas,
        dividerPaint: Paint,
        bodyPaint: Paint,
        passwordProtectPdf: Boolean,
        pageNumber: Int,
        settings: ClinicalSettings = ClinicalSettings(),
    ) {
        val dietitianLine = buildList {
            if (settings.dietitianName.isNotBlank()) add(settings.dietitianName.trim())
            if (settings.dietitianDesignation.isNotBlank()) add(settings.dietitianDesignation.trim())
            if (settings.dietitianPhone.isNotBlank()) add("Ph: ${settings.dietitianPhone.trim()}")
            if (settings.dietitianEmail.isNotBlank()) add(settings.dietitianEmail.trim())
        }.joinToString(" · ")

        if (dietitianLine.isNotEmpty()) {
            canvas.drawLine(MARGIN_L, 778f, MARGIN_R, 778f, dividerPaint)
            val dPaint = Paint(bodyPaint).apply {
                color = COL_INK
                textSize = 8.8f
                isFakeBoldText = true
            }
            canvas.drawText("Dietitian: $dietitianLine", MARGIN_L + 4f, 795f, dPaint)
            canvas.drawText(
                "Generated offline by Sunkita · IFCT 2017, Anuvaad INDB, CoFID & USDA · ${if (passwordProtectPdf) "Lock Requested" else "Patient-Ready Copy"} · Page $pageNumber",
                MARGIN_L + 4f, 813f, bodyPaint,
            )
        } else {
            canvas.drawLine(MARGIN_L, 795f, MARGIN_R, 795f, dividerPaint)
            canvas.drawText(
                "Generated offline by Sunkita · IFCT 2017, Anuvaad INDB, CoFID & USDA · ${if (passwordProtectPdf) "Lock Requested" else "Patient-Ready Copy"} · Page $pageNumber",
                MARGIN_L + 4f, 813f, bodyPaint,
            )
        }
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
        measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
        settings: ClinicalSettings = ClinicalSettings(),
    ): Result<File> = generatePlanPdf(context, plan, meals, labs, measurementSystem, settings).onSuccess { file ->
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
