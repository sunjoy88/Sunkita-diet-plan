package com.example.data

import com.example.data.model.FoodItemEntity
import com.example.data.model.MealItemEntity
import kotlin.math.pow
import kotlin.math.roundToInt

data class BmiResult(
    val value: Double,
    val category: String,
    val isAlert: Boolean,
    val isWarning: Boolean,
)

data class ComputedTargets(
    val kcal: Int,
    val carbsG: Int,
    val proteinG: Int,
    val fatG: Int,
    val fibreG: Int,
)

data class NutrientTotals(
    val kcal: Double,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val fibreG: Double,
    val sodiumMg: Double,
    val potassiumMg: Double,
) {
    val carbsPct: Int
        get() {
            val macroKcal = carbsG * 4 + proteinG * 4 + fatG * 9
            return if (macroKcal <= 0.0) 0 else ((carbsG * 4 / macroKcal) * 100).roundToInt()
        }
    val proteinPct: Int
        get() {
            val macroKcal = carbsG * 4 + proteinG * 4 + fatG * 9
            return if (macroKcal <= 0.0) 0 else ((proteinG * 4 / macroKcal) * 100).roundToInt()
        }
    val fatPct: Int
        get() {
            val macroKcal = carbsG * 4 + proteinG * 4 + fatG * 9
            return if (macroKcal <= 0.0) 0 else (100 - carbsPct - proteinPct).coerceAtLeast(0)
        }
}

data class GuardrailSummary(
    val text: String,
    val sodiumMaxMg: Int,
    val potassiumMaxMg: Int,
    val fibreMinG: Int,
)

object ClinicalEngine {

    /**
     * Asian Indian BMI consensus cutoffs (ICMR / Misra et al. 2009).
     */
    fun computeAsianIndianBmi(heightCm: Double, weightKg: Double): BmiResult {
        if (heightCm <= 0.0 || weightKg <= 0.0) {
            return BmiResult(0.0, "—", isAlert = false, isWarning = false)
        }
        val heightM = heightCm / 100.0
        val bmi = weightKg / heightM.pow(2.0)
        val rounded = (bmi * 10.0).roundToInt() / 10.0
        return when {
            rounded < 18.5 -> BmiResult(rounded, "Underweight", isAlert = false, isWarning = true)
            rounded < 23.0 -> BmiResult(rounded, "Normal", isAlert = false, isWarning = false)
            rounded < 25.0 -> BmiResult(rounded, "Overweight", isAlert = false, isWarning = true)
            rounded < 30.0 -> BmiResult(rounded, "Obese I", isAlert = false, isWarning = true)
            else -> BmiResult(rounded, "Obese II", isAlert = true, isWarning = false)
        }
    }

    /**
     * Deterministic Indian-calibrated daily energy & macro target calculator.
     */
    fun computeDailyTargets(
        equation: String,
        age: Int,
        sex: String,
        activityLevel: String,
        heightCm: Double,
        weightKg: Double,
        physioStatus: String,
        conditions: Set<String>,
    ): ComputedTargets {
        val isMale = sex.equals("Male", ignoreCase = true)
        val factor = when (activityLevel) {
            "Heavy" -> 1.9
            "Moderate" -> 1.65
            else -> 1.4
        }
        val ibw = if (isMale) {
            (heightCm - 100.0).coerceAtLeast(45.0)
        } else {
            (heightCm - 105.0).coerceAtLeast(40.0)
        }
        val adjBw = ibw + 0.25 * (weightKg - ibw).coerceAtLeast(0.0)
        val effectiveWeight = if (equation == "Adjusted BW") adjBw else weightKg

        val bmr = when (equation) {
            "Mifflin-St Jeor" -> (10.0 * effectiveWeight) + (6.25 * heightCm) - (5.0 * age) + if (isMale) 5.0 else -161.0
            else -> {
                // ICMR-NIN 2020 approximate calibrated BMR
                val base = (10.0 * effectiveWeight) + (6.25 * heightCm) - (5.0 * age) + if (isMale) 5.0 else -161.0
                base * 0.95
            }
        }
        var kcal = (bmr * factor).roundToInt()
        when (physioStatus) {
            "Pregnant" -> kcal += 350
            "Lactating" -> kcal += 520
        }
        // Keep safe clinical bounds
        kcal = ((kcal / 10.0).roundToInt() * 10).coerceIn(1100, 3200)

        val isCkd = conditions.any { it.contains("CKD", ignoreCase = true) }
        val isDm = conditions.any { it.contains("Diabetes", ignoreCase = true) || it.contains("T2DM", ignoreCase = true) }

        val carbRatio = when {
            isCkd -> 0.56
            isDm -> 0.52
            else -> 0.55
        }
        val proteinRatio = when {
            isCkd -> 0.13
            isDm -> 0.16
            else -> 0.18
        }
        val fatRatio = (1.0 - carbRatio - proteinRatio).coerceAtLeast(0.18)

        return ComputedTargets(
            kcal = kcal,
            carbsG = ((kcal * carbRatio) / 4.0).roundToInt(),
            proteinG = ((kcal * proteinRatio) / 4.0).roundToInt(),
            fatG = ((kcal * fatRatio) / 9.0).roundToInt(),
            fibreG = if (isDm) 32 else 28,
        )
    }

