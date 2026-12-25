package com.example

import com.example.data.ClinicalSettings
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.PlanStatus
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.util.EncryptedBackupManager
import com.example.util.ImportedLibraryPayload
import com.example.util.ShareableLibraryPdfCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
class RecipesTemplatesAndPdfTest {

    private fun samplePlan(showMacros: Boolean? = null): DietPlanEntity = if (showMacros == null) {
        DietPlanEntity(
            patientName = "Test Patient",
            opdId = "",
            age = 34,
            sex = "Female",
            activityLevel = "Sedentary",
            heightCm = 162.0,
            weightKg = 64.0,
            waistCm = 78.0,
            bodyFatPct = 28.0,
            physioStatus = "None",
            conditionsCsv = "Diabetes",
            equation = "ICMR-NIN 2020",
            status = PlanStatus.DRAFT,
            targetKcal = 1800,
            targetCarbsG = 220,
            targetProteinG = 80,
            targetFatG = 60,
            targetFibreG = 30,
            sodiumLimitMg = 2000,
            potassiumLimitMg = 3500,
            timestampLabel = "25 Dec · 10:00 AM",
        )
    } else {
        DietPlanEntity(
            patientName = "Test Patient",
            opdId = "",
            age = 34,
            sex = "Female",
            activityLevel = "Sedentary",
            heightCm = 162.0,
            weightKg = 64.0,
            waistCm = 78.0,
            bodyFatPct = 28.0,
            physioStatus = "None",
            conditionsCsv = "Diabetes",
            equation = "ICMR-NIN 2020",
            status = PlanStatus.DRAFT,
            targetKcal = 1800,
            targetCarbsG = 220,
            targetProteinG = 80,
            targetFatG = 60,
            targetFibreG = 30,
            sodiumLimitMg = 2000,
            potassiumLimitMg = 3500,
            showMacrosOnPdf = showMacros,
            timestampLabel = "25 Dec · 10:00 AM",
        )
    }

    @Test
    fun defaultsHideMacrosOnPatientPdf() {
        assertFalse(samplePlan().showMacrosOnPdf)
        assertFalse(ClinicalSettings().showMacrosOnPdfDefault)
    }

    @Test
    fun bundledProteinAtlasCatalogIsValidAndRich() {
        val assetFile = File("src/main/assets/datasets/protein_atlas_recipes.json")
        assertTrue("protein_atlas_recipes.json must exist at ${assetFile.absolutePath}", assetFile.exists())
        val root = JSONObject(assetFile.readText(Charsets.UTF_8))
        val recipes = root.getJSONArray("recipes")
        assertTrue("Expected at least 100 Protein Atlas recipes, found ${recipes.length()}", recipes.length() >= 100)

        var vegCount = 0
        var nonVegCount = 0
        var nonzeroMacroCount = 0
        for (i in 0 until recipes.length()) {
            val r = recipes.getJSONObject(i)
            val cat = r.optString("category")
            if (cat == "Veg" || cat == "Vegan") vegCount++
            if (cat == "Non-Veg") nonVegCount++
            assertTrue("Recipe sourceUrl must be HTTPS", r.optString("sourceUrl").startsWith("https://"))
            if (r.optDouble("kcalPer100g", 0.0) > 0.0) nonzeroMacroCount++
            val tags = r.optJSONArray("tags")
            if (tags != null) {
                for (j in 0 until tags.length()) {
                    assertFalse("Tags must not contain underscores: ${tags.optString(j)}", tags.optString(j).contains("_"))
                }
            }
        }
        assertTrue("Expected Veg/Vegan recipes", vegCount >= 20)
        assertTrue("Expected Non-Veg recipes", nonVegCount >= 50)
        assertTrue("Expected nonzero macros for almost all recipes", nonzeroMacroCount >= 100)
    }

