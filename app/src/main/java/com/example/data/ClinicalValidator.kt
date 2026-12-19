package com.example.data

import com.example.data.model.LabParameterEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class ClinicalLabAlert(
    val title: String,
    val message: String,
    val severity: String, // "ERROR" or "WARNING"
)

object ClinicalValidator {

    /**
     * Sanitizes numeric text input so at most one decimal point can be entered.
     */
    fun sanitizeDecimalInput(raw: String, allowDecimal: Boolean = true): String {
        val sb = StringBuilder(raw.length)
        var seenDot = false
        for (ch in raw) {
            when {
                ch.isDigit() -> sb.append(ch)
                allowDecimal && ch == '.' && !seenDot -> {
                    if (sb.isEmpty()) sb.append('0')
                    sb.append('.')
                    seenDot = true
                }
            }
        }
        return sb.toString()
    }

    /**
     * Formats clinical doubles without discarding fractional precision or showing trailing .0.
     */
    fun formatClinicalNumber(value: Double, decimals: Int = 1): String {
        if (!value.isFinite() || value <= 0.0) return ""
        return if (abs(value - value.roundToInt()) < 0.001) {
            value.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun validatePatientStep1(
        patientName: String,
        age: Int,
        heightCm: Double,
        weightKg: Double,
        waistCm: Double,
        bodyFatPct: Double,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val name = patientName.trim()
        if (name.length < 2) {
            errors["patientName"] = "Enter patient name or ID (min 2 characters)."
        } else if (name.length > 100) {
            errors["patientName"] = "Patient name must be under 100 characters."
        }
        if (age !in 1..120) {
            errors["age"] = "Enter age between 1 and 120 years."
        }
        if (!heightCm.isFinite() || heightCm < 40.0 || heightCm > 250.0) {
            errors["heightCm"] = "Enter height between 40 and 250 cm."
        }
        if (!weightKg.isFinite() || weightKg < 1.0 || weightKg > 350.0) {
            errors["weightKg"] = "Enter weight between 1 and 350 kg."
        }
        if (waistCm != 0.0 && (!waistCm.isFinite() || waistCm < 20.0 || waistCm > 220.0)) {
            errors["waistCm"] = "Enter waist between 20 and 220 cm (or leave blank)."
        }
        if (bodyFatPct != 0.0 && (!bodyFatPct.isFinite() || bodyFatPct < 1.0 || bodyFatPct > 75.0)) {
            errors["bodyFatPct"] = "Enter body fat between 1 and 75% (or leave blank)."
        }
        return errors
    }

    fun validateTargets(
        targetKcal: Int,
        targetCarbsG: Int,
        targetProteinG: Int,
        targetFatG: Int,
        targetFibreG: Int,
        sodiumLimitMg: Int,
        potassiumLimitMg: Int,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        if (targetKcal !in 400..6000) errors["targetKcal"] = "Energy must be between 400 and 6,000 kcal."
        if (targetCarbsG !in 0..900) errors["targetCarbsG"] = "Carbs must be between 0 and 900 g."
        if (targetProteinG !in 0..400) errors["targetProteinG"] = "Protein must be between 0 and 400 g."
        if (targetFatG !in 0..300) errors["targetFatG"] = "Fat must be between 0 and 300 g."
        if (targetFibreG !in 0..120) errors["targetFibreG"] = "Fibre must be between 0 and 120 g."
        if (sodiumLimitMg !in 0..10_000) errors["sodiumLimitMg"] = "Sodium limit must be 0–10,000 mg."
        if (potassiumLimitMg !in 0..10_000) errors["potassiumLimitMg"] = "Potassium limit must be 0–10,000 mg."
        return errors
    }

    fun validateTargetsText(
        kcalStr: String,
        carbsStr: String,
        proteinStr: String,
        fatStr: String,
        fibreStr: String,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val kcal = kcalStr.toIntOrNull()
        val carbs = carbsStr.toIntOrNull()
        val protein = proteinStr.toIntOrNull()
        val fat = fatStr.toIntOrNull()
        val fibre = fibreStr.toIntOrNull()
        if (kcal == null || kcal !in 400..6000) errors["targetKcal"] = "400–6,000 kcal required."
        if (carbs == null || carbs !in 0..900) errors["targetCarbsG"] = "0–900 g required."
        if (protein == null || protein !in 0..400) errors["targetProteinG"] = "0–400 g required."
        if (fat == null || fat !in 0..300) errors["targetFatG"] = "0–300 g required."
        if (fibre == null || fibre !in 0..120) errors["targetFibreG"] = "0–120 g required."
        return errors
    }

    fun validateLabEntry(
        name: String,
        valueStr: String,
        unit: String,
        refRange: String,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        if (name.trim().isEmpty()) {
            errors["name"] = "Enter parameter name (e.g., HbA1c, K+, eGFR)."
        }
        val parsed = valueStr.toDoubleOrNull()
        if (parsed == null || !parsed.isFinite() || parsed < 0.0 || parsed > 100_000.0) {
            errors["value"] = "Enter a valid non-negative numeric value."
        }
        if (unit.trim().isEmpty()) {
            errors["unit"] = "Enter a unit (e.g., mmol/L, mg/dL, %)."
        }
        if (refRange.trim().isNotEmpty() && refRange.length > 40) {
            errors["refRange"] = "Reference range is too long."
        }
        return errors
    }

    fun evaluateLabFlag(
        name: String,
        value: Double,
        unit: String,
        refRange: String,
    ): String {
        val parsedRange = parseReferenceRange(refRange)
        if (parsedRange != null) {
            val (min, max) = parsedRange
            return when {
                min != null && value < min -> "Low"
                max != null && value > max -> "High"
                else -> "Normal"
            }
        }
        val lower = name.lowercase(Locale.ROOT)
        val u = unit.lowercase(Locale.ROOT)
        return when {
            lower.contains("hba1c") && u == "%" -> if (value > 5.6) "High" else if (value < 4.0) "Low" else "Normal"
            (lower.contains("potassium") || lower.contains("k+")) && u == "mmol/l" ->
                when { value > 5.1 -> "High"; value < 3.5 -> "Low"; else -> "Normal" }
            (lower.contains("sodium") || lower.contains("na+")) && u == "mmol/l" ->
                when { value > 145.0 -> "High"; value < 135.0 -> "Low"; else -> "Normal" }
            lower.contains("egfr") -> if (value < 60.0) "Low" else "Normal"
            lower.contains("fasting") && (lower.contains("glucose") || lower.contains("sugar")) && u == "mg/dl" ->
                when { value > 100.0 -> "High"; value < 70.0 -> "Low"; else -> "Normal" }
            lower.contains("creatinine") && u == "mg/dl" ->
                when { value > 1.3 -> "High"; value < 0.6 -> "Low"; else -> "Normal" }
            lower.contains("tsh") ->
                when { value > 4.5 -> "High"; value < 0.4 -> "Low"; else -> "Normal" }
            else -> "Normal"
        }
    }

    private fun parseReferenceRange(refRange: String): Pair<Double?, Double?>? {
        val clean = refRange.trim().replace("–", "-").replace("—", "-")
        if (clean.isEmpty()) return null

        val betweenRegex = Regex("""([0-9]+(?:\.[0-9]+)?)\s*-\s*([0-9]+(?:\.[0-9]+)?)""")
        betweenRegex.find(clean)?.let { m ->
            val lo = m.groupValues[1].toDoubleOrNull()
            val hi = m.groupValues[2].toDoubleOrNull()
            if (lo != null && hi != null && lo <= hi) return lo to hi
        }
        val gtRegex = Regex("""[>≥]=?\s*([0-9]+(?:\.[0-9]+)?)""")
        gtRegex.find(clean)?.let { m ->
            val lo = m.groupValues[1].toDoubleOrNull()
            if (lo != null) return lo to null
        }
        val ltRegex = Regex("""[<≤]=?\s*([0-9]+(?:\.[0-9]+)?)""")
        ltRegex.find(clean)?.let { m ->
            val hi = m.groupValues[1].toDoubleOrNull()
            if (hi != null) return null to hi
        }
        return null
    }

    /**
     * Dynamically computes clinical conflict alerts strictly from the patient's real logged labs
     * and selected conditions. Returns an empty list when no conflicts exist.
     */
    fun computeLabAlerts(
        labs: List<LabParameterEntity>,
        conditions: Set<String>,
        sodiumLimitMg: Int,
        potassiumLimitMg: Int,
        plannedTotals: NutrientTotals? = null,
    ): List<ClinicalLabAlert> {
        val alerts = mutableListOf<ClinicalLabAlert>()
        val hasHtn = conditions.any { it.contains("Hypertension", true) || it.contains("HTN", true) }
        val hasCkd = conditions.any { it.contains("CKD", true) || it.contains("Renal", true) }
        val hasDm = conditions.any { it.contains("Diabetes", true) || it.contains("DM", true) }

        val highK = labs.firstOrNull {
            (it.name.contains("K+", true) || it.name.contains("Potassium", true)) && it.flag == "High"
        }
        val lowEgfr = labs.firstOrNull {
            it.name.contains("eGFR", true) && it.flag == "Low"
        }
        if (highK != null && lowEgfr != null) {
            val kText = "${formatClinicalNumber(highK.value)} ${highK.unit}"
            val gText = "${formatClinicalNumber(lowEgfr.value)} ${lowEgfr.unit}"
            val contextNote = if (hasHtn) {
                " This conflicts with standard high-potassium Hypertension guidance — review K+ ceiling ($potassiumLimitMg mg)."
            } else {
                " Restrict dietary potassium (current ceiling: $potassiumLimitMg mg) and confirm with clinician."
            }
            alerts.add(
                ClinicalLabAlert(
                    title = "Potassium & Renal Alert",
                    message = "High K+ ($kText) with low eGFR ($gText).$contextNote",
                    severity = "ERROR",
                ),
            )
        } else if (highK != null) {
            val kText = "${formatClinicalNumber(highK.value)} ${highK.unit}"
            alerts.add(
                ClinicalLabAlert(
                    title = "Elevated Potassium",
                    message = "Logged K+ is $kText (above reference). Keep dietary potassium within $potassiumLimitMg mg/day.",
                    severity = "ERROR",
                ),
            )
        } else if (lowEgfr != null && !hasCkd) {
            val gText = "${formatClinicalNumber(lowEgfr.value)} ${lowEgfr.unit}"
            alerts.add(
                ClinicalLabAlert(
                    title = "Reduced eGFR",
                    message = "Logged eGFR is $gText. Consider adding renal guardrails for sodium ($sodiumLimitMg mg) and potassium.",
                    severity = "WARNING",
                ),
            )
        }

        val highHba1c = labs.firstOrNull { it.name.contains("HbA1c", true) && it.flag == "High" }
        if (highHba1c != null && !hasDm) {
            val valText = "${formatClinicalNumber(highHba1c.value)} ${highHba1c.unit}"
            alerts.add(
                ClinicalLabAlert(
                    title = "Elevated HbA1c",
                    message = "Logged HbA1c is $valText. Consider enabling Diabetes glycemic guardrails.",
                    severity = "WARNING",
                ),
            )
        }

        if (plannedTotals != null) {
            if (plannedTotals.potassiumMg > potassiumLimitMg && potassiumLimitMg > 0) {
                alerts.add(
                    ClinicalLabAlert(
                        title = "Potassium Ceiling Exceeded",
                        message = "Planned meals provide ${plannedTotals.potassiumMg.roundToInt()} mg K+ (limit: $potassiumLimitMg mg).",
                        severity = "ERROR",
                    ),
                )
            }
            if (plannedTotals.sodiumMg > sodiumLimitMg && sodiumLimitMg > 0) {
                alerts.add(
                    ClinicalLabAlert(
                        title = "Sodium Ceiling Exceeded",
                        message = "Planned meals provide ${plannedTotals.sodiumMg.roundToInt()} mg Na (limit: $sodiumLimitMg mg).",
                        severity = "ERROR",
                    ),
                )
            }
        }
        return alerts
    }

    fun validatePortionGrams(raw: String): String? {
        val g = raw.toDoubleOrNull()
        return when {
            raw.isBlank() -> "Enter weight in grams."
            g == null || !g.isFinite() || g < 1.0 -> "Weight must be at least 1 g."
            g > 5000.0 -> "Weight must be 5,000 g or less."
            else -> null
        }
    }

    fun validateTemplate(
        name: String,
        energyStr: String,
        carbsPctStr: String,
        proteinPctStr: String,
        fatPctStr: String,
        sodiumStr: String,
        potassiumStr: String,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        if (name.trim().length < 2) errors["name"] = "Enter template name (min 2 characters)."
        val kcal = energyStr.toIntOrNull()
        if (kcal == null || kcal !in 400..6000) errors["energy"] = "Energy must be 400–6,000 kcal."

        val c = carbsPctStr.toIntOrNull()
        val p = proteinPctStr.toIntOrNull()
        val f = fatPctStr.toIntOrNull()
        if (c == null || c !in 0..100) errors["carbs"] = "0–100%"
        if (p == null || p !in 0..100) errors["protein"] = "0–100%"
        if (f == null || f !in 0..100) errors["fat"] = "0–100%"
        if (c != null && p != null && f != null && (c + p + f) != 100) {
            errors["macrosSum"] = "Macro percentages must total 100% (currently ${c + p + f}%)."
        }

        val na = sodiumStr.toIntOrNull()
        if (na == null || na !in 0..10_000) errors["sodium"] = "Sodium must be 0–10,000 mg."
        val k = potassiumStr.toIntOrNull()
        if (k == null || k !in 0..10_000) errors["potassium"] = "Potassium must be 0–10,000 mg."
        return errors
    }

    fun validateRecipe(
        name: String,
        portionStr: String,
        yieldStr: String,
        ingredientCount: Int,
        hasInvalidIngredientWeight: Boolean,
    ): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        if (name.trim().length < 2) errors["name"] = "Enter dish name (min 2 characters)."
        val portion = portionStr.toIntOrNull()
        if (portion == null || portion !in 1..5000) errors["portion"] = "Portion must be 1–5,000 g."
        val yieldG = yieldStr.toDoubleOrNull()
        if (yieldG == null || !yieldG.isFinite() || yieldG < 1.0 || yieldG > 50_000.0) {
            errors["yield"] = "Cooked yield must be 1–50,000 g."
        }
        if (ingredientCount == 0) {
            errors["ingredients"] = "Add at least one raw ingredient."
        } else if (hasInvalidIngredientWeight) {
            errors["ingredients"] = "Every ingredient weight must be greater than 0 g."
        }
        return errors
    }

    fun validateCustomSlot(rawName: String, existingSlots: List<String>): String? {
        val trimmed = rawName.trim()
        return when {
            trimmed.length < 2 -> "Enter a slot name (min 2 characters)."
            existingSlots.any { it.equals(trimmed, ignoreCase = true) } -> "Slot '$trimmed' already exists."
            trimmed.length > 30 -> "Slot name must be under 30 characters."
            else -> null
        }
    }

    fun validateCustomCondition(rawName: String, existingConditions: Set<String>): String? {
        val trimmed = rawName.trim()
        return when {
            trimmed.length < 2 -> "Enter a condition name (min 2 characters)."
            existingConditions.any { it.equals(trimmed, ignoreCase = true) } -> "Condition already added."
            trimmed.length > 40 -> "Condition name must be under 40 characters."
            else -> null
        }
    }
}