    /**
     * Composable clinical condition guardrails — automatically applies the strictest ceiling.
     */
    fun resolveGuardrails(conditions: Set<String>): GuardrailSummary {
        var sodiumMax = 2300
        var potassiumMax = 3500
        var fibreMin = 25
        val notes = mutableListOf<String>()

        if (conditions.any { it.contains("Hypertension", ignoreCase = true) || it.contains("HTN", ignoreCase = true) }) {
            sodiumMax = minOf(sodiumMax, 1500)
            notes.add("Na < 1,500 mg")
        }
        if (conditions.any { it.contains("Diabetes", ignoreCase = true) || it.contains("DM", ignoreCase = true) }) {
            fibreMin = maxOf(fibreMin, 30)
            notes.add("GI < 55")
            notes.add("Fibre ≥ 30 g")
        }
        if (conditions.any { it.contains("CKD", ignoreCase = true) }) {
            sodiumMax = minOf(sodiumMax, 1500)
            potassiumMax = minOf(potassiumMax, 2000)
            if ("Na < 1,500 mg" !in notes) notes.add("Na < 1,500 mg")
            notes.add("K+ < 2,000 mg")
        }
        if (conditions.any { it.contains("Hyperthyroidism", ignoreCase = true) || it.contains("Thyroid", ignoreCase = true) }) {
            notes.add("Iodine < 50 µg")
        }
        if (notes.isEmpty()) {
            notes.add("Na < 2,300 mg · Balanced ICMR-NIN 2020")
        }
        return GuardrailSummary(
            text = notes.joinToString(" · "),
            sodiumMaxMg = sodiumMax,
            potassiumMaxMg = potassiumMax,
            fibreMinG = fibreMin,
        )
    }

    fun scaleFood(food: FoodItemEntity, grams: Double): NutrientTotals {
        val factor = (grams.coerceAtLeast(0.0)) / 100.0
        return NutrientTotals(
            kcal = food.kcalPer100g * factor,
            carbsG = food.carbsPer100g * factor,
            proteinG = food.proteinPer100g * factor,
            fatG = food.fatPer100g * factor,
            fibreG = food.fibrePer100g * factor,
            sodiumMg = food.sodiumMgPer100g * factor,
            potassiumMg = food.potassiumMgPer100g * factor,
        )
    }

    fun sumMeals(items: List<MealItemEntity>): NutrientTotals {
        var kcal = 0.0
        var c = 0.0
        var p = 0.0
        var f = 0.0
        var fib = 0.0
        var na = 0.0
        var k = 0.0
        for (item in items) {
            kcal += item.kcal
            c += item.carbsG
            p += item.proteinG
            f += item.fatG
            fib += item.fibreG
            na += item.sodiumMg
            k += item.potassiumMg
        }
        return NutrientTotals(kcal, c, p, f, fib, na, k)
    }

