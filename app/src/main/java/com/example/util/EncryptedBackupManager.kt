package com.example.util

import android.os.Build
import android.util.Base64
import com.example.data.ClinicalSettings
import com.example.data.MeasurementSystem
import com.example.data.ThemeMode
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSnapshot(
    val exportedAt: String,
    val foods: List<FoodItemEntity>,
    val plans: List<DietPlanEntity>,
    val meals: List<MealItemEntity>,
    val labs: List<LabParameterEntity>,
    val templates: List<DietTemplateEntity>,
    val recipes: List<RecipeEntity>,
    val recipeIngredients: List<RecipeIngredientEntity> = emptyList(),
    val defaultEquation: String,
    val hideLabsOnPdf: Boolean,
    val autoSyncOnWifi: Boolean,
    val themeMode: ThemeMode,
    val useDynamicColor: Boolean,
    val measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
    val biometricLockEnabled: Boolean = false,
    val showMacrosOnPdfDefault: Boolean = false,
    val dietitianName: String = "",
    val dietitianDesignation: String = "",
    val dietitianPhone: String = "",
    val dietitianEmail: String = "",
) {
    val summaryLabel: String
        get() = "${plans.size} plans · ${templates.size} templates · ${recipes.size} recipes · ${foods.size} foods"
}

object EncryptedBackupManager {
    private const val FORMAT_VERSION = 4
    private const val KDF_ITERATIONS = 120_000
    private const val MIN_ITERATIONS = 50_000
    private const val MAX_ITERATIONS = 600_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MAX_BACKUP_BYTES = 25 * 1024 * 1024 // 25 MB defensive limit
    private const val MAX_ENTITY_COUNT = 50_000

    private val ALLOWED_KDFS = setOf("PBKDF2WithHmacSHA256", "PBKDF2WithHmacSHA1")
    private val secureRandom = SecureRandom()

    const val MIN_PASSPHRASE_LENGTH = 8