    @Test
    fun shareablePdfCodecRoundTripsRecipeAndTemplateAndRejectsTampering() {
        val minimalPdf = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n"
            .toByteArray(StandardCharsets.ISO_8859_1)

        val recipe = RecipeEntity(
            id = 42L,
            name = "Chicken Avocado Cherry Tomato Bowl",
            category = "Non-Veg",
            portionGrams = 320,
            rawIngredientsSummary = "Chicken 150 g + Avocado 70 g + Cherry Tomato 80 g",
            cookedYieldGrams = 320.0,
            kcalPer100g = 152.0,
            carbsPer100g = 4.2,
            proteinPer100g = 16.5,
            fatPer100g = 7.8,
            fibrePer100g = 2.9,
            sodiumMgPer100g = 180.0,
            potassiumMgPer100g = 410.0,
            preparationNotes = "Halve cherry tomatoes, dice avocado, slice cooked chicken.",
            methodSteps = "Toss with olive oil, onion, and finely chopped green chilli.",
            tagsCsv = "High Protein,Low Carb,Keto",
            source = RecipeSources.CUSTOM,
            servings = 1,
        )
        val ingredients = listOf(
            RecipeIngredientEntity(
                recipeId = 42L,
                foodName = "Chicken breast, cooked",
                source = "USDA",
                externalId = "usda_1",
                grams = 150.0,
                kcalPer100g = 165.0,
                carbsPer100g = 0.0,
                proteinPer100g = 31.0,
                fatPer100g = 3.6,
                fibrePer100g = 0.0,
                sodiumMgPer100g = 74.0,
                potassiumMgPer100g = 256.0,
                measureLabel = "150 g cooked",
            ),
        )

        val encodedRecipePdf = ShareableLibraryPdfCodec.embedPayloadIntoPdfBytes(
            minimalPdf,
            ShareableLibraryPdfCodec.encodeRecipePayload(recipe, ingredients),
        )
        val parsedRecipe = ShareableLibraryPdfCodec.parsePayloadFromPdfBytes(encodedRecipePdf).getOrThrow()
        assertTrue(parsedRecipe is ImportedLibraryPayload.RecipePayload)
        parsedRecipe as ImportedLibraryPayload.RecipePayload
        assertEquals("Chicken Avocado Cherry Tomato Bowl", parsedRecipe.recipe.name)
        assertEquals("Non-Veg", parsedRecipe.recipe.category)
        assertEquals("High Protein,Low Carb,Keto", parsedRecipe.recipe.tagsCsv)
        assertEquals("Halve cherry tomatoes, dice avocado, slice cooked chicken.", parsedRecipe.recipe.preparationNotes)
        assertEquals(1, parsedRecipe.ingredients.size)
        assertEquals("150 g cooked", parsedRecipe.ingredients[0].measureLabel)

        val template = DietTemplateEntity(
            id = 7L,
            name = "Low Carb Keto Clinical",
            conditionTagsCsv = "Diabetes",
            pattern = "Non-Veg",
            targetKcal = 1800,
            carbsPct = 15,
            proteinPct = 35,
            fatPct = 50,
            guardrailSummary = "Na < 2,000 mg · K+ < 3,500 mg",
            sodiumMaxMg = 2000,
            potassiumMaxMg = 3500,
            slotsJson = "Early:150|Breakfast:450|Lunch:600|Evening:150|Dinner:450",
            notes = "Hydrate with 3 L water daily.",
        )
        val encodedTplPdf = ShareableLibraryPdfCodec.embedPayloadIntoPdfBytes(
            minimalPdf,
            ShareableLibraryPdfCodec.encodeTemplatePayload(template),
        )
        val parsedTpl = ShareableLibraryPdfCodec.parsePayloadFromPdfBytes(encodedTplPdf).getOrThrow()
        assertTrue(parsedTpl is ImportedLibraryPayload.TemplatePayload)
        parsedTpl as ImportedLibraryPayload.TemplatePayload
        assertEquals("Low Carb Keto Clinical", parsedTpl.template.name)
        assertEquals("Hydrate with 3 L water daily.", parsedTpl.template.notes)
        assertEquals(1800, parsedTpl.template.targetKcal)

        // Tamper checksum check
        val text = String(encodedTplPdf, StandardCharsets.ISO_8859_1)
        val tampered = text.replace("%SHA256:", "%SHA256:0").toByteArray(StandardCharsets.ISO_8859_1)
        assertTrue(ShareableLibraryPdfCodec.parsePayloadFromPdfBytes(tampered).isFailure)
    }

