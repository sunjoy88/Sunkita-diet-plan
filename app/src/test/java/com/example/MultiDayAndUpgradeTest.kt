package com.example

import com.example.data.ClinicalEngine
import com.example.data.MeasurementSystem
import com.example.data.ThemeMode
import com.example.data.model.DietPlanEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.PlanStatus
import com.example.ui.BuilderTab
import com.example.ui.DraftPlanState
import com.example.util.BackupSnapshot
import com.example.util.EncryptedBackupManager
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiDayAndUpgradeTest {

    private fun assetsDir(): File {
        val candidates = listOf(
            File("app/src/main/assets"),
            File("src/main/assets"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/assets from ${File(".").absolutePath}")
    }

    @Test
    fun allFourBundledFoodDatasetsExistAndContainMicronutrients() {
        val root = assetsDir()
        val expected = listOf(
            "datasets/ifct2017.json" to 500,
            "datasets/indb2024.json" to 2000,
            "datasets/cofid2021.json" to 2500,
            "usda_baseline.json" to 300,
        )

        var totalFoods = 0
        expected.forEach { (relativePath, minCount) ->
            val file = File(root, relativePath)
            assertTrue("Missing bundled dataset: $relativePath", file.exists())
            val raw = file.readText()
            val array = if (raw.trimStart().startsWith("[")) {
                JSONArray(raw)
            } else {
                val obj = JSONObject(raw)
                obj.optJSONArray("foods") ?: obj.optJSONArray("items") ?: JSONArray()
            }
            assertTrue(
                "$relativePath has too few items: ${array.length()} < $minCount",
                array.length() >= minCount,
            )
            var nonZeroNa = 0
            var nonZeroK = 0
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val na = item.optDouble("sodiumMgPer100g", item.optDouble("sodiumMg", 0.0))
                val k = item.optDouble("potassiumMgPer100g", item.optDouble("potassiumMg", 0.0))
                if (na > 0.0) nonZeroNa++
                if (k > 0.0) nonZeroK++
            }
            assertTrue("$relativePath has zero sodium records", nonZeroNa > 100)
            assertTrue("$relativePath has zero potassium records", nonZeroK > 100)
            totalFoods += array.length()
        }
        assertTrue("Expected >5500 total bundled foods, found $totalFoods", totalFoods > 5500)
    }

    @Test
    fun metricImperialConversionsPreserveAsianIndianBmi() {
        val originalHeightCm = 170.0
        val originalWeightKg = 68.0
        val (feet, inches) = ClinicalEngine.cmToFtIn(originalHeightCm)
        val roundTripCm = ClinicalEngine.ftInToCm(feet, inches)
        assertEquals(originalHeightCm, roundTripCm, 0.4)

        val lb = ClinicalEngine.kgToLb(originalWeightKg)
        val roundTripKg = ClinicalEngine.lbToKg(lb)
        assertEquals(originalWeightKg, roundTripKg, 0.2)

        val metricBmi = ClinicalEngine.computeAsianIndianBmi(originalHeightCm, originalWeightKg)
        val imperialBmi = ClinicalEngine.computeAsianIndianBmi(roundTripCm, roundTripKg)
        assertEquals(metricBmi.value, imperialBmi.value, 0.2)
        assertEquals(metricBmi.category, imperialBmi.category)

        assertTrue(ClinicalEngine.formatHeight(170.0, MeasurementSystem.METRIC).contains("cm"))
        assertTrue(ClinicalEngine.formatHeight(170.0, MeasurementSystem.IMPERIAL).contains("'"))
        assertTrue(ClinicalEngine.formatWeight(68.0, MeasurementSystem.METRIC).contains("kg"))
        assertTrue(ClinicalEngine.formatWeight(68.0, MeasurementSystem.IMPERIAL).contains("lb"))
    }

    @Test
    fun multiDayMealHelpersScopeAndAverageAccurately() {
        val meals = listOf(
            MealItemEntity(
                planId = 1, dayNumber = 1, slotName = "Early", foodName = "Warm water + soaked almonds",
                source = "IFCT", state = "RAW",
                grams = 15.0, measureLabel = "6 almonds", kcal = 100.0, carbsG = 3.0, proteinG = 3.0,
                fatG = 8.0, fibreG = 2.0, sodiumMg = 1.0, potassiumMg = 100.0,
            ),
            MealItemEntity(
                planId = 1, dayNumber = 1, slotName = "Lunch", foodName = "Dal + Roti",
                source = "INDB", state = "COOKED",
                grams = 250.0, measureLabel = "1 bowl + 2 roti", kcal = 500.0, carbsG = 80.0, proteinG = 20.0,
                fatG = 10.0, fibreG = 10.0, sodiumMg = 350.0, potassiumMg = 400.0,
            ),
            MealItemEntity(
                planId = 1, dayNumber = 2, slotName = "Early", foodName = "Fenugreek water",
                source = "IFCT", state = "RAW",
                grams = 200.0, measureLabel = "1 glass", kcal = 40.0, carbsG = 8.0, proteinG = 2.0,
                fatG = 0.0, fibreG = 3.0, sodiumMg = 5.0, potassiumMg = 80.0,
            ),
            MealItemEntity(
                planId = 1, dayNumber = 2, slotName = "Dinner", foodName = "Khichdi",
                source = "INDB", state = "COOKED",
                grams = 300.0, measureLabel = "1.5 bowls", kcal = 360.0, carbsG = 60.0, proteinG = 14.0,
                fatG = 6.0, fibreG = 7.0, sodiumMg = 300.0, potassiumMg = 320.0,
            ),
        )

        assertEquals(2, ClinicalEngine.mealsForDay(meals, 1).size)
        assertEquals(2, ClinicalEngine.mealsForDay(meals, 2).size)
        assertEquals(600.0, ClinicalEngine.sumMealsForDay(meals, 1).kcal, 0.01)
        assertEquals(400.0, ClinicalEngine.sumMealsForDay(meals, 2).kcal, 0.01)
        assertEquals(500.0, ClinicalEngine.averageDailyTotals(meals, 2).kcal, 0.01)
    }

    @Test
    fun draftPlanDefaultsToEarlyAndPersistsCursorAndAdvice() {
        val defaultDraft = DraftPlanState()
        assertEquals("Early", defaultDraft.activeSlot)
        assertEquals(1, defaultDraft.totalDays)
        assertEquals(1, defaultDraft.activeDay)

        val edited = defaultDraft.copy(
            patientName = "Priya Rao",
            totalDays = 3,
            activeDay = 2,
            activeSlot = "Dinner",
            activeTab = BuilderTab.PLAN,
            patientStep = 3,
            recommendedOil = "15 ml mustard/olive oil per day",
            recommendedWater = "2.5 L/day",
            nutritionistAdvice = "Walk 20 min after dinner",
        )
        val entity = edited.toEntity(PlanStatus.DRAFT)
        assertEquals(3, entity.totalDays)
        assertEquals(2, entity.activeDay)
        assertEquals("Dinner", entity.activeSlot)
        assertEquals("PLAN", entity.activeTab)
        assertEquals(3, entity.activePatientStep)
        assertEquals("15 ml mustard/olive oil per day", entity.recommendedOil)
        assertEquals("2.5 L/day", entity.recommendedWater)
        assertEquals("Walk 20 min after dinner", entity.nutritionistAdvice)
    }

    @Test
    fun encryptedBackupSnapshotV3RoundTripsAndSupportsLegacyV2() {
        val snapshot = BackupSnapshot(
            exportedAt = "21 Dec 2026, 10:00",
            foods = emptyList(),
            plans = listOf(
                DietPlanEntity(
                    id = 7,
                    patientName = "Arjun Nair",
                    opdId = "",
                    age = 42,
                    sex = "Male",
                    activityLevel = "Moderate",
                    heightCm = 175.0,
                    weightKg = 74.0,
                    waistCm = 86.0,
                    bodyFatPct = 21.0,
                    physioStatus = "None",
                    conditionsCsv = "Diabetes",
                    equation = "ICMR-NIN 2020",
                    targetKcal = 1800,
                    targetCarbsG = 234,
                    targetProteinG = 72,
                    targetFatG = 64,
                    targetFibreG = 32,
                    sodiumLimitMg = 2300,
                    potassiumLimitMg = 3500,
                    hideLabsOnPdf = false,
                    passwordProtectPdf = false,
                    status = PlanStatus.DRAFT,
                    versionTag = "v1.0",
                    timestampLabel = "21 Dec 2026",
                    totalDays = 4,
                    activeDay = 3,
                    activeSlot = "Evening",
                    activeTab = "PLAN",
                    activePatientStep = 2,
                    recommendedOil = "3 tsp/day",
                    recommendedWater = "3 L/day",
                    nutritionistAdvice = "Limit refined flour",
                )
            ),
            meals = listOf(
                MealItemEntity(
                    id = 1,
                    planId = 7,
                    dayNumber = 3,
                    slotName = "Evening",
                    foodName = "Roasted chana",
                    source = "IFCT",
                    state = "COOKED",
                    grams = 30.0,
                    measureLabel = "1 handful",
                    kcal = 110.0,
                    carbsG = 18.0,
                    proteinG = 6.0,
                    fatG = 2.0,
                    fibreG = 4.0,
                    sodiumMg = 12.0,
                    potassiumMg = 210.0,
                )
            ),
            labs = emptyList(),
            templates = emptyList(),
            recipes = emptyList(),
            defaultEquation = "ICMR-NIN 2020",
            hideLabsOnPdf = false,
            autoSyncOnWifi = false,
            themeMode = ThemeMode.LIGHT,
            useDynamicColor = false,
            measurementSystem = MeasurementSystem.IMPERIAL,
            biometricLockEnabled = true,
        )

        val encoded = EncryptedBackupManager.encodeSnapshot(snapshot)
        val decoded = EncryptedBackupManager.decodeAndValidateSnapshot(encoded)
        assertEquals(MeasurementSystem.IMPERIAL, decoded.measurementSystem)
        assertTrue(decoded.biometricLockEnabled)
        assertEquals(4, decoded.plans.single().totalDays)
        assertEquals(3, decoded.plans.single().activeDay)
        assertEquals("Evening", decoded.plans.single().activeSlot)
        assertEquals("PLAN", decoded.plans.single().activeTab)
        assertEquals(2, decoded.plans.single().activePatientStep)
        assertEquals("3 tsp/day", decoded.plans.single().recommendedOil)
        assertEquals("3 L/day", decoded.plans.single().recommendedWater)
        assertEquals("Limit refined flour", decoded.plans.single().nutritionistAdvice)
        assertEquals(3, decoded.meals.single().dayNumber)

        // Legacy v2 payload omitting new fields must still decode cleanly with safe defaults
        val legacyJson = JSONObject(encoded.toString()).apply {
            getJSONObject("settings").apply {
                remove("measurementSystem")
                remove("biometricLockEnabled")
            }
            getJSONArray("plans").getJSONObject(0).apply {
                remove("totalDays")
                remove("activeDay")
                remove("activeSlot")
                remove("activeTab")
                remove("activePatientStep")
                remove("recommendedOil")
                remove("recommendedWater")
                remove("nutritionistAdvice")
            }
            getJSONArray("meals").getJSONObject(0).remove("dayNumber")
        }
        val legacyDecoded = EncryptedBackupManager.decodeAndValidateSnapshot(legacyJson)
        assertEquals(MeasurementSystem.METRIC, legacyDecoded.measurementSystem)
        assertEquals(false, legacyDecoded.biometricLockEnabled)
        assertEquals(1, legacyDecoded.plans.single().totalDays)
        assertEquals("Early", legacyDecoded.plans.single().activeSlot)
        assertEquals(1, legacyDecoded.meals.single().dayNumber)
    }
}
