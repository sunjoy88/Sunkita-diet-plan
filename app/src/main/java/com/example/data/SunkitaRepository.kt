package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.data.db.SunkitaDao
import com.example.data.db.SunkitaDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodSourceEntity
import com.example.data.model.FoodSourceIds
import com.example.data.model.FoodSourceStatus
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.util.AutoEncryptedPersistenceManager
import com.example.util.BackupSnapshot
import com.example.util.EncryptedBackupManager
import com.example.util.FoodDataSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SunkitaRepository(
    private val db: SunkitaDatabase,
    private val settingsStore: SettingsStore,
) {
    private val dao: SunkitaDao = db.sunkitaDao()

    val allFoods: Flow<List<FoodItemEntity>> = dao.observeAllFoods()
    val allFoodSources: Flow<List<FoodSourceEntity>> = dao.observeAllFoodSources()
    val allPlans: Flow<List<DietPlanEntity>> = dao.observeAllPlans()
    val allTemplates: Flow<List<DietTemplateEntity>> = dao.observeAllTemplates()
    val allRecipes: Flow<List<RecipeEntity>> = dao.observeAllRecipes()
    val settings: Flow<ClinicalSettings> = settingsStore.settings

    private data class BundledDatasetSpec(
        val sourceId: String,
        val assetPath: String,
        val displayName: String,
        val defaultVersion: String,
        val attributionUrl: String,
    )

    private val bundledDatasets = listOf(
        BundledDatasetSpec(
            sourceId = FoodSourceIds.IFCT,
            assetPath = "datasets/ifct2017.json",
            displayName = "ICMR-NIN IFCT 2017",
            defaultVersion = "2017.1",
            attributionUrl = "https://github.com/nodef/ifct2017",
        ),
        BundledDatasetSpec(
            sourceId = FoodSourceIds.INDB,
            assetPath = "datasets/indb2024.json",
            displayName = "Anuvaad INDB",
            defaultVersion = "2024.1",
            attributionUrl = "https://www.anuvaad.org.in/",
        ),
        BundledDatasetSpec(
            sourceId = FoodSourceIds.COFID,
            assetPath = "datasets/cofid2021.json",
            displayName = "UK CoFID 2021",
            defaultVersion = "2021.1",
            attributionUrl = "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid",
        ),
        BundledDatasetSpec(
            sourceId = FoodSourceIds.USDA,
            assetPath = "usda_baseline.json",
            displayName = "USDA FoodData Central",
            defaultVersion = "FDC Baseline 2026",
            attributionUrl = "https://fdc.nal.usda.gov/",
        ),
    )

    suspend fun ensureInitialized(context: Context? = null) {
        SunkitaDatabase.ensureInitialized(db)
        if (context != null) {
            maybeRestoreFromAutoEncryptedBackup(context)
            ensureAllBundledDatasetsLoaded(context)
            ensureBundledProteinAtlasRecipesLoaded(context)
        }
    }

    private suspend fun ensureBundledProteinAtlasRecipesLoaded(context: Context) = withContext(Dispatchers.IO) {
        if (dao.getRecipeCountBySource(RecipeSources.PROTEIN_ATLAS) > 0) {
            return@withContext
        }
        runCatching {
            val text = context.assets.open("datasets/protein_atlas_recipes.json").use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            }
            val arr = JSONObject(text).optJSONArray("recipes") ?: JSONArray()
            if (arr.length() == 0) return@withContext
            val now = System.currentTimeMillis()
            db.withTransaction {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isEmpty()) continue
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    val tagsCsv = (0 until tagsArr.length())
                        .mapNotNull { tagsArr.optString(it).trim().ifEmpty { null } }
                        .joinToString(",")
                    val recipeId = dao.insertRecipe(
                        RecipeEntity(
                            name = name,
                            category = o.optString("category", "Non-Veg").ifBlank { "Non-Veg" },
                            portionGrams = o.optInt("portionGrams", 200).coerceAtLeast(1),
                            rawIngredientsSummary = o.optString("rawIngredientsSummary"),
                            cookedYieldGrams = o.optDouble("cookedYieldGrams", 200.0).coerceAtLeast(1.0),
                            kcalPer100g = o.optDouble("kcalPer100g", 0.0).coerceAtLeast(0.0),
                            carbsPer100g = o.optDouble("carbsPer100g", 0.0).coerceAtLeast(0.0),
                            proteinPer100g = o.optDouble("proteinPer100g", 0.0).coerceAtLeast(0.0),
                            fatPer100g = o.optDouble("fatPer100g", 0.0).coerceAtLeast(0.0),
                            fibrePer100g = o.optDouble("fibrePer100g", 0.0).coerceAtLeast(0.0),
                            sodiumMgPer100g = o.optDouble("sodiumMgPer100g", 0.0).coerceAtLeast(0.0),
                            potassiumMgPer100g = o.optDouble("potassiumMgPer100g", 0.0).coerceAtLeast(0.0),
                            isDraft = false,
                            preparationNotes = o.optString("preparationNotes"),
                            methodSteps = o.optString("methodSteps"),
                            imagePath = "",
                            tagsCsv = tagsCsv,
                            source = RecipeSources.PROTEIN_ATLAS,
                            sourceUrl = o.optString("sourceUrl"),
                            servings = o.optInt("servings", 1).coerceIn(1, 24),
                            updatedAtMillis = now - i,
                        ),
                    )
                    val ingArr = o.optJSONArray("ingredients") ?: JSONArray()
                    val ingEntities = (0 until ingArr.length()).mapNotNull { j ->
                        val ing = ingArr.optJSONObject(j) ?: return@mapNotNull null
                        val foodName = ing.optString("foodName").trim()
                        if (foodName.isEmpty()) return@mapNotNull null
                        RecipeIngredientEntity(
                            recipeId = recipeId,
                            foodName = foodName,
                            source = ing.optString("source", "ProteinAtlas").ifBlank { "ProteinAtlas" },
                            externalId = ing.optString("externalId"),
                            grams = ing.optDouble("grams", 0.0).coerceAtLeast(0.0),
                            kcalPer100g = ing.optDouble("kcalPer100g", 0.0).coerceAtLeast(0.0),
                            carbsPer100g = ing.optDouble("carbsPer100g", 0.0).coerceAtLeast(0.0),
                            proteinPer100g = ing.optDouble("proteinPer100g", 0.0).coerceAtLeast(0.0),
                            fatPer100g = ing.optDouble("fatPer100g", 0.0).coerceAtLeast(0.0),
                            fibrePer100g = ing.optDouble("fibrePer100g", 0.0).coerceAtLeast(0.0),
                            sodiumMgPer100g = ing.optDouble("sodiumMgPer100g", 0.0).coerceAtLeast(0.0),
                            potassiumMgPer100g = ing.optDouble("potassiumMgPer100g", 0.0).coerceAtLeast(0.0),
                            measureLabel = ing.optString("measureLabel"),
                        )
                    }
                    if (ingEntities.isNotEmpty()) {
                        dao.insertRecipeIngredients(ingEntities)
                    }
                }
            }
        }
    }

    private suspend fun maybeRestoreFromAutoEncryptedBackup(context: Context) = withContext(Dispatchers.IO) {
        val hasAnyUserData = dao.getPlanCount() > 0 ||
            dao.getAllTemplatesList().isNotEmpty() ||
            dao.getAllRecipesList().isNotEmpty()
        if (hasAnyUserData || !AutoEncryptedPersistenceManager.hasSnapshot(context)) {
            return@withContext
        }
        val restored = AutoEncryptedPersistenceManager.loadEncryptedSnapshot(context).getOrNull() ?: return@withContext
        restoreFromBackup(restored.snapshot)
        settingsStore.setLastSyncLabel(restored.lastSyncLabel)
        settingsStore.setLastBackupLabel(restored.lastBackupLabel)
        settingsStore.setUsdaApiKey(restored.usdaApiKey)
        settingsStore.setCustomDatasetsUrl(restored.customDatasetsUrl)
    }

    private suspend fun ensureAllBundledDatasetsLoaded(context: Context) = withContext(Dispatchers.IO) {
        for (spec in bundledDatasets) {
            val meta = dao.getFoodSource(spec.sourceId)
            val existingCount = dao.getFoodCountBySource(spec.sourceId)
            if (existingCount > 0 || (meta != null && meta.sha256.isNotEmpty())) {
                continue
            }
            runCatching {
                val rawBytes = context.assets.open(spec.assetPath).use { it.readBytes() }
                val sha = FoodDataSyncManager.sha256Hex(rawBytes)
                val text = String(rawBytes, StandardCharsets.UTF_8)
                val version = JSONObject(text).optString("version", spec.defaultVersion).ifBlank { spec.defaultVersion }
                val parsed = FoodDataSyncManager.parseJsonDataset(text, spec.sourceId)
                if (parsed.items.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    db.withTransaction {
                        val batch = parsed.items
                            .distinctBy { it.externalId }
                            .map { it.copy(id = 0, source = spec.sourceId) }
                        dao.insertFoods(batch)
                        val count = dao.getFoodCountBySource(spec.sourceId)
                        dao.upsertFoodSource(
                            FoodSourceEntity(
                                sourceId = spec.sourceId,
                                displayName = spec.displayName,
                                version = version,
                                itemCount = count,
                                lastSyncedAtMillis = now,
                                lastSyncedLabel = "Bundled baseline",
                                sha256 = sha,
                                status = FoodSourceStatus.SYNCED,
                                errorMessage = "",
                                attributionUrl = spec.attributionUrl,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun persistAutoEncryptedBackup(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val currentSettings = settingsStore.settings.first()
            val snapshot = EncryptedBackupManager.buildSnapshot(
                foods = dao.getAllFoodsList(),
                plans = dao.getAllPlansList(),
                meals = dao.getAllMealsList(),
                labs = dao.getAllLabsList(),
                templates = dao.getAllTemplatesList(),
                recipes = dao.getAllRecipesList(),
                recipeIngredients = dao.getAllRecipeIngredientsList(),
                settings = currentSettings,
            )
            AutoEncryptedPersistenceManager.saveEncryptedSnapshot(context, snapshot, currentSettings).getOrThrow()
        }
    }

    suspend fun getPlanById(planId: Long): DietPlanEntity? = dao.getPlanById(planId)
    suspend fun getMealsForPlan(planId: Long): List<MealItemEntity> = dao.getMealsForPlan(planId)
    suspend fun getLabsForPlan(planId: Long): List<LabParameterEntity> = dao.getLabsForPlan(planId)
    suspend fun getRecentPlans(limit: Int): List<DietPlanEntity> = dao.getRecentPlans(limit)
    suspend fun getFoodSource(sourceId: String): FoodSourceEntity? = dao.getFoodSource(sourceId)
    suspend fun getAllFoodSources(): List<FoodSourceEntity> = dao.getAllFoodSourcesList()

    suspend fun upsertFoodItem(item: FoodItemEntity): Long {
        val extId = item.externalId.ifBlank {
            "custom_${item.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}"
        }
        val existing = dao.getFoodBySourceAndExternalId(item.source, extId)
        val id = if (existing != null) {
            dao.insertFood(item.copy(id = existing.id, externalId = extId))
            existing.id
        } else {
            dao.insertFood(item.copy(id = 0, externalId = extId))
        }
        refreshFoodSourceCount(item.source)
        return id
    }

    suspend fun upsertFoodsBatchAtomic(
        sourceId: String,
        items: List<FoodItemEntity>,
        version: String,
        sha256: String,
        replaceExistingSourceRows: Boolean,
    ): Int {
        val now = System.currentTimeMillis()
        val label = SimpleDateFormat("dd MMM · hh:mm a", Locale.getDefault()).format(Date(now))
        var finalCount = 0
        db.withTransaction {
            if (replaceExistingSourceRows) {
                dao.deleteFoodsBySource(sourceId)
            }
            for (item in items) {
                val extId = item.externalId.trim().ifEmpty { continue }
                val existing = if (replaceExistingSourceRows) null else dao.getFoodBySourceAndExternalId(sourceId, extId)
                if (existing != null) {
                    dao.insertFood(item.copy(id = existing.id, source = sourceId, externalId = extId))
                } else {
                    dao.insertFood(item.copy(id = 0, source = sourceId, externalId = extId))
                }
            }
            finalCount = dao.getFoodCountBySource(sourceId)
            val prev = dao.getFoodSource(sourceId)
            dao.upsertFoodSource(
                FoodSourceEntity(
                    sourceId = sourceId,
                    displayName = prev?.displayName ?: defaultDisplayName(sourceId),
                    version = version.ifBlank { prev?.version ?: "Imported" },
                    itemCount = finalCount,
                    lastSyncedAtMillis = now,
                    lastSyncedLabel = label,
                    sha256 = sha256,
                    status = if (finalCount > 0) FoodSourceStatus.SYNCED else FoodSourceStatus.NOT_SYNCED,
                    errorMessage = "",
                    attributionUrl = prev?.attributionUrl ?: defaultAttributionUrl(sourceId),
                ),
            )
        }
        return finalCount
    }

    suspend fun markFoodSourceStatus(
        sourceId: String,
        status: String,
        errorMessage: String = "",
    ) {
        val prev = dao.getFoodSource(sourceId)
        val count = dao.getFoodCountBySource(sourceId)
        dao.upsertFoodSource(
            FoodSourceEntity(
                sourceId = sourceId,
                displayName = prev?.displayName ?: defaultDisplayName(sourceId),
                version = prev?.version ?: "—",
                itemCount = count,
                lastSyncedAtMillis = prev?.lastSyncedAtMillis ?: 0L,
                lastSyncedLabel = prev?.lastSyncedLabel ?: if (sourceId == FoodSourceIds.USDA) "Live API ready" else "Not synced",
                sha256 = prev?.sha256 ?: "",
                status = status,
                errorMessage = errorMessage,
                attributionUrl = prev?.attributionUrl ?: defaultAttributionUrl(sourceId),
            ),
        )
    }

    private suspend fun refreshFoodSourceCount(sourceId: String) {
        val prev = dao.getFoodSource(sourceId) ?: return
        val count = dao.getFoodCountBySource(sourceId)
        val now = System.currentTimeMillis()
        val label = SimpleDateFormat("dd MMM · hh:mm a", Locale.getDefault()).format(Date(now))
        dao.upsertFoodSource(
            prev.copy(
                itemCount = count,
                lastSyncedAtMillis = now,
                lastSyncedLabel = if (sourceId == FoodSourceIds.USDA && count > 0) "Cached · $label" else label,
                status = if (count > 0) FoodSourceStatus.SYNCED else prev.status,
                errorMessage = "",
            ),
        )
    }

    suspend fun saveFullPlan(
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
    ): Long {
        val savedPlanId = db.withTransaction {
            val id = if (plan.id == 0L) {
                dao.insertPlan(plan.copy(createdAtMillis = System.currentTimeMillis()))
            } else {
                dao.updatePlan(plan)
                dao.deleteMealsForPlan(plan.id)
                dao.deleteLabsForPlan(plan.id)
                plan.id
            }
            if (meals.isNotEmpty()) {
                dao.insertMealItems(meals.mapIndexed { index, item -> item.copy(id = 0, planId = id, sortOrder = index) })
            }
            if (labs.isNotEmpty()) {
                dao.insertLabs(labs.map { it.copy(id = 0, planId = id) })
            }
            id
        }
        return savedPlanId
    }

    suspend fun updatePlanStatus(planId: Long, status: String) {
        val existing = dao.getPlanById(planId) ?: return
        dao.updatePlan(existing.copy(status = status))
    }

    suspend fun deletePlan(planId: Long) = dao.deletePlanById(planId)

    suspend fun saveTemplate(template: DietTemplateEntity): Long = dao.insertTemplate(template)

    suspend fun duplicateTemplate(template: DietTemplateEntity): Long {
        val copyName = if (template.name.contains("(Copy)")) template.name else "${template.name} (Copy)"
        return dao.insertTemplate(template.copy(id = 0, name = copyName))
    }

    suspend fun deleteTemplate(id: Long) = dao.deleteTemplateById(id)

    suspend fun getTemplateById(id: Long): DietTemplateEntity? = dao.getTemplateById(id)

    suspend fun saveRecipeWithIngredients(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
    ): Long = db.withTransaction {
        val savedId = if (recipe.id == 0L) {
            dao.insertRecipe(recipe)
        } else {
            dao.updateRecipe(recipe)
            dao.deleteIngredientsForRecipe(recipe.id)
            recipe.id
        }
        if (ingredients.isNotEmpty()) {
            dao.insertRecipeIngredients(ingredients.map { it.copy(id = 0, recipeId = savedId) })
        }
        savedId
    }

    suspend fun getRecipeById(id: Long): RecipeEntity? = dao.getRecipeById(id)

    suspend fun getIngredientsForRecipe(recipeId: Long): List<RecipeIngredientEntity> =
        dao.getIngredientsForRecipe(recipeId)

    suspend fun deleteRecipe(id: Long) = dao.deleteRecipeById(id)

    suspend fun createBackupSnapshot(): BackupSnapshot {
        val currentSettings = settingsStore.settings.first()
        return EncryptedBackupManager.buildSnapshot(
            foods = dao.getAllFoodsList(),
            plans = dao.getAllPlansList(),
            meals = dao.getAllMealsList(),
            labs = dao.getAllLabsList(),
            templates = dao.getAllTemplatesList(),
            recipes = dao.getAllRecipesList(),
            recipeIngredients = dao.getAllRecipeIngredientsList(),
            settings = currentSettings,
        )
    }

    suspend fun restoreFromBackup(snapshot: BackupSnapshot) {
        db.withTransaction {
            dao.clearAllMeals()
            dao.clearAllLabs()
            dao.clearAllPlans()
            dao.clearAllFoods()
            dao.clearAllTemplates()
            dao.clearAllRecipeIngredients()
            dao.clearAllRecipes()

            if (snapshot.foods.isNotEmpty()) {
                dao.insertFoods(snapshot.foods)
            }
            if (snapshot.templates.isNotEmpty()) {
                dao.insertTemplates(snapshot.templates)
            }
            if (snapshot.recipes.isNotEmpty()) {
                dao.insertRecipes(snapshot.recipes)
            }
            if (snapshot.recipeIngredients.isNotEmpty()) {
                dao.insertRecipeIngredients(snapshot.recipeIngredients)
            }
            if (snapshot.plans.isNotEmpty()) {
                snapshot.plans.forEach { dao.insertPlan(it) }
            }
            if (snapshot.meals.isNotEmpty()) {
                dao.insertMealItems(snapshot.meals)
            }
            if (snapshot.labs.isNotEmpty()) {
                dao.insertLabs(snapshot.labs)
            }
        }
        SunkitaDatabase.ensureInitialized(db)
        settingsStore.setDefaultEquation(snapshot.defaultEquation)
        settingsStore.setHideLabs(snapshot.hideLabsOnPdf)
        settingsStore.setAutoSync(snapshot.autoSyncOnWifi)
        settingsStore.setThemeMode(snapshot.themeMode)
        settingsStore.setUseDynamicColor(snapshot.useDynamicColor)
        settingsStore.setMeasurementSystem(snapshot.measurementSystem)
        settingsStore.setBiometricLockEnabled(snapshot.biometricLockEnabled)
        settingsStore.setShowMacrosOnPdfDefault(snapshot.showMacrosOnPdfDefault)
        settingsStore.setDietitianProfile(
            name = snapshot.dietitianName,
            designation = snapshot.dietitianDesignation,
            phone = snapshot.dietitianPhone,
            email = snapshot.dietitianEmail,
        )
    }

    suspend fun setAutoSync(enabled: Boolean) = settingsStore.setAutoSync(enabled)
    suspend fun setHideLabs(enabled: Boolean) = settingsStore.setHideLabs(enabled)
    suspend fun setDefaultEquation(equation: String) = settingsStore.setDefaultEquation(equation)
    suspend fun setLastSyncLabel(label: String) = settingsStore.setLastSyncLabel(label)
    suspend fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)
    suspend fun setUseDynamicColor(enabled: Boolean) = settingsStore.setUseDynamicColor(enabled)
    suspend fun setBiometricLockEnabled(enabled: Boolean) = settingsStore.setBiometricLockEnabled(enabled)
    suspend fun setLastBackupLabel(label: String) = settingsStore.setLastBackupLabel(label)
    suspend fun setUsdaApiKey(apiKey: String) = settingsStore.setUsdaApiKey(apiKey)
    suspend fun setCustomDatasetsUrl(url: String) = settingsStore.setCustomDatasetsUrl(url)
    suspend fun setMeasurementSystem(system: MeasurementSystem) = settingsStore.setMeasurementSystem(system)
    suspend fun setShowMacrosOnPdfDefault(enabled: Boolean) = settingsStore.setShowMacrosOnPdfDefault(enabled)
    suspend fun setDietitianProfile(name: String, designation: String, phone: String, email: String) =
        settingsStore.setDietitianProfile(name, designation, phone, email)

    private fun defaultDisplayName(sourceId: String): String = when (sourceId) {
        FoodSourceIds.IFCT -> "ICMR-NIN IFCT 2017"
        FoodSourceIds.INDB -> "Anuvaad INDB"
        FoodSourceIds.USDA -> "USDA FoodData Central"
        FoodSourceIds.COFID -> "UK CoFID 2021"
        else -> sourceId
    }

    private fun defaultAttributionUrl(sourceId: String): String = when (sourceId) {
        FoodSourceIds.IFCT -> "https://ifct2017.github.io/"
        FoodSourceIds.INDB -> "https://www.anuvaad.org.in/"
        FoodSourceIds.USDA -> "https://fdc.nal.usda.gov/"
        FoodSourceIds.COFID -> "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid"
        else -> ""
    }
}
