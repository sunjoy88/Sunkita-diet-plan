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
        return when {
            name.contains("Potassium", ignoreCase = true) || name.contains("K+", ignoreCase = true) -> {
                if (fromUnit == "mmol/L" && toUnit == "mg/dL") {
                    ((value * 3.91) * 10.0).roundToInt() / 10.0
                } else if (fromUnit == "mg/dL" && toUnit == "mmol/L") {
                    ((value / 3.91) * 10.0).roundToInt() / 10.0
                } else value
            }
            name.contains("Glucose", ignoreCase = true) || name.contains("Sugar", ignoreCase = true) -> {
                if (fromUnit == "mg/dL" && toUnit == "mmol/L") {
                    ((value / 18.0) * 10.0).roundToInt() / 10.0
                } else if (fromUnit == "mmol/L" && toUnit == "mg/dL") {
                    (value * 18.0).roundToInt().toDouble()
                } else value
            }
            name.contains("HbA1c", ignoreCase = true) -> {
                if (fromUnit == "%" && toUnit == "mmol/mol") {
                    ((value - 2.15) * 10.929).roundToInt().toDouble()
                } else if (fromUnit == "mmol/mol" && toUnit == "%") {
                    (((value / 10.929) + 2.15) * 10.0).roundToInt() / 10.0
                } else value
            }
            else -> value
        }
    }

    fun formatNumber(value: Int): String = "%,d".format(value)
}
