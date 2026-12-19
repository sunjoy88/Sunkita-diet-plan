package com.example

import com.example.data.ClinicalValidator
import com.example.data.NutrientTotals
import com.example.data.model.LabParameterEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClinicalValidatorTest {

    @Test
    fun sanitizeDecimalInput_preventsMultipleDotsAndLeadingDot() {
        assertEquals("62.54", ClinicalValidator.sanitizeDecimalInput("62.5.4", allowDecimal = true))
        assertEquals("0.5", ClinicalValidator.sanitizeDecimalInput(".5", allowDecimal = true))
        assertEquals("625", ClinicalValidator.sanitizeDecimalInput("62.5", allowDecimal = false))
        assertEquals("170.23", ClinicalValidator.sanitizeDecimalInput("1a70.2b.3", allowDecimal = true))
    }

    @Test
    fun formatClinicalNumber_preservesFractionsAndStripsTrailingZero() {
        assertEquals("62.5", ClinicalValidator.formatClinicalNumber(62.5))
        assertEquals("70", ClinicalValidator.formatClinicalNumber(70.0))
        assertEquals("", ClinicalValidator.formatClinicalNumber(0.0))
        assertEquals("5.4", ClinicalValidator.formatClinicalNumber(5.40))
    }

    @Test
    fun validatePatientStep1_rejectsOutOfBoundsAndAcceptsValid() {
        val bad = ClinicalValidator.validatePatientStep1(
            patientName = "A",
            age = 0,
            heightCm = 30.0,
            weightKg = 400.0,
            waistCm = 10.0,
            bodyFatPct = 90.0,
        )
        assertTrue(bad.containsKey("patientName"))
        assertTrue(bad.containsKey("age"))
        assertTrue(bad.containsKey("heightCm"))
        assertTrue(bad.containsKey("weightKg"))
        assertTrue(bad.containsKey("waistCm"))
        assertTrue(bad.containsKey("bodyFatPct"))

        val good = ClinicalValidator.validatePatientStep1(
            patientName = "Anita Rao",
            age = 46,
            heightCm = 160.5,
            weightKg = 62.4,
            waistCm = 0.0,
            bodyFatPct = 0.0,
        )
        assertTrue(good.isEmpty())
    }

    @Test
    fun validateTargets_checksBounds() {
        val bad = ClinicalValidator.validateTargets(
            targetKcal = 100,
            targetCarbsG = -5,
            targetProteinG = 500,
            targetFatG = 350,
            targetFibreG = 200,
            sodiumLimitMg = 15_000,
            potassiumLimitMg = -1,
        )
        assertEquals(7, bad.size)

        val good = ClinicalValidator.validateTargets(1800, 225, 90, 60, 30, 2000, 2500)
        assertTrue(good.isEmpty())
    }

    @Test
    fun evaluateLabFlag_usesCustomRefRangesAndClinicalFallbacks() {
        assertEquals("High", ClinicalValidator.evaluateLabFlag("Serum K+", 5.4, "mmol/L", "3.5-5.1"))
        assertEquals("Low", ClinicalValidator.evaluateLabFlag("Serum K+", 3.1, "mmol/L", "3.5-5.1"))
        assertEquals("Normal", ClinicalValidator.evaluateLabFlag("Serum K+", 4.2, "mmol/L", "3.5-5.1"))
        assertEquals("Low", ClinicalValidator.evaluateLabFlag("eGFR", 48.0, "mL/min", ">60"))
        assertEquals("High", ClinicalValidator.evaluateLabFlag("HbA1c", 6.8, "%", ""))
        assertEquals("Normal", ClinicalValidator.evaluateLabFlag("HbA1c", 5.2, "%", ""))
        assertEquals("High", ClinicalValidator.evaluateLabFlag("TSH", 7.2, "mIU/L", ""))
        assertEquals("Low", ClinicalValidator.evaluateLabFlag("Custom", 10.0, "u", ">= 15"))
        assertEquals("High", ClinicalValidator.evaluateLabFlag("Custom", 12.0, "u", "< 10"))
    }

    @Test
    fun computeLabAlerts_isDynamicAndReportsConflictsOnlyWhenPresent() {
        val emptyAlerts = ClinicalValidator.computeLabAlerts(
            labs = emptyList(),
            conditions = setOf("Hypertension"),
            sodiumLimitMg = 1500,
            potassiumLimitMg = 3500,
            plannedTotals = NutrientTotals(1500.0, 200.0, 60.0, 45.0, 28.0, 1200.0, 2100.0),
        )
        assertTrue(emptyAlerts.isEmpty())

        val labs = listOf(
            LabParameterEntity(id = 1, planId = 1, name = "Potassium (K+)", refRange = "3.5-5.1", value = 5.4, unit = "mmol/L", altUnit = "", flag = "High"),
            LabParameterEntity(id = 2, planId = 1, name = "eGFR", refRange = ">60", value = 42.0, unit = "mL/min", altUnit = "", flag = "Low"),
            LabParameterEntity(id = 3, planId = 1, name = "HbA1c", refRange = "<5.7", value = 6.9, unit = "%", altUnit = "", flag = "High"),
        )
        val alerts = ClinicalValidator.computeLabAlerts(
            labs = labs,
            conditions = setOf("Hypertension"),
            sodiumLimitMg = 1500,
            potassiumLimitMg = 2000,
            plannedTotals = NutrientTotals(1800.0, 220.0, 70.0, 50.0, 30.0, 1850.0, 2400.0),
        )
        val titles = alerts.map { it.title }
        assertTrue(titles.contains("Potassium & Renal Alert"))
        assertTrue(titles.contains("Elevated HbA1c"))
        assertTrue(titles.contains("Potassium Ceiling Exceeded"))
        assertTrue(titles.contains("Sodium Ceiling Exceeded"))
    }

    @Test
    fun validateTemplate_enforcesMacroSum100() {
        val bad = ClinicalValidator.validateTemplate(
            name = "Low Na",
            energyStr = "1600",
            carbsPctStr = "50",
            proteinPctStr = "20",
            fatPctStr = "20",
            sodiumStr = "1500",
            potassiumStr = "2000",
        )
        assertNotNull(bad["macrosSum"])

        val good = ClinicalValidator.validateTemplate(
            name = "Low Na",
            energyStr = "1600",
            carbsPctStr = "55",
            proteinPctStr = "15",
            fatPctStr = "30",
            sodiumStr = "1500",
            potassiumStr = "2000",
        )
        assertTrue(good.isEmpty())
    }

    @Test
    fun validateRecipe_requiresIngredientsAndValidWeights() {
        val noIng = ClinicalValidator.validateRecipe("Dal", "150", "400", 0, false)
        assertNotNull(noIng["ingredients"])

        val badWeight = ClinicalValidator.validateRecipe("Dal", "150", "400", 2, true)
        assertNotNull(badWeight["ingredients"])

        val ok = ClinicalValidator.validateRecipe("Dal", "150", "400", 2, false)
        assertTrue(ok.isEmpty())
    }

    @Test
    fun validatePortionSlotAndCondition_preventDuplicatesAndInvalidValues() {
        assertNotNull(ClinicalValidator.validatePortionGrams(""))
        assertNotNull(ClinicalValidator.validatePortionGrams("0"))
        assertNotNull(ClinicalValidator.validatePortionGrams("6000"))
        assertNull(ClinicalValidator.validatePortionGrams("75.5"))

        assertNotNull(ClinicalValidator.validateCustomSlot("lunch", listOf("Breakfast", "Lunch")))
        assertNotNull(ClinicalValidator.validateCustomSlot("A", listOf("Lunch")))
        assertNull(ClinicalValidator.validateCustomSlot("Bedtime", listOf("Lunch")))

        assertNotNull(ClinicalValidator.validateCustomCondition("ckd", setOf("CKD")))
        assertNull(ClinicalValidator.validateCustomCondition("PCOS", setOf("CKD")))
    }
}