    /**
     * Lab parameter unit toggle with real clinical conversion factors.
     */
    fun convertLabValue(name: String, value: Double, fromUnit: String, toUnit: String): Double {
        if (fromUnit == toUnit) return value
        val n = name.lowercase()
        fun r1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
        fun r2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
        return when {
            // Identity SI <-> mEq/L for monovalent electrolytes & TSH uIU/mL <-> mIU/L
            (fromUnit == "mmol/L" && toUnit == "mEq/L") || (fromUnit == "mEq/L" && toUnit == "mmol/L") -> r1(value)
            (fromUnit == "mIU/L" && toUnit == "µIU/mL") || (fromUnit == "µIU/mL" && toUnit == "mIU/L") -> r2(value)
            (fromUnit == "ng/mL" && toUnit == "µg/L") || (fromUnit == "µg/L" && toUnit == "ng/mL") -> r1(value)

            n.contains("potassium") || n.contains("k+") -> {
                if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value * 3.91)
                else if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value / 3.91)
                else value
            }
            n.contains("glucose") || n.contains("sugar") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r1(value / 18.0)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") (value * 18.0).roundToInt().toDouble()
                else value
            }
            n.contains("hba1c") -> {
                if (fromUnit == "%" && toUnit == "mmol/mol") ((value - 2.15) * 10.929).roundToInt().toDouble()
                else if (fromUnit == "mmol/mol" && toUnit == "%") r1((value / 10.929) + 2.15)
                else value
            }
            n.contains("creatinine") -> {
                if (fromUnit == "mg/dL" && toUnit == "µmol/L") r1(value * 88.4)
                else if (fromUnit == "µmol/L" && toUnit == "mg/dL") r2(value / 88.4)
                else value
            }
            n.contains("uric acid") -> {
                if (fromUnit == "mg/dL" && toUnit == "µmol/L") r1(value * 59.48)
                else if (fromUnit == "µmol/L" && toUnit == "mg/dL") r1(value / 59.48)
                else value
            }
            n.contains("bilirubin") -> {
                if (fromUnit == "mg/dL" && toUnit == "µmol/L") r1(value * 17.1)
                else if (fromUnit == "µmol/L" && toUnit == "mg/dL") r2(value / 17.1)
                else value
            }
            n.contains("bun") || n.contains("urea nitrogen") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r1(value * 0.357)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value / 0.357)
                else value
            }
            n.contains("urea") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r1(value * 0.166)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value / 0.166)
                else value
            }
            n.contains("cholesterol") || n.contains("hdl") || n.contains("ldl") || n.contains("vldl") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value * 0.02586)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") (value / 0.02586).roundToInt().toDouble()
                else value
            }
            n.contains("triglyceride") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value * 0.01129)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") (value / 0.01129).roundToInt().toDouble()
                else value
            }
            n.contains("calcium") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value * 0.25)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value / 0.25)
                else value
            }
            n.contains("phosphorus") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value * 0.323)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value / 0.323)
                else value
            }
            n.contains("magnesium") -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") r2(value * 0.411)
                else if (fromUnit == "mmol/L" && toUnit == "mg/dL") r1(value / 0.411)
                else value
            }
            n.contains("vitamin d") -> {
                if (fromUnit == "ng/mL" && toUnit == "nmol/L") r1(value * 2.496)
                else if (fromUnit == "nmol/L" && toUnit == "ng/mL") r1(value / 2.496)
                else value
            }
            n.contains("b12") -> {
                if (fromUnit == "pg/mL" && toUnit == "pmol/L") r1(value * 0.738)
                else if (fromUnit == "pmol/L" && toUnit == "pg/mL") r1(value / 0.738)
                else value
            }
            n.contains("iron") -> {
                if (fromUnit == "µg/dL" && toUnit == "µmol/L") r1(value * 0.179)
                else if (fromUnit == "µmol/L" && toUnit == "µg/dL") r1(value / 0.179)
                else value
            }
            // g/dL <-> g/L (Hemoglobin, Albumin, Protein, MCHC)
            fromUnit == "g/dL" && toUnit == "g/L" -> r1(value * 10.0)
            fromUnit == "g/L" && toUnit == "g/dL" -> r1(value / 10.0)
            else -> value
        }
    }

    fun formatNumber(value: Int): String = "%,d".format(value)

    /**
     * Formats patient display label without fabricating or showing a dangling separator when OPD is blank.
     */
    fun formatPatientTitle(patientName: String, opdId: String): String {
        val name = patientName.trim().ifBlank { "Untitled Draft" }
        val opd = opdId.trim()
        return if (opd.isNotEmpty()) "$name · $opd" else name
    }

    /**
     * Generates a safe filename segment from OPD number, else patient name, else plan ID.
     */
    fun safePdfFileSlug(patientName: String, opdId: String, planId: Long): String {
        val raw = opdId.trim().ifBlank { patientName.trim() }.ifBlank { "plan_$planId" }
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').ifBlank { "plan_$planId" }
    }

    // --- Unit conversions (canonical storage stays Metric cm/kg) ---
    const val CM_PER_INCH = 2.54
    const val KG_PER_LB = 0.45359237

    fun cmToFtIn(cm: Double): Pair<Int, Double> {
        if (cm <= 0.0 || !cm.isFinite()) return 0 to 0.0
        val totalInches = cm / CM_PER_INCH
        val feet = (totalInches / 12.0).toInt()
        val inches = ((totalInches - feet * 12.0) * 10.0).roundToInt() / 10.0
        return if (inches >= 12.0) (feet + 1) to 0.0 else feet to inches
    }

    fun ftInToCm(feet: Int, inches: Double): Double {
        val safeFeet = feet.coerceAtLeast(0)
        val safeInches = inches.coerceAtLeast(0.0)
        val totalInches = safeFeet * 12.0 + safeInches
        return if (totalInches <= 0.0) 0.0 else ((totalInches * CM_PER_INCH) * 10.0).roundToInt() / 10.0
    }

    fun kgToLb(kg: Double): Double {
        if (kg <= 0.0 || !kg.isFinite()) return 0.0
        return ((kg / KG_PER_LB) * 10.0).roundToInt() / 10.0
    }

    fun lbToKg(lb: Double): Double {
        if (lb <= 0.0 || !lb.isFinite()) return 0.0
        return ((lb * KG_PER_LB) * 100.0).roundToInt() / 100.0
    }

    fun formatHeight(heightCm: Double, system: MeasurementSystem): String {
        if (heightCm <= 0.0) return "—"
        return when (system) {
            MeasurementSystem.METRIC -> "${heightCm.roundToInt()} cm"
            MeasurementSystem.IMPERIAL -> {
                val (ft, inch) = cmToFtIn(heightCm)
                val inchStr = if (inch % 1.0 == 0.0) inch.toInt().toString() else "%.1f".format(inch)
                "$ft' $inchStr\""
            }
        }
    }

    fun formatWeight(weightKg: Double, system: MeasurementSystem): String {
        if (weightKg <= 0.0) return "—"
        return when (system) {
            MeasurementSystem.METRIC -> {
                val rounded = (weightKg * 10.0).roundToInt() / 10.0
                if (rounded % 1.0 == 0.0) "${rounded.toInt()} kg" else "%.1f kg".format(rounded)
            }
            MeasurementSystem.IMPERIAL -> {
                val lb = kgToLb(weightKg)
                if (lb % 1.0 == 0.0) "${lb.toInt()} lb" else "%.1f lb".format(lb)
            }
        }
    }

    fun mealsForDay(meals: List<MealItemEntity>, dayNumber: Int): List<MealItemEntity> =
        meals.filter { it.dayNumber.coerceAtLeast(1) == dayNumber }

    fun sumMealsForDay(meals: List<MealItemEntity>, dayNumber: Int): NutrientTotals =
        sumMeals(mealsForDay(meals, dayNumber))

    fun averageDailyTotals(meals: List<MealItemEntity>, totalDays: Int): NutrientTotals {
        val safeDays = totalDays.coerceIn(1, 7)
        val total = sumMeals(meals)
        return NutrientTotals(
            kcal = total.kcal / safeDays,
            carbsG = total.carbsG / safeDays,
            proteinG = total.proteinG / safeDays,
            fatG = total.fatG / safeDays,
            fibreG = total.fibreG / safeDays,
            sodiumMg = total.sodiumMg / safeDays,
            potassiumMg = total.potassiumMg / safeDays,
        )
    }

    fun formatSlotLabel(slot: String): String = slot.ifBlank { "Early" }
}
