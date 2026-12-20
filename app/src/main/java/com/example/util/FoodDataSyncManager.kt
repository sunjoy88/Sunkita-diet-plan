package com.example.util

import com.example.BuildConfig
import com.example.data.SunkitaRepository
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodSourceIds
import com.example.data.model.FoodSourceStatus
import com.example.data.model.FoodState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

data class DatasetParseResult(
    val items: List<FoodItemEntity>,
    val rejectedCount: Int,
    val sampleErrors: List<String>,
)

data class SourceSyncOutcome(
    val sourceId: String,
    val success: Boolean,
    val itemCount: Int,
    val rejectedCount: Int,
    val version: String,
    val skippedUnchanged: Boolean,
    val message: String,
)

data class ManifestSyncReport(
    val outcomes: List<SourceSyncOutcome>,
    val overallSuccess: Boolean,
    val summaryMessage: String,
)

sealed interface UsdaSearchResult {
    data class Success(val items: List<FoodItemEntity>, val totalHits: Int) : UsdaSearchResult
    data class Error(val message: String, val isRateLimit: Boolean = false) : UsdaSearchResult
}

object FoodDataSyncManager {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_MANIFEST_BYTES = 1 * 1024 * 1024
    private const val MAX_DATASET_BYTES = 25 * 1024 * 1024
    private const val MAX_USDA_BYTES = 2 * 1024 * 1024
    private const val MAX_ROWS = 50_000

    private const val USDA_SEARCH_ENDPOINT = "https://api.nal.usda.gov/fdc/v1/foods/search"
    const val USDA_DEMO_KEY = "DEMO_KEY"

    private val SUPPORTED_MANIFEST_SOURCES = setOf(
        FoodSourceIds.IFCT,
        FoodSourceIds.INDB,
        FoodSourceIds.COFID,
    )

    fun resolveDatasetsBaseUrl(customUrl: String): String {
        val trimmed = customUrl.trim().trimEnd('/')
        if (trimmed.isNotEmpty()) return trimmed
        val pages = BuildConfig.PAGES_BASE_URL.trim().trimEnd('/')
        return if (pages.isNotEmpty()) "$pages/datasets" else ""
    }

    suspend fun syncFromManifest(
        repository: SunkitaRepository,
        customBaseUrl: String,
        targetSourceId: String? = null,
    ): ManifestSyncReport = withContext(Dispatchers.IO) {
        val baseUrl = resolveDatasetsBaseUrl(customBaseUrl)
        if (baseUrl.isEmpty()) {
            return@withContext ManifestSyncReport(
                outcomes = emptyList(),
                overallSuccess = false,
                summaryMessage = "No dataset host URL configured. Set one in Settings or import CSV/JSON files offline.",
            )
        }
        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext ManifestSyncReport(
                outcomes = emptyList(),
                overallSuccess = false,
                summaryMessage = "Dataset host URL must use HTTPS.",
            )
        }

        val manifestUrl = "$baseUrl/datasets-manifest.json"
        val manifestBytes = try {
            downloadHttpsBytes(manifestUrl, MAX_MANIFEST_BYTES)
        } catch (e: Exception) {
            val msg = "Unable to reach dataset manifest (${e.message ?: "network error"})."
            val targets = if (targetSourceId != null) listOf(targetSourceId) else SUPPORTED_MANIFEST_SOURCES.toList()
            targets.forEach { sid ->
                if (sid != FoodSourceIds.USDA) {
                    repository.markFoodSourceStatus(sid, FoodSourceStatus.ERROR, msg)
                }
            }
            return@withContext ManifestSyncReport(
                outcomes = emptyList(),
                overallSuccess = false,
                summaryMessage = msg,
            )
        }

        val manifestJson = try {
            JSONObject(String(manifestBytes, StandardCharsets.UTF_8))
        } catch (_: Exception) {
            return@withContext ManifestSyncReport(
                outcomes = emptyList(),
                overallSuccess = false,
                summaryMessage = "Dataset manifest is not valid JSON.",
            )
        }