    fun encryptSnapshot(snapshot: BackupSnapshot, passphrase: CharArray): Result<String> = runCatching {
        require(passphrase.size >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        val kdfAlg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA256"
        } else {
            "PBKDF2WithHmacSHA1"
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val plaintext = encodeSnapshot(snapshot).toString().toByteArray(StandardCharsets.UTF_8)

        val keyBytes = deriveKey(passphrase, salt, KDF_ITERATIONS, kdfAlg)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plaintext)

            val envelope = JSONObject().apply {
                put("app", "Sunkita")
                put("formatVersion", FORMAT_VERSION)
                put("exportedAt", snapshot.exportedAt)
                put("kdf", JSONObject().apply {
                    put("alg", kdfAlg)
                    put("iterations", KDF_ITERATIONS)
                    put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                })
                put("cipher", "AES/GCM/NoPadding")
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            }
            envelope.toString(2)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            Arrays.fill(plaintext, 0.toByte())
        }
    }

    fun decryptSnapshot(rawEnvelope: String, passphrase: CharArray): Result<BackupSnapshot> = runCatching {
        val rawBytes = rawEnvelope.toByteArray(StandardCharsets.UTF_8)
        require(rawBytes.size <= MAX_BACKUP_BYTES) { "Backup file exceeds supported size limit." }
        require(passphrase.isNotEmpty()) { "Enter the backup passphrase." }

        val envelope = JSONObject(rawEnvelope)
        val version = envelope.optInt("formatVersion", -1)
        require(version in 1..FORMAT_VERSION) { "Unsupported backup format version." }

        val cipherName = envelope.optString("cipher")
        require(cipherName == "AES/GCM/NoPadding") { "Unsupported backup cipher." }

        val kdf = envelope.getJSONObject("kdf")
        val kdfAlg = kdf.getString("alg")
        require(kdfAlg in ALLOWED_KDFS) { "Unsupported key derivation algorithm." }
        val iterations = kdf.getInt("iterations")
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Invalid backup key derivation settings." }

        val salt = Base64.decode(kdf.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES && ciphertext.isNotEmpty()) {
            "Corrupted backup metadata."
        }

        val keyBytes = deriveKey(passphrase, salt, iterations, kdfAlg)
        var plaintext: ByteArray? = null
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            plaintext = try {
                cipher.doFinal(ciphertext)
            } catch (_: Exception) {
                throw IllegalArgumentException("Incorrect passphrase or tampered backup file.")
            }
            val payloadJson = JSONObject(String(plaintext, StandardCharsets.UTF_8))
            decodeAndValidateSnapshot(payloadJson)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            plaintext?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int, alg: String): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(alg).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun buildSnapshot(
        foods: List<FoodItemEntity>,
        plans: List<DietPlanEntity>,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
        templates: List<DietTemplateEntity>,
        recipes: List<RecipeEntity>,
        recipeIngredients: List<RecipeIngredientEntity>,
        settings: ClinicalSettings,
    ): BackupSnapshot {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        return BackupSnapshot(
            exportedAt = iso,
            foods = foods,
            plans = plans,
            meals = meals,
            labs = labs,
            templates = templates,
            recipes = recipes,
            recipeIngredients = recipeIngredients,
            defaultEquation = settings.defaultEquation,
            hideLabsOnPdf = settings.hideLabsOnPdf,
            autoSyncOnWifi = settings.autoSyncOnWifi,
            themeMode = settings.themeMode,
            useDynamicColor = settings.useDynamicColor,
            measurementSystem = settings.measurementSystem,
            biometricLockEnabled = settings.biometricLockEnabled,
            showMacrosOnPdfDefault = settings.showMacrosOnPdfDefault,
            dietitianName = settings.dietitianName,
            dietitianDesignation = settings.dietitianDesignation,
            dietitianPhone = settings.dietitianPhone,
            dietitianEmail = settings.dietitianEmail,
        )
    }

    internal fun encodeSnapshot(s: BackupSnapshot): JSONObject = JSONObject().apply {
        put("exportedAt", s.exportedAt)
        put("settings", JSONObject().apply {
            put("defaultEquation", s.defaultEquation)
            put("hideLabsOnPdf", s.hideLabsOnPdf)
            put("autoSyncOnWifi", s.autoSyncOnWifi)
            put("themeMode", s.themeMode.name)
            put("useDynamicColor", s.useDynamicColor)
            put("measurementSystem", s.measurementSystem.name)
            put("biometricLockEnabled", s.biometricLockEnabled)
            put("showMacrosOnPdfDefault", s.showMacrosOnPdfDefault)
            put("dietitianName", s.dietitianName)
            put("dietitianDesignation", s.dietitianDesignation)
            put("dietitianPhone", s.dietitianPhone)
            put("dietitianEmail", s.dietitianEmail)
        })
        put("foods", JSONArray().apply {
            s.foods.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id); put("externalId", f.externalId)
                    put("name", f.name); put("aliases", f.aliases)
                    put("source", f.source); put("state", f.state)
                    put("kcalPer100g", f.kcalPer100g); put("carbsPer100g", f.carbsPer100g)
                    put("proteinPer100g", f.proteinPer100g); put("fatPer100g", f.fatPer100g)
                    put("fibrePer100g", f.fibrePer100g); put("sodiumMgPer100g", f.sodiumMgPer100g)
                    put("potassiumMgPer100g", f.potassiumMgPer100g)
                    put("defaultMeasureLabel", f.defaultMeasureLabel)
                    put("defaultMeasureGrams", f.defaultMeasureGrams)
                })
            }
        })
        put("plans", JSONArray().apply {
            s.plans.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("patientName", p.patientName); put("opdId", p.opdId)
                    put("age", p.age); put("sex", p.sex); put("activityLevel", p.activityLevel)
                    put("heightCm", p.heightCm); put("weightKg", p.weightKg)
                    put("waistCm", p.waistCm); put("bodyFatPct", p.bodyFatPct)
                    put("physioStatus", p.physioStatus); put("conditionsCsv", p.conditionsCsv)
                    put("equation", p.equation); put("status", p.status)
                    put("targetKcal", p.targetKcal); put("targetCarbsG", p.targetCarbsG)
                    put("targetProteinG", p.targetProteinG); put("targetFatG", p.targetFatG)
                    put("targetFibreG", p.targetFibreG); put("sodiumLimitMg", p.sodiumLimitMg)
                    put("potassiumLimitMg", p.potassiumLimitMg)
                    put("hideLabsOnPdf", p.hideLabsOnPdf); put("passwordProtectPdf", p.passwordProtectPdf)
                    put("timestampLabel", p.timestampLabel); put("createdAtMillis", p.createdAtMillis)
                    put("versionTag", p.versionTag)
                    put("totalDays", p.totalDays)
                    put("activeDay", p.activeDay)
                    put("activeSlot", p.activeSlot)
                    put("activeTab", p.activeTab)
                    put("activePatientStep", p.activePatientStep)
                    put("recommendedOil", p.recommendedOil)
                    put("recommendedWater", p.recommendedWater)
                    put("nutritionistAdvice", p.nutritionistAdvice)
                    put("showMacrosOnPdf", p.showMacrosOnPdf)
                })
            }
        })
        put("meals", JSONArray().apply {
            s.meals.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id); put("planId", m.planId); put("slotName", m.slotName)
                    put("foodName", m.foodName); put("source", m.source); put("state", m.state)
                    put("grams", m.grams); put("measureLabel", m.measureLabel)
                    put("kcal", m.kcal); put("carbsG", m.carbsG); put("proteinG", m.proteinG)
                    put("fatG", m.fatG); put("fibreG", m.fibreG)
                    put("sodiumMg", m.sodiumMg); put("potassiumMg", m.potassiumMg)
                    put("sortOrder", m.sortOrder); put("dayNumber", m.dayNumber)
                })
            }
        })
        put("labs", JSONArray().apply {
            s.labs.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("planId", l.planId); put("name", l.name)
                    put("refRange", l.refRange); put("value", l.value)
                    put("unit", l.unit); put("altUnit", l.altUnit); put("flag", l.flag)
                })
            }
        })
        put("templates", JSONArray().apply {
            s.templates.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name)
                    put("conditionTagsCsv", t.conditionTagsCsv); put("pattern", t.pattern)
                    put("targetKcal", t.targetKcal); put("carbsPct", t.carbsPct)
                    put("proteinPct", t.proteinPct); put("fatPct", t.fatPct)
                    put("guardrailSummary", t.guardrailSummary)
                    put("sodiumMaxMg", t.sodiumMaxMg); put("potassiumMaxMg", t.potassiumMaxMg)
                    put("slotsJson", t.slotsJson)
                    put("isDraft", t.isDraft); put("notes", t.notes)
                    put("source", t.source); put("updatedAtMillis", t.updatedAtMillis)
                })
            }
        })
        put("recipes", JSONArray().apply {
            s.recipes.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("name", r.name); put("category", r.category)
                    put("portionGrams", r.portionGrams)
                    put("rawIngredientsSummary", r.rawIngredientsSummary)
                    put("cookedYieldGrams", r.cookedYieldGrams)
                    put("kcalPer100g", r.kcalPer100g); put("carbsPer100g", r.carbsPer100g)
                    put("proteinPer100g", r.proteinPer100g); put("fatPer100g", r.fatPer100g)
                    put("fibrePer100g", r.fibrePer100g)
                    put("sodiumMgPer100g", r.sodiumMgPer100g)
                    put("potassiumMgPer100g", r.potassiumMgPer100g)
                    put("isDraft", r.isDraft)
                    put("preparationNotes", r.preparationNotes)
                    put("methodSteps", r.methodSteps)
                    put("imagePath", r.imagePath)
                    put("tagsCsv", r.tagsCsv)
                    put("source", r.source)
                    put("sourceUrl", r.sourceUrl)
                    put("servings", r.servings)
                    put("updatedAtMillis", r.updatedAtMillis)
                })
            }
        })
        put("recipeIngredients", JSONArray().apply {
            s.recipeIngredients.forEach { ri ->
                put(JSONObject().apply {
                    put("id", ri.id); put("recipeId", ri.recipeId)
                    put("foodName", ri.foodName); put("source", ri.source)
                    put("externalId", ri.externalId); put("grams", ri.grams)
                    put("kcalPer100g", ri.kcalPer100g); put("carbsPer100g", ri.carbsPer100g)
                    put("proteinPer100g", ri.proteinPer100g); put("fatPer100g", ri.fatPer100g)
                    put("fibrePer100g", ri.fibrePer100g)
                    put("sodiumMgPer100g", ri.sodiumMgPer100g)
                    put("potassiumMgPer100g", ri.potassiumMgPer100g)
                    put("measureLabel", ri.measureLabel)
                })
            }
        })
    }

    internal fun decodeAndValidateSnapshot(obj: JSONObject): BackupSnapshot {
        val foodsArr = obj.getJSONArray("foods")
        val plansArr = obj.getJSONArray("plans")
        val mealsArr = obj.getJSONArray("meals")
        val labsArr = obj.getJSONArray("labs")
        val templatesArr = obj.getJSONArray("templates")
        val recipesArr = obj.getJSONArray("recipes")
        val recipeIngredientsArr = obj.optJSONArray("recipeIngredients") ?: JSONArray()

        listOf(foodsArr, plansArr, mealsArr, labsArr, templatesArr, recipesArr, recipeIngredientsArr).forEach { arr ->
            require(arr.length() <= MAX_ENTITY_COUNT) { "Backup record count exceeds limit." }
        }

        val foods = (0 until foodsArr.length()).map { i ->
            val f = foodsArr.getJSONObject(i)
            val id = f.optLong("id", 0L).coerceAtLeast(0L)
            val name = f.getString("name").trim()
            require(name.isNotEmpty()) { "Invalid food entry in backup." }
            val extId = f.optString("externalId").trim().ifEmpty { "legacy_${id}_$i" }
            FoodItemEntity(
                id = id,
                externalId = extId,
                name = name,
                aliases = f.optString("aliases"),
                source = f.optString("source", "IFCT"),
                state = f.optString("state", "RAW"),
                kcalPer100g = f.getDouble("kcalPer100g").requireFiniteNonNegative("food kcal"),
                carbsPer100g = f.getDouble("carbsPer100g").requireFiniteNonNegative("food carbs"),
                proteinPer100g = f.getDouble("proteinPer100g").requireFiniteNonNegative("food protein"),
                fatPer100g = f.getDouble("fatPer100g").requireFiniteNonNegative("food fat"),
                fibrePer100g = f.getDouble("fibrePer100g").requireFiniteNonNegative("food fibre"),
                sodiumMgPer100g = f.getDouble("sodiumMgPer100g").requireFiniteNonNegative("food sodium"),
                potassiumMgPer100g = f.getDouble("potassiumMgPer100g").requireFiniteNonNegative("food potassium"),
                defaultMeasureLabel = f.optString("defaultMeasureLabel", "100 g"),
                defaultMeasureGrams = f.optDouble("defaultMeasureGrams", 100.0).coerceAtLeast(1.0),
            )
        }

        val plans = (0 until plansArr.length()).map { i ->
            val p = plansArr.getJSONObject(i)
            val id = p.getLong("id")
            require(id > 0L) { "Invalid plan identifier in backup." }
            DietPlanEntity(
                id = id,
                patientName = p.optString("patientName").trim(),
                opdId = p.optString("opdId", "").trim(),
                age = p.optInt("age", 0).coerceIn(0, 130),
                sex = p.optString("sex", "Male"),
                activityLevel = p.optString("activityLevel", "Sedentary"),
                heightCm = p.optDouble("heightCm", 0.0).requireFiniteNonNegative("height").coerceIn(0.0, 260.0),
                weightKg = p.optDouble("weightKg", 0.0).requireFiniteNonNegative("weight").coerceIn(0.0, 400.0),
                waistCm = p.optDouble("waistCm", 0.0).requireFiniteNonNegative("waist"),
                bodyFatPct = p.optDouble("bodyFatPct", 0.0).requireFiniteNonNegative("bodyFat").coerceIn(0.0, 80.0),
                physioStatus = p.optString("physioStatus", "None"),
                conditionsCsv = p.optString("conditionsCsv"),
                equation = p.optString("equation", "ICMR-NIN 2020"),
                status = p.optString("status", "Draft"),
                targetKcal = p.optInt("targetKcal", 0).coerceIn(0, 10000),
                targetCarbsG = p.optInt("targetCarbsG", 0).coerceIn(0, 2000),
                targetProteinG = p.optInt("targetProteinG", 0).coerceIn(0, 1000),
                targetFatG = p.optInt("targetFatG", 0).coerceIn(0, 1000),
                targetFibreG = p.optInt("targetFibreG", 0).coerceIn(0, 300),
                sodiumLimitMg = p.optInt("sodiumLimitMg", 2000).coerceIn(0, 20000),
                potassiumLimitMg = p.optInt("potassiumLimitMg", 3500).coerceIn(0, 20000),
                hideLabsOnPdf = p.optBoolean("hideLabsOnPdf", true),
                passwordProtectPdf = p.optBoolean("passwordProtectPdf", false),
                timestampLabel = p.optString("timestampLabel", "Restored"),
                createdAtMillis = p.optLong("createdAtMillis", System.currentTimeMillis()),
                versionTag = p.optString("versionTag", "v1.0"),
                totalDays = p.optInt("totalDays", 1).coerceIn(1, 7),
                activeDay = p.optInt("activeDay", 1).coerceIn(1, 7),
                activeSlot = p.optString("activeSlot", "Early").ifBlank { "Early" },
                activeTab = p.optString("activeTab", "DETAILS").ifBlank { "DETAILS" },
                activePatientStep = p.optInt("activePatientStep", 1).coerceIn(1, 3),
                recommendedOil = p.optString("recommendedOil", ""),
                recommendedWater = p.optString("recommendedWater", ""),
                nutritionistAdvice = p.optString("nutritionistAdvice", ""),
                showMacrosOnPdf = p.optBoolean("showMacrosOnPdf", false),
            )
        }
        val validPlanIds = plans.map { it.id }.toSet()

        val meals = (0 until mealsArr.length()).mapNotNull { i ->
            val m = mealsArr.getJSONObject(i)
            val planId = m.getLong("planId")
            if (planId !in validPlanIds) return@mapNotNull null
            MealItemEntity(
                id = m.optLong("id", 0L).coerceAtLeast(0L),
                planId = planId,
                slotName = m.optString("slotName", "Early"),
                foodName = m.getString("foodName"),
                source = m.optString("source", "IFCT"),
                state = m.optString("state", "COOKED"),
                grams = m.getDouble("grams").requireFiniteNonNegative("meal grams"),
                measureLabel = m.optString("measureLabel", ""),
                kcal = m.getDouble("kcal").requireFiniteNonNegative("meal kcal"),
                carbsG = m.getDouble("carbsG").requireFiniteNonNegative("meal carbs"),
                proteinG = m.getDouble("proteinG").requireFiniteNonNegative("meal protein"),
                fatG = m.getDouble("fatG").requireFiniteNonNegative("meal fat"),
                fibreG = m.getDouble("fibreG").requireFiniteNonNegative("meal fibre"),
                sodiumMg = m.getDouble("sodiumMg").requireFiniteNonNegative("meal sodium"),
                potassiumMg = m.getDouble("potassiumMg").requireFiniteNonNegative("meal potassium"),
                sortOrder = m.optInt("sortOrder", i),
                dayNumber = m.optInt("dayNumber", 1).coerceIn(1, 7),
            )
        }

        val labs = (0 until labsArr.length()).mapNotNull { i ->
            val l = labsArr.getJSONObject(i)
            val planId = l.getLong("planId")
            if (planId !in validPlanIds) return@mapNotNull null
            LabParameterEntity(
                id = l.optLong("id", 0L).coerceAtLeast(0L),
                planId = planId,
                name = l.getString("name"),
                refRange = l.optString("refRange", ""),
                value = l.getDouble("value").requireFiniteNonNegative("lab value"),
                unit = l.optString("unit", ""),
                altUnit = l.optString("altUnit", ""),
                flag = l.optString("flag", "Normal"),
            )
        }

        val templates = (0 until templatesArr.length()).map { i ->
            val t = templatesArr.getJSONObject(i)
            DietTemplateEntity(
                id = t.optLong("id", 0L).coerceAtLeast(0L),
                name = t.getString("name"),
                conditionTagsCsv = t.optString("conditionTagsCsv"),
                pattern = t.optString("pattern", "Veg"),
                targetKcal = t.optInt("targetKcal", 1800).coerceIn(0, 10000),
                carbsPct = t.optInt("carbsPct", 50).coerceIn(0, 100),
                proteinPct = t.optInt("proteinPct", 20).coerceIn(0, 100),
                fatPct = t.optInt("fatPct", 30).coerceIn(0, 100),
                guardrailSummary = t.optString("guardrailSummary"),
                sodiumMaxMg = t.optInt("sodiumMaxMg", 2000).coerceIn(0, 20000),
                potassiumMaxMg = t.optInt("potassiumMaxMg", 3500).coerceIn(0, 20000),
                slotsJson = t.optString("slotsJson"),
                isDraft = t.optBoolean("isDraft", false),
                notes = t.optString("notes", ""),
                source = t.optString("source", "CUSTOM").ifBlank { "CUSTOM" },
                updatedAtMillis = t.optLong("updatedAtMillis", 0L),
            )
        }

        val recipes = (0 until recipesArr.length()).map { i ->
            val r = recipesArr.getJSONObject(i)
            RecipeEntity(
                id = r.optLong("id", 0L).coerceAtLeast(0L),
                name = r.getString("name"),
                category = r.optString("category", "Veg"),
                portionGrams = r.optInt("portionGrams", 150).coerceAtLeast(1),
                rawIngredientsSummary = r.optString("rawIngredientsSummary"),
                cookedYieldGrams = r.optDouble("cookedYieldGrams", 150.0).requireFiniteNonNegative("recipe yield"),
                kcalPer100g = r.optDouble("kcalPer100g", 0.0).requireFiniteNonNegative("recipe kcal"),
                carbsPer100g = r.optDouble("carbsPer100g", 0.0).requireFiniteNonNegative("recipe carbs"),
                proteinPer100g = r.optDouble("proteinPer100g", 0.0).requireFiniteNonNegative("recipe protein"),
                fatPer100g = r.optDouble("fatPer100g", 0.0).requireFiniteNonNegative("recipe fat"),
                fibrePer100g = r.optDouble("fibrePer100g", 0.0).requireFiniteNonNegative("recipe fibre"),
                sodiumMgPer100g = r.optDouble("sodiumMgPer100g", 0.0).requireFiniteNonNegative("recipe sodium"),
                potassiumMgPer100g = r.optDouble("potassiumMgPer100g", 0.0).requireFiniteNonNegative("recipe potassium"),
                isDraft = r.optBoolean("isDraft", false),
                preparationNotes = r.optString("preparationNotes", ""),
                methodSteps = r.optString("methodSteps", ""),
                imagePath = r.optString("imagePath", ""),
                tagsCsv = r.optString("tagsCsv", ""),
                source = r.optString("source", "CUSTOM").ifBlank { "CUSTOM" },
                sourceUrl = r.optString("sourceUrl", ""),
                servings = r.optInt("servings", 1).coerceIn(1, 24),
                updatedAtMillis = r.optLong("updatedAtMillis", 0L),
            )
        }
        val validRecipeIds = recipes.map { it.id }.toSet()

        val recipeIngredients = (0 until recipeIngredientsArr.length()).mapNotNull { i ->
            val ri = recipeIngredientsArr.getJSONObject(i)
            val recipeId = ri.optLong("recipeId", -1L)
            if (recipeId !in validRecipeIds) return@mapNotNull null
            RecipeIngredientEntity(
                id = ri.optLong("id", 0L).coerceAtLeast(0L),
                recipeId = recipeId,
                foodName = ri.getString("foodName"),
                source = ri.optString("source", "IFCT"),
                externalId = ri.optString("externalId"),
                grams = ri.getDouble("grams").requireFiniteNonNegative("ingredient grams"),
                kcalPer100g = ri.getDouble("kcalPer100g").requireFiniteNonNegative("ingredient kcal"),
                carbsPer100g = ri.getDouble("carbsPer100g").requireFiniteNonNegative("ingredient carbs"),
                proteinPer100g = ri.getDouble("proteinPer100g").requireFiniteNonNegative("ingredient protein"),
                fatPer100g = ri.getDouble("fatPer100g").requireFiniteNonNegative("ingredient fat"),
                fibrePer100g = ri.getDouble("fibrePer100g").requireFiniteNonNegative("ingredient fibre"),
                sodiumMgPer100g = ri.getDouble("sodiumMgPer100g").requireFiniteNonNegative("ingredient sodium"),
                potassiumMgPer100g = ri.getDouble("potassiumMgPer100g").requireFiniteNonNegative("ingredient potassium"),
                measureLabel = ri.optString("measureLabel", ""),
            )
        }

        val sObj = obj.optJSONObject("settings")
        val rawTheme = sObj?.optString("themeMode") ?: ThemeMode.LIGHT.name
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.LIGHT
        val rawUnit = sObj?.optString("measurementSystem") ?: MeasurementSystem.METRIC.name
        val measurement = MeasurementSystem.entries.firstOrNull { it.name == rawUnit } ?: MeasurementSystem.METRIC

        return BackupSnapshot(
            exportedAt = obj.optString("exportedAt", "Unknown"),
            foods = foods,
            plans = plans,
            meals = meals,
            labs = labs,
            templates = templates,
            recipes = recipes,
            recipeIngredients = recipeIngredients,
            defaultEquation = sObj?.optString("defaultEquation", "ICMR-NIN 2020") ?: "ICMR-NIN 2020",
            hideLabsOnPdf = sObj?.optBoolean("hideLabsOnPdf", true) ?: true,
            autoSyncOnWifi = sObj?.optBoolean("autoSyncOnWifi", true) ?: true,
            themeMode = theme,
            useDynamicColor = sObj?.optBoolean("useDynamicColor", false) ?: false,
            measurementSystem = measurement,
            biometricLockEnabled = sObj?.optBoolean("biometricLockEnabled", false) ?: false,
            showMacrosOnPdfDefault = sObj?.optBoolean("showMacrosOnPdfDefault", false) ?: false,
            dietitianName = sObj?.optString("dietitianName", "") ?: "",
            dietitianDesignation = sObj?.optString("dietitianDesignation", "") ?: "",
            dietitianPhone = sObj?.optString("dietitianPhone", "") ?: "",
            dietitianEmail = sObj?.optString("dietitianEmail", "") ?: "",
        )
    }

    private fun Double.requireFiniteNonNegative(field: String): Double {
        require(isFinite() && this >= 0.0) { "Invalid numeric value for $field." }
        return this
    }
}
