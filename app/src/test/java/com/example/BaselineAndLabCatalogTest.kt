package com.example

import com.example.data.ClinicalEngine
import com.example.data.LabTestCatalog
import com.example.data.model.FoodSourceIds
import com.example.util.FoodDataSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BaselineAndLabCatalogTest {

    private fun loadUsdaBaselineText(): String {
        val candidates = listOf(
            File("src/main/assets/usda_baseline.json"),
            File("app/src/main/assets/usda_baseline.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("usda_baseline.json not found in expected asset paths")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun usdaBaselineAsset_parsesCleanlyWithUniqueIdsAndNoEmbeddedKeys() {
        val raw = loadUsdaBaselineText()
        assertFalse("Baseline must not contain api_key fields", raw.contains("api_key", ignoreCase = true))
        assertFalse("Baseline must not contain apiKey fields", raw.contains("apiKey", ignoreCase = true))

        val parsed = FoodDataSyncManager.parseJsonDataset(raw, FoodSourceIds.USDA)
        assertTrue("Expected at least 290 baseline foods, got ${parsed.items.size}", parsed.items.size >= 290)
        assertEquals("Expected zero rejected baseline rows", 0, parsed.rejectedCount)

        val uniqueKeys = parsed.items.map { "${it.source}:${it.externalId}" }.toSet()
        assertEquals("Expected unique (source, externalId) pairs", parsed.items.size, uniqueKeys.size)

        val zeroEnergyNonBeverages = parsed.items.filter { item ->
            item.kcalPer100g <= 0.0 && !item.name.contains("water", ignoreCase = true)
        }
        assertTrue(
            "Found non-water foods with 0 kcal: ${zeroEnergyNonBeverages.take(5).map { it.name }}",
            zeroEnergyNonBeverages.isEmpty(),
        )
    }

    @Test
    fun usdaLiveParser_appliesAtwaterFallbackWhenEnergyMissing() {
        val json = """
            {
              "totalHits": 1,
              "foods": [
                {
                  "fdcId": 2512381,
                  "description": "Rice, white, long grain, unenriched, raw",
                  "dataType": "Foundation",
                  "foodCategory": "Cereal Grains and Pasta",
                  "foodNutrients": [
                    { "nutrientId": 1003, "unitName": "G", "value": 7.04 },
                    { "nutrientId": 1004, "unitName": "G", "value": 1.03 },
                    { "nutrientId": 1005, "unitName": "G", "value": 80.3 },
                    { "nutrientId": 1079, "unitName": "G", "value": 1.3 },
                    { "nutrientId": 1093, "unitName": "MG", "value": 1.0 },
                    { "nutrientId": 1092, "unitName": "MG", "value": 115.0 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = FoodDataSyncManager.parseUsdaSearchJson(json)
        assertTrue(result is com.example.util.UsdaSearchResult.Success)
        val item = (result as com.example.util.UsdaSearchResult.Success).items.single()
        assertEquals(358.6, item.kcalPer100g, 0.2)
    }

    @Test
    fun labTestCatalog_containsComprehensiveUniquePanelsAndSearchMatches() {
        val all = LabTestCatalog.all
        assertTrue("Expected at least 60 lab tests, got ${all.size}", all.size >= 60)

        val uniqueNames = all.map { it.name.lowercase() }.toSet()
        assertEquals("Lab test names must be unique", all.size, uniqueNames.size)

        val panels = all.map { it.panel }.toSet()
        assertTrue(panels.size >= 8)
        assertTrue(all.all { it.primaryUnit.isNotBlank() && it.defaultRefRange.isNotBlank() })

        val hba1cMatches = LabTestCatalog.search("hba1c")
        assertTrue(hba1cMatches.any { it.name.contains("HbA1c", ignoreCase = true) })

        val renalMatches = LabTestCatalog.search("renal")
        assertTrue(renalMatches.size >= 3)

        val potassium = LabTestCatalog.findByName("K+")
        assertNotNull(potassium)
        assertEquals("mmol/L", potassium!!.primaryUnit)
        assertEquals("mg/dL", potassium.altUnit)
    }

    @Test
    fun convertLabValue_handlesCommonClinicalUnitConversions() {
        assertEquals(7.0, ClinicalEngine.convertLabValue("Glucose", 126.0, "mg/dL", "mmol/L"), 0.05)
        assertEquals(126.0, ClinicalEngine.convertLabValue("Glucose", 7.0, "mmol/L", "mg/dL"), 0.6)
        assertEquals(48.0, ClinicalEngine.convertLabValue("HbA1c", 6.5, "%", "mmol/mol"), 1.0)
        assertEquals(88.4, ClinicalEngine.convertLabValue("Creatinine", 1.0, "mg/dL", "µmol/L"), 0.5)
        assertEquals(5.17, ClinicalEngine.convertLabValue("Total Cholesterol", 200.0, "mg/dL", "mmol/L"), 0.05)
        assertEquals(130.0, ClinicalEngine.convertLabValue("Hemoglobin", 13.0, "g/dL", "g/L"), 0.2)
        assertEquals(140.0, ClinicalEngine.convertLabValue("Sodium (Na+)", 140.0, "mEq/L", "mmol/L"), 0.01)
    }
}
