package com.example

import com.example.data.model.FoodSourceIds
import com.example.data.model.FoodState
import com.example.util.FoodDataSyncManager
import com.example.util.UsdaSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FoodDataSyncManagerTest {

    @Test
    fun parseJsonDataset_validatesRowsAndRejectsBadOrDuplicateEntries() {
        val raw = """
            {
              "items": [
                {
                  "externalId": "A001",
                  "name": "Rice, raw, milled",
                  "aliases": "chawal arisi",
                  "source": "IFCT 2017",
                  "state": "RAW",
                  "kcalPer100g": 356.4,
                  "carbsPer100g": 78.2,
                  "proteinPer100g": 7.9,
                  "fatPer100g": 0.5,
                  "fibrePer100g": 2.8,
                  "sodiumMgPer100g": 3.0,
                  "potassiumMgPer100g": 88.0
                },
                {
                  "externalId": "A001",
                  "name": "Duplicate ID Row",
                  "kcalPer100g": 100
                },
                {
                  "externalId": "BAD1",
                  "name": "Impossible Energy Food",
                  "kcalPer100g": 5000
                },
                {
                  "externalId": "NO_NAME"
                }
              ]
            }
        """.trimIndent()

        val result = FoodDataSyncManager.parseJsonDataset(raw, FoodSourceIds.IFCT)
        assertEquals(1, result.items.size)
        assertEquals(3, result.rejectedCount)
        assertEquals("A001", result.items.first().externalId)
        assertEquals(FoodSourceIds.IFCT, result.items.first().source)
        assertEquals(FoodState.RAW, result.items.first().state)
        assertEquals(356.4, result.items.first().kcalPer100g, 0.01)
    }

    @Test
    fun parseCsvDataset_handlesBomQuotedCommasAndTraceTokens() {
        val csv = "\uFEFF" + """
            food_code,food_name,energy_kcal,carb_g,protein_g,fat_g,fibre_g,sodium_mg,potassium_mg
            IND01,"Dal, tadka (cooked)",124.5,16.2,6.4,3.8,4.1,290,"1,012"
            IND02,"Roti, whole wheat",297,52,9.8,Tr,7.5,N,210
            IND03,"Bad row",-10,5,5,5,1,1,1
        """.trimIndent()

        val result = FoodDataSyncManager.parseCsvDataset(csv, FoodSourceIds.INDB)
        assertEquals(2, result.items.size)
        assertEquals(1, result.rejectedCount)

        val dal = result.items[0]
        assertEquals("Dal, tadka (cooked)", dal.name)
        assertEquals(FoodSourceIds.INDB, dal.source)
        assertEquals(FoodState.COOKED, dal.state)
        assertEquals(1012.0, dal.potassiumMgPer100g, 0.01)

        val roti = result.items[1]
        assertEquals(0.0, roti.fatPer100g, 0.01)
        assertEquals(0.0, roti.sodiumMgPer100g, 0.01)
    }

    @Test
    fun parseUsdaSearchJson_convertsKjToKcalAndGramsToMg() {
        val usdaJson = """
            {
              "totalHits": 1,
              "foods": [
                {
                  "fdcId": 170457,
                  "description": "Spinach, raw",
                  "dataType": "SR Legacy",
                  "foodCategory": "Vegetables",
                  "foodNutrients": [
                    { "nutrientId": 1008, "unitName": "kJ", "value": 96.232 },
                    { "nutrientId": 1003, "unitName": "G", "value": 2.86 },
                    { "nutrientId": 1004, "unitName": "G", "value": 0.39 },
                    { "nutrientId": 1005, "unitName": "G", "value": 3.63 },
                    { "nutrientId": 1079, "unitName": "G", "value": 2.2 },
                    { "nutrientId": 1093, "unitName": "G", "value": 0.079 },
                    { "nutrientId": 1092, "unitName": "MG", "value": 558 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val res = FoodDataSyncManager.parseUsdaSearchJson(usdaJson)
        assertTrue(res is UsdaSearchResult.Success)
        val ok = res as UsdaSearchResult.Success
        assertEquals(1, ok.items.size)
        val item = ok.items.first()
        assertEquals("fdc_170457", item.externalId)
        assertEquals(FoodSourceIds.USDA, item.source)
        assertEquals(FoodState.RAW, item.state)
        assertEquals(23.0, item.kcalPer100g, 0.1)
        assertEquals(79.0, item.sodiumMgPer100g, 0.1)
        assertEquals(558.0, item.potassiumMgPer100g, 0.1)
    }

    @Test
    fun sha256HexAndInferFoodState_matchExpectedValues() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            FoodDataSyncManager.sha256Hex("hello".toByteArray(Charsets.UTF_8)),
        )
        assertEquals(FoodState.RAW, FoodDataSyncManager.inferFoodState("Wheat flour, whole grain"))
        assertEquals(FoodState.COOKED, FoodDataSyncManager.inferFoodState("Moong dal, boiled"))
        assertEquals(FoodState.RAW, FoodDataSyncManager.inferFoodState("Spinach, raw"))
    }
}