    @Test
    fun encryptedBackupV4RoundTripsAllNewFields() {
        val settings = ClinicalSettings(
            showMacrosOnPdfDefault = true,
            dietitianName = "Dr. Meera Iyer",
            dietitianDesignation = "Clinical Dietitian, RD",
            dietitianPhone = "+91 9876543210",
            dietitianEmail = "meera@clinic.example",
        )
        val snapshot = EncryptedBackupManager.buildSnapshot(
            foods = emptyList(),
            plans = listOf(samplePlan(showMacros = true).copy(id = 1L)),
            meals = emptyList(),
            labs = emptyList(),
            templates = listOf(
                DietTemplateEntity(
                    id = 2L,
                    name = "Draft Template",
                    conditionTagsCsv = "Diabetes",
                    pattern = "Veg",
                    targetKcal = 1600,
                    carbsPct = 45,
                    proteinPct = 25,
                    fatPct = 30,
                    guardrailSummary = "Na < 2,000 mg · K+ < 3,500 mg",
                    sodiumMaxMg = 2000,
                    potassiumMaxMg = 3500,
                    slotsJson = "Early:100|Breakfast:400|Lunch:500|Evening:150|Dinner:450",
                    isDraft = true,
                    notes = "Watch sodium",
                    source = RecipeSources.IMPORTED,
                ),
            ),
            recipes = listOf(
                RecipeEntity(
                    id = 3L,
                    name = "Draft Recipe",
                    category = "Veg",
                    portionGrams = 200,
                    rawIngredientsSummary = "Olive oil 10 g",
                    cookedYieldGrams = 200.0,
                    kcalPer100g = 120.0,
                    carbsPer100g = 5.0,
                    proteinPer100g = 4.0,
                    fatPer100g = 9.0,
                    fibrePer100g = 1.5,
                    sodiumMgPer100g = 80.0,
                    potassiumMgPer100g = 210.0,
                    isDraft = true,
                    preparationNotes = "Prep herbs",
                    methodSteps = "Grill gently",
                    tagsCsv = "Low Carb,Quick",
                    source = RecipeSources.CUSTOM,
                    servings = 2,
                ),
            ),
            recipeIngredients = listOf(
                RecipeIngredientEntity(
                    id = 4L,
                    recipeId = 3L,
                    foodName = "Olive oil",
                    source = "USDA",
                    grams = 10.0,
                    kcalPer100g = 884.0,
                    carbsPer100g = 0.0,
                    proteinPer100g = 0.0,
                    fatPer100g = 100.0,
                    fibrePer100g = 0.0,
                    sodiumMgPer100g = 2.0,
                    potassiumMgPer100g = 1.0,
                    measureLabel = "1 tbsp",
                ),
            ),
            settings = settings,
        )

        val passphrase = "ClinicStrongPassword!9".toCharArray()
        val encrypted = EncryptedBackupManager.encryptSnapshot(snapshot, passphrase.copyOf()).getOrThrow()
        val restored = EncryptedBackupManager.decryptSnapshot(encrypted, passphrase.copyOf()).getOrThrow()

        assertTrue(restored.showMacrosOnPdfDefault)
        assertEquals("Dr. Meera Iyer", restored.dietitianName)
        assertEquals("Clinical Dietitian, RD", restored.dietitianDesignation)
        assertEquals("+91 9876543210", restored.dietitianPhone)
        assertEquals("meera@clinic.example", restored.dietitianEmail)
        assertTrue(restored.plans.first().showMacrosOnPdf)
        assertTrue(restored.templates.first().isDraft)
        assertEquals("Watch sodium", restored.templates.first().notes)
        assertEquals(RecipeSources.IMPORTED, restored.templates.first().source)
        assertTrue(restored.recipes.first().isDraft)
        assertEquals("Prep herbs", restored.recipes.first().preparationNotes)
        assertEquals("Grill gently", restored.recipes.first().methodSteps)
        assertEquals("Low Carb,Quick", restored.recipes.first().tagsCsv)
        assertEquals(2, restored.recipes.first().servings)
        assertEquals("1 tbsp", restored.recipeIngredients.first().measureLabel)
    }
}