        val sourcesArray = manifestJson.optJSONArray("sources") ?: JSONArray()
        val outcomes = mutableListOf<SourceSyncOutcome>()

        for (i in 0 until sourcesArray.length()) {
            val obj = sourcesArray.optJSONObject(i) ?: continue
            val rawId = obj.optString("sourceId").trim()
            val normalizedId = normalizeSourceId(rawId)
            if (targetSourceId != null && !normalizedId.equals(targetSourceId, ignoreCase = true)) continue
            if (normalizedId !in SUPPORTED_MANIFEST_SOURCES) continue

            val version = obj.optString("version", "latest").trim()
            val filePath = obj.optString("file").trim()
            val expectedSha = obj.optString("sha256").trim().lowercase(Locale.ROOT)
            val fullUrl = when {
                filePath.startsWith("https://", ignoreCase = true) -> filePath
                filePath.startsWith("http://", ignoreCase = true) -> {
                    outcomes.add(
                        SourceSyncOutcome(
                            normalizedId, false, 0, 0, version, false,
                            "Insecure HTTP dataset URL rejected.",
                        ),
                    )
                    repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.ERROR, "Insecure HTTP URL rejected.")
                    continue
                }
                else -> "$baseUrl/${filePath.trimStart('/')}"
            }

            if (filePath.isEmpty()) {
                repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.ERROR, "Missing dataset file path in manifest.")
                outcomes.add(SourceSyncOutcome(normalizedId, false, 0, 0, version, false, "Missing file path."))
                continue
            }

            val existingMeta = repository.getFoodSource(normalizedId)
            if (
                expectedSha.isNotEmpty() &&
                existingMeta != null &&
                existingMeta.sha256.equals(expectedSha, ignoreCase = true) &&
                existingMeta.itemCount > 0
            ) {
                repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.SYNCED, "")
                outcomes.add(
                    SourceSyncOutcome(
                        sourceId = normalizedId,
                        success = true,
                        itemCount = existingMeta.itemCount,
                        rejectedCount = 0,
                        version = existingMeta.version,
                        skippedUnchanged = true,
                        message = "Already up to date (${existingMeta.itemCount} items).",
                    ),
                )
                continue
            }

            repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.SYNCING, "")

            try {
                val dataBytes = downloadHttpsBytes(fullUrl, MAX_DATASET_BYTES)
                val actualSha = sha256Hex(dataBytes)
                if (expectedSha.isNotEmpty() && !actualSha.equals(expectedSha, ignoreCase = true)) {
                    throw IllegalStateException("Checksum mismatch — download rejected to protect local data.")
                }
                val parsed = parseJsonDataset(String(dataBytes, StandardCharsets.UTF_8), normalizedId)
                if (parsed.items.isEmpty()) {
                    throw IllegalStateException("Dataset contained 0 valid food items (${parsed.rejectedCount} rejected).")
                }
                val finalCount = repository.upsertFoodsBatchAtomic(
                    sourceId = normalizedId,
                    items = parsed.items,
                    version = version,
                    sha256 = actualSha,
                    replaceExistingSourceRows = true,
                )
                val msg = if (parsed.rejectedCount > 0) {
                    "Synced $finalCount items (${parsed.rejectedCount} invalid skipped)."
                } else {
                    "Synced $finalCount items."
                }
                outcomes.add(
                    SourceSyncOutcome(
                        sourceId = normalizedId,
                        success = true,
                        itemCount = finalCount,
                        rejectedCount = parsed.rejectedCount,
                        version = version,
                        skippedUnchanged = false,
                        message = msg,
                    ),
                )
            } catch (e: Exception) {
                val errMsg = e.message ?: "Sync failed."
                repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.ERROR, errMsg)
                outcomes.add(
                    SourceSyncOutcome(
                        sourceId = normalizedId,
                        success = false,
                        itemCount = existingMeta?.itemCount ?: 0,
                        rejectedCount = 0,
                        version = version,
                        skippedUnchanged = false,
                        message = errMsg,
                    ),
                )
            }
        }

        if (outcomes.isEmpty()) {
            return@withContext ManifestSyncReport(
                outcomes = emptyList(),
                overallSuccess = false,
                summaryMessage = "No matching food datasets found in manifest. You can import CSV/JSON files offline.",
            )
        }

        val okCount = outcomes.count { it.success }
        val totalUpdated = outcomes.filter { it.success && !it.skippedUnchanged }.sumOf { it.itemCount }
        val summary = when {
            okCount == outcomes.size && totalUpdated > 0 ->
                "Synced $okCount/${outcomes.size} sources ($totalUpdated foods updated)."
            okCount == outcomes.size ->
                "All $okCount dataset(s) already up to date."
            okCount > 0 ->
                "Partial sync: $okCount/${outcomes.size} succeeded."
            else -> outcomes.first().message
        }
        ManifestSyncReport(outcomes = outcomes, overallSuccess = okCount > 0, summaryMessage = summary)
    }

    suspend fun importLocalDataset(
        repository: SunkitaRepository,
        sourceId: String,
        fileName: String,
        stream: InputStream,
        replaceExisting: Boolean = false,
    ): SourceSyncOutcome = withContext(Dispatchers.IO) {
        val normalizedId = normalizeSourceId(sourceId)
        try {
            val rawBytes = readBoundedBytes(stream, MAX_DATASET_BYTES)
            val sha = sha256Hex(rawBytes)
            val text = String(rawBytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")
            val trimmed = text.trimStart()
            val isJson = fileName.endsWith(".json", ignoreCase = true) || trimmed.startsWith("[") || trimmed.startsWith("{")
            val parsed = if (isJson) {
                parseJsonDataset(text, normalizedId)
            } else {
                parseCsvDataset(text, normalizedId)
            }
            if (parsed.items.isEmpty()) {
                val hint = parsed.sampleErrors.firstOrNull()?.let { " Example: $it" }.orEmpty()
                throw IllegalArgumentException("No valid food entries found (${parsed.rejectedCount} rejected).$hint")
            }
            val versionTag = "Imported"
            val finalCount = repository.upsertFoodsBatchAtomic(
                sourceId = normalizedId,
                items = parsed.items,
                version = versionTag,
                sha256 = sha,
                replaceExistingSourceRows = replaceExisting,
            )
            val msg = if (parsed.rejectedCount > 0) {
                "Imported ${parsed.items.size} items into $normalizedId (${parsed.rejectedCount} skipped)."
            } else {
                "Imported ${parsed.items.size} items into $normalizedId."
            }
            SourceSyncOutcome(
                sourceId = normalizedId,
                success = true,
                itemCount = finalCount,
                rejectedCount = parsed.rejectedCount,
                version = versionTag,
                skippedUnchanged = false,
                message = msg,
            )
        } catch (e: Exception) {
            val errMsg = e.message ?: "Unable to import dataset file."
            repository.markFoodSourceStatus(normalizedId, FoodSourceStatus.ERROR, errMsg)
            SourceSyncOutcome(
                sourceId = normalizedId,
                success = false,
                itemCount = 0,
                rejectedCount = 0,
                version = "—",
                skippedUnchanged = false,
                message = errMsg,
            )
        }
    }

    suspend fun searchUsdaLive(query: String, userApiKey: String): UsdaSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) {
            return@withContext UsdaSearchResult.Error("Enter at least 2 characters to search USDA FoodData Central.")
        }
        val key = userApiKey.trim().ifEmpty { USDA_DEMO_KEY }
        val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        val url = "$USDA_SEARCH_ENDPOINT?api_key=$encodedKey&query=$encodedQuery&pageSize=20&dataType=Foundation,SR%20Legacy,Survey%20(FNDDS)"

        var conn: HttpsURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Sunkita-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            when {
                code == 429 -> return@withContext UsdaSearchResult.Error(
                    "USDA demo key rate limit reached. Add your free personal API key in Settings → Food Sources.",
                    isRateLimit = true,
                )
                code == 403 -> return@withContext UsdaSearchResult.Error(
                    "Invalid USDA API key. Check your key in Settings or clear it to use DEMO_KEY.",
                )
                code !in 200..299 -> return@withContext UsdaSearchResult.Error(
                    "USDA search failed (HTTP $code).",
                )
            }
            val bytes = readBoundedBytes(conn.inputStream, MAX_USDA_BYTES)
            parseUsdaSearchJson(String(bytes, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            UsdaSearchResult.Error("USDA unreachable: ${e.message ?: "check internet connection"}.")
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseUsdaSearchJson(rawJson: String): UsdaSearchResult {
        return try {
            val root = JSONObject(rawJson)
            val totalHits = root.optInt("totalHits", 0)
            val foodsArr = root.optJSONArray("foods") ?: JSONArray()
            val results = mutableListOf<FoodItemEntity>()

            for (i in 0 until foodsArr.length()) {
                val obj = foodsArr.optJSONObject(i) ?: continue
                val fdcId = obj.optLong("fdcId", -1L)
                val desc = obj.optString("description").trim()
                if (fdcId <= 0L || desc.isEmpty()) continue

                val nutrientsArr = obj.optJSONArray("foodNutrients") ?: JSONArray()
                var kcal = 0.0
                var protein = 0.0
                var fat = 0.0
                var carbs = 0.0
                var fibre = 0.0
                var sodium = 0.0
                var potassium = 0.0

                for (nIdx in 0 until nutrientsArr.length()) {
                    val nObj = nutrientsArr.optJSONObject(nIdx) ?: continue
                    val nId = nObj.optInt("nutrientId", -1)
                    val nNum = nObj.optString("nutrientNumber").trim()
                    val unit = nObj.optString("unitName").trim().uppercase(Locale.ROOT)
                    val rawVal = nObj.optDouble("value", Double.NaN)
                    if (!rawVal.isFinite() || rawVal < 0.0) continue

                    when {
                        nId == 1008 || nNum == "208" -> {
                            kcal = if (unit == "KJ") rawVal / 4.184 else rawVal
                        }
                        nId == 1003 || nNum == "203" -> protein = rawVal
                        nId == 1004 || nNum == "204" -> fat = rawVal
                        nId == 1005 || nNum == "205" -> carbs = rawVal
                        nId == 1079 || nNum == "291" -> fibre = rawVal
                        nId == 1093 || nNum == "307" -> {
                            sodium = if (unit == "G") rawVal * 1000.0 else rawVal
                        }
                        nId == 1092 || nNum == "306" -> {
                            potassium = if (unit == "G") rawVal * 1000.0 else rawVal
                        }
                    }
                }

                if (kcal == 0.0) {
                    val est = carbs * 4.0 + protein * 4.0 + fat * 9.0
                    if (est > 0.0) kcal = est
                }
                if (kcal > 950.0) continue
                val inferredState = inferFoodState(desc)
                val category = obj.optString("foodCategory").trim()
                val dataType = obj.optString("dataType").trim()

                results.add(
                    FoodItemEntity(
                        id = 0L,
                        externalId = "fdc_$fdcId",
                        name = desc,
                        aliases = listOf(category, dataType, obj.optString("additionalDescriptions").trim())
                            .filter { it.isNotEmpty() }
                            .joinToString(" "),
                        source = FoodSourceIds.USDA,
                        state = inferredState,
                        kcalPer100g = round1(kcal),
                        carbsPer100g = round1(carbs),
                        proteinPer100g = round1(protein),
                        fatPer100g = round1(fat),
                        fibrePer100g = round1(fibre),
                        sodiumMgPer100g = round1(sodium),
                        potassiumMgPer100g = round1(potassium),
                        defaultMeasureLabel = "100 g ${inferredState.lowercase(Locale.ROOT)}",
                        defaultMeasureGrams = 100.0,
                    ),
                )
            }
            UsdaSearchResult.Success(results, totalHits)
        } catch (e: Exception) {
            UsdaSearchResult.Error("Unable to parse USDA response (${e.message ?: "format error"}).")
        }
    }

    internal fun parseJsonDataset(rawJson: String, fallbackSourceId: String): DatasetParseResult {
        val trimmed = rawJson.trim()
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("items")
                    ?: obj.optJSONArray("foods")
                    ?: throw IllegalArgumentException("JSON object must contain an 'items' or 'foods' array.")
            }
            else -> throw IllegalArgumentException("Unsupported JSON format.")
        }
        require(array.length() <= MAX_ROWS) { "Dataset exceeds $MAX_ROWS row safety limit." }

        val items = mutableListOf<FoodItemEntity>()
        val seenIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var rejected = 0

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            if (obj == null) {
                rejected++
                if (errors.size < 3) errors.add("Row ${i + 1}: not a JSON object")
                continue
            }
            val name = obj.optFirstString("name", "food_name", "Food Name", "description").trim()
            if (name.isEmpty()) {
                rejected++
                if (errors.size < 3) errors.add("Row ${i + 1}: missing food name")
                continue
            }
            val source = normalizeSourceId(obj.optFirstString("source").ifBlank { fallbackSourceId })
            val rawExtId = obj.optFirstString("externalId", "code", "food_code", "Food Code", "fdcId")
                .ifBlank { slugify(name) + "_${i + 1}" }
            if (!seenIds.add("$source::$rawExtId")) {
                rejected++
                continue
            }
            val rawState = obj.optFirstString("state").uppercase(Locale.ROOT)
            val state = when (rawState) {
                FoodState.RAW, FoodState.COOKED -> rawState
                else -> if (source == FoodSourceIds.INDB) FoodState.COOKED else inferFoodState(name)
            }

            val kcal = obj.optFirstDouble("kcalPer100g", "energy_kcal", "enerc", "Energy (kcal)", "kcal")
            val carbs = obj.optFirstDouble("carbsPer100g", "carb_g", "choavldf", "Carbohydrate (g)", "carbs")
            val protein = obj.optFirstDouble("proteinPer100g", "protein_g", "protcnt", "Protein (g)", "protein")
            val fat = obj.optFirstDouble("fatPer100g", "fat_g", "fatce", "Fat (g)", "fat")
            val fibre = obj.optFirstDouble("fibrePer100g", "fibre_g", "fiber_g", "fibtg", "AOAC fibre (g)", "fibre")
            val sodium = obj.optFirstDouble("sodiumMgPer100g", "sodium_mg", "na", "Sodium (mg)", "sodium")
            val potassium = obj.optFirstDouble("potassiumMgPer100g", "potassium_mg", "k", "Potassium (mg)", "potassium")

            if (!areNutrientsValid(kcal, carbs, protein, fat, fibre, sodium, potassium)) {
                rejected++
                if (errors.size < 3) errors.add("Row ${i + 1} ($name): invalid nutrient values")
                continue
            }

            val defaultGrams = obj.optFirstDouble("defaultMeasureGrams", "serving_g")
                .takeIf { it.isFinite() && it >= 1.0 && it <= 5000.0 } ?: 100.0
            val defaultLabel = obj.optFirstString("defaultMeasureLabel", "serving_label")
                .ifBlank { "${defaultGrams.toInt()} g ${state.lowercase(Locale.ROOT)}" }

            items.add(
                FoodItemEntity(
                    id = 0L,
                    externalId = rawExtId,
                    name = name,
                    aliases = obj.optFirstString("aliases", "local_names", "group", "food_group"),
                    source = source,
                    state = state,
                    kcalPer100g = round1(kcal),
                    carbsPer100g = round1(carbs),
                    proteinPer100g = round1(protein),
                    fatPer100g = round1(fat),
                    fibrePer100g = round1(fibre),
                    sodiumMgPer100g = round1(sodium),
                    potassiumMgPer100g = round1(potassium),
                    defaultMeasureLabel = defaultLabel,
                    defaultMeasureGrams = defaultGrams,
                ),
            )
        }
        return DatasetParseResult(items = items, rejectedCount = rejected, sampleErrors = errors)
    }

    internal fun parseCsvDataset(rawCsv: String, fallbackSourceId: String): DatasetParseResult {
        val rows = parseRfc4180Csv(rawCsv.removePrefix("\uFEFF"))
        if (rows.size < 2) {
            throw IllegalArgumentException("CSV file must contain a header row and at least one data row.")
        }
        require(rows.size - 1 <= MAX_ROWS) { "CSV exceeds $MAX_ROWS row safety limit." }

        val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        fun colIndex(vararg aliases: String): Int {
            for (alias in aliases) {
                val target = alias.lowercase(Locale.ROOT)
                val exact = headers.indexOf(target)
                if (exact >= 0) return exact
            }
            for (alias in aliases) {
                val target = alias.lowercase(Locale.ROOT)
                val partial = headers.indexOfFirst { it.contains(target) }
                if (partial >= 0) return partial
            }
            return -1
        }

        val nameIdx = colIndex("name", "food_name", "food name", "description")
        if (nameIdx < 0) {
            throw IllegalArgumentException("CSV header must include a 'name' or 'food_name' column.")
        }
        val idIdx = colIndex("externalid", "food_code", "food code", "code", "fdcid", "id")
        val aliasesIdx = colIndex("aliases", "local_name", "region", "grup", "group", "category")
        val stateIdx = colIndex("state", "form")
        val kcalIdx = colIndex("kcalper100g", "energy_kcal", "enerc", "energy (kcal)", "kcal", "energy")
        val carbsIdx = colIndex("carbsper100g", "carb_g", "choavldf", "carbohydrate", "carbs")
        val proteinIdx = colIndex("proteinper100g", "protein_g", "protcnt", "protein")
        val fatIdx = colIndex("fatper100g", "fat_g", "fatce", "total lipid", "fat")
        val fibreIdx = colIndex("fibreper100g", "fibre_g", "fiber_g", "fibtg", "aoac fibre", "fibre", "fiber")
        val naIdx = colIndex("sodiummgper100g", "sodium_mg", "sodium (mg)", "sodium", "na")
        val kIdx = colIndex("potassiummgper100g", "potassium_mg", "potassium (mg)", "potassium", "k")
        val measureLabelIdx = colIndex("defaultmeasurelabel", "serving_label", "measure")
        val measureGramsIdx = colIndex("defaultmeasuregrams", "serving_g", "portion_g")

        val source = normalizeSourceId(fallbackSourceId)
        val items = mutableListOf<FoodItemEntity>()
        val seenIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var rejected = 0

        for (r in 1 until rows.size) {
            val row = rows[r]
            if (row.all { it.isBlank() }) continue
            val name = row.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isEmpty()) {
                rejected++
                if (errors.size < 3) errors.add("Row ${r + 1}: missing food name")
                continue
            }
            val extId = row.getOrNull(idIdx)?.trim().orEmpty().ifBlank { "${slugify(name)}_$r" }
            if (!seenIds.add("$source::$extId")) {
                rejected++
                continue
            }
            val rawState = row.getOrNull(stateIdx)?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val state = when (rawState) {
                FoodState.RAW, FoodState.COOKED -> rawState
                else -> if (source == FoodSourceIds.INDB) FoodState.COOKED else inferFoodState(name)
            }
            val kcal = parseFlexibleNumber(row.getOrNull(kcalIdx))
            val carbs = parseFlexibleNumber(row.getOrNull(carbsIdx))
            val protein = parseFlexibleNumber(row.getOrNull(proteinIdx))
            val fat = parseFlexibleNumber(row.getOrNull(fatIdx))
            val fibre = parseFlexibleNumber(row.getOrNull(fibreIdx))
            val sodium = parseFlexibleNumber(row.getOrNull(naIdx))
            val potassium = parseFlexibleNumber(row.getOrNull(kIdx))

            if (!areNutrientsValid(kcal, carbs, protein, fat, fibre, sodium, potassium)) {
                rejected++
                if (errors.size < 3) errors.add("Row ${r + 1} ($name): invalid nutrient values")
                continue
            }

            val mGrams = parseFlexibleNumber(row.getOrNull(measureGramsIdx))
                .takeIf { it.isFinite() && it >= 1.0 && it <= 5000.0 } ?: 100.0
            val mLabel = row.getOrNull(measureLabelIdx)?.trim().orEmpty()
                .ifBlank { "${mGrams.toInt()} g ${state.lowercase(Locale.ROOT)}" }

            items.add(
                FoodItemEntity(
                    id = 0L,
                    externalId = extId,
                    name = name,
                    aliases = row.getOrNull(aliasesIdx)?.trim().orEmpty(),
                    source = source,
                    state = state,
                    kcalPer100g = round1(kcal),
                    carbsPer100g = round1(carbs),
                    proteinPer100g = round1(protein),
                    fatPer100g = round1(fat),
                    fibrePer100g = round1(fibre),
                    sodiumMgPer100g = round1(sodium),
                    potassiumMgPer100g = round1(potassium),
                    defaultMeasureLabel = mLabel,
                    defaultMeasureGrams = mGrams,
                ),
            )
        }
        return DatasetParseResult(items = items, rejectedCount = rejected, sampleErrors = errors)
    }

    private fun parseRfc4180Csv(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun areNutrientsValid(
        kcal: Double,
        carbs: Double,
        protein: Double,
        fat: Double,
        fibre: Double,
        sodium: Double,
        potassium: Double,
    ): Boolean {
        val list = listOf(kcal, carbs, protein, fat, fibre, sodium, potassium)
        if (list.any { !it.isFinite() || it < 0.0 }) return false
        return kcal <= 960.0 &&
            carbs <= 105.0 &&
            protein <= 105.0 &&
            fat <= 105.0 &&
            fibre <= 105.0 &&
            sodium <= 50_000.0 &&
            potassium <= 50_000.0
    }

    private fun parseFlexibleNumber(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val clean = raw.trim().lowercase(Locale.ROOT)
        if (clean in setOf("n", "tr", "trace", "-", "—", "na", "n/a", "null", "nd")) return 0.0
        val stripped = clean.replace(",", "").replace("<", "").trim()
        return stripped.toDoubleOrNull() ?: Double.NaN
    }

    internal fun inferFoodState(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        val cookedWords = listOf(
            "cooked", "boiled", "steamed", "baked", "fried", "roasted", "grilled",
            "stewed", "braised", "sauteed", "poached", "microwaved", "dal", "sabzi",
            "curry", "khichdi", "sambar", "idli", "dosa", "roti", "phulka", "chapati",
            "paratha", "upma", "poha", "soup", "canned", "broiled",
        )
        val rawWords = listOf("raw", "uncooked", "dry", "flour", "whole grain", "seed")
        return when {
            rawWords.any { lower.contains(it) } -> FoodState.RAW
            cookedWords.any { lower.contains(it) } -> FoodState.COOKED
            else -> FoodState.RAW
        }
    }

    private fun normalizeSourceId(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "ifct", "ifct2017", "ifct 2017" -> FoodSourceIds.IFCT
        "indb", "anuvaad", "anuvaad indb" -> FoodSourceIds.INDB
        "usda", "fdc" -> FoodSourceIds.USDA
        "cofid", "uk cofid", "cofid 2021" -> FoodSourceIds.COFID
        else -> raw.trim().ifEmpty { FoodSourceIds.IFCT }
    }

    private fun slugify(name: String): String =
        name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40)

    private fun round1(value: Double): Double = kotlin.math.round(value * 10.0) / 10.0

    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    private fun downloadHttpsBytes(urlString: String, maxBytes: Int): ByteArray {
        require(urlString.startsWith("https://", ignoreCase = true)) { "HTTPS required." }
        var conn: HttpsURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Sunkita-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            readBoundedBytes(conn.inputStream, maxBytes)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Downloaded file exceeds size safety limit.")
                }
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun JSONObject.optFirstString(vararg keys: String): String {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val v = optString(key).trim()
                if (v.isNotEmpty()) return v
            }
        }
        return ""
    }

    private fun JSONObject.optFirstDouble(vararg keys: String): Double {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val v = optDouble(key, Double.NaN)
                if (v.isFinite()) return v
            }
        }
        return 0.0
    }
}
