package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.ClinicalSettings
import com.example.data.model.DietTemplateEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.roundToInt

sealed class ImportedLibraryPayload {
    data class RecipePayload(
        val recipe: RecipeEntity,
        val ingredients: List<RecipeIngredientEntity>,
        val thumbnailBase64: String,
    ) : ImportedLibraryPayload()

    data class TemplatePayload(
        val template: DietTemplateEntity,
    ) : ImportedLibraryPayload()
}

/**
 * Exports Recipes and Templates as styled, readable PDFs containing a hidden,
 * SHA-256 checksum-verified structured payload block inside PDF comments right
 * before `%%EOF`. Any PDF viewer renders the file normally, and Sunkita imports
 * it directly back into the Library offline.
 */
object ShareableLibraryPdfCodec {
    internal const val BEGIN_MARKER = "%SUNKITA_PAYLOAD_V1_BEGIN"
    internal const val END_MARKER = "%SUNKITA_PAYLOAD_V1_END"
    private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
    private const val MAX_PAYLOAD_JSON_BYTES = 2 * 1024 * 1024
    private const val MAX_INGREDIENTS = 120
    private const val PAYLOAD_VERSION = 1

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_L = 36f
    private const val MARGIN_R = 559f
    private const val CONTENT_W = MARGIN_R - MARGIN_L

    private val COL_INK = Color.parseColor("#181C14")
    private val COL_MUTED = Color.parseColor("#4E5647")
    private val COL_BORDER = Color.parseColor("#DCE2D2")
    private val COL_SURFACE = Color.parseColor("#F4F7EE")
    private val COL_PRIMARY = Color.parseColor("#546E2A")
    private val COL_CARBS = Color.parseColor("#546E2A")
    private val COL_PROTEIN = Color.parseColor("#2B7A78")
    private val COL_FAT = Color.parseColor("#C77B2E")
    private val COL_NONVEG = Color.parseColor("#A8422D")

    fun exportRecipePdf(
        context: Context,
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
        settings: ClinicalSettings = ClinicalSettings(),
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val slug = recipe.name.trim().ifBlank { "recipe_${recipe.id}" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).trim('_').ifBlank { "recipe" }
        val file = File(dir, "Sunkita_Recipe_${slug}.pdf")

        val pdf = PdfDocument()
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 18f; isFakeBoldText = true }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 12f; isFakeBoldText = true }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_MUTED; textSize = 9.8f }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_MUTED; textSize = 8.4f }
        val boldSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 9.5f; isFakeBoldText = true }
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_BORDER; strokeWidth = 1f }
        val surfaceBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_SURFACE }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_BORDER; style = Paint.Style.STROKE; strokeWidth = 1f }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas

        fun ensureSpace(needed: Float, currentY: Float): Float {
            if (currentY + needed <= PAGE_H - 68f) return currentY
            drawFooter(canvas, settings, pageNum, smallPaint, divider)
            pdf.finishPage(page)
            pageNum += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            canvas = page.canvas
            return drawBrandHeader(context, canvas, "Shared Recipe · Sunkita Importable", recipe.category, inkPaint, bodyPaint, divider)
        }

        var y = drawBrandHeader(context, canvas, "Shared Recipe · Sunkita Importable", recipe.category, inkPaint, bodyPaint, divider)

        // Hero card with optional dish photo
        val dishBitmap = RecipeImageStore.loadBitmap(context, recipe.imagePath, 420)
        val hasPhoto = dishBitmap != null
        val textMaxW = if (hasPhoto) CONTENT_W - 150f else CONTENT_W - 8f

        // Recipe title & meta
        val titleLines = wrapText(recipe.name.ifBlank { "Untitled Recipe" }, inkPaint, textMaxW).take(2)
        val startHeroY = y
        titleLines.forEach { line ->
            canvas.drawText(line, MARGIN_L, y, inkPaint)
            y += 21f
        }
        val tags = recipe.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val metaParts = buildList {
            add(recipe.category)
            add("Portion: ${recipe.portionGrams} g")
            add("Yield: ${recipe.cookedYieldGrams.roundToInt()} g")
            if (recipe.servings > 1) add("Serves ${recipe.servings}")
        }.joinToString(" · ")
        canvas.drawText(metaParts, MARGIN_L, y, bodyPaint)
        y += 14f
        if (tags.isNotEmpty()) {
            canvas.drawText("Tags: ${tags.joinToString(" · ")}", MARGIN_L, y, smallPaint.apply { color = COL_PRIMARY })
            smallPaint.color = COL_MUTED
            y += 14f
        }
        if (recipe.source == RecipeSources.PROTEIN_ATLAS && recipe.sourceUrl.isNotBlank()) {
            canvas.drawText("Source: Protein Atlas (proteinatlas.ca)", MARGIN_L, y, smallPaint)
            y += 14f
        }

        if (dishBitmap != null) {
            val imgSize = 112f
            val dest = RectF(MARGIN_R - imgSize, startHeroY - 14f, MARGIN_R, startHeroY - 14f + imgSize * 0.78f)
            canvas.drawRoundRect(dest, 8f, 8f, surfaceBg)
            canvas.drawBitmap(dishBitmap, null, dest, null)
            canvas.drawRoundRect(dest, 8f, 8f, cardBorder)
            dishBitmap.recycle()
            y = maxOf(y, dest.bottom + 14f)
        } else {
            y += 4f
        }

        // Nutrition per serving & per 100g card
        y = ensureSpace(72f, y)
        val portionFactor = recipe.portionGrams.coerceAtLeast(1) / 100.0
        val pKcal = (recipe.kcalPer100g * portionFactor).roundToInt()
        val pC = recipe.carbsPer100g * portionFactor
        val pP = recipe.proteinPer100g * portionFactor
        val pF = recipe.fatPer100g * portionFactor
        val pFib = recipe.fibrePer100g * portionFactor
        val cardTop = y
        val cardBottom = y + 58f
        canvas.drawRoundRect(RectF(MARGIN_L, cardTop, MARGIN_R, cardBottom), 8f, 8f, surfaceBg)
        canvas.drawRoundRect(RectF(MARGIN_L, cardTop, MARGIN_R, cardBottom), 8f, 8f, cardBorder)
        canvas.drawText(
            "Per Serving (${recipe.portionGrams} g): $pKcal kcal  ·  Carbs ${"%.1f".format(pC)} g  ·  Protein ${"%.1f".format(pP)} g  ·  Fat ${"%.1f".format(pF)} g  ·  Fibre ${"%.1f".format(pFib)} g",
            MARGIN_L + 12f, cardTop + 23f, boldSmall,
        )
        canvas.drawText(
            "Per 100 g Cooked: ${recipe.kcalPer100g.roundToInt()} kcal  ·  C ${"%.1f".format(recipe.carbsPer100g)} g  ·  P ${"%.1f".format(recipe.proteinPer100g)} g  ·  F ${"%.1f".format(recipe.fatPer100g)} g  ·  Na ${recipe.sodiumMgPer100g.roundToInt()} mg  ·  K+ ${recipe.potassiumMgPer100g.roundToInt()} mg",
            MARGIN_L + 12f, cardTop + 42f, smallPaint,
        )
        y = cardBottom + 18f

        // Ingredients
        y = ensureSpace(40f, y)
        canvas.drawText("Ingredients (${ingredients.size})", MARGIN_L, y, titlePaint)
        y += 14f
        if (ingredients.isEmpty()) {
            canvas.drawText(recipe.rawIngredientsSummary.ifBlank { "No structured ingredients listed." }, MARGIN_L + 6f, y, bodyPaint)
            y += 16f
        } else {
            ingredients.forEach { ing ->
                y = ensureSpace(18f, y)
                val qty = if (ing.measureLabel.isNotBlank()) "${ing.measureLabel} (${ing.grams.roundToInt()} g)" else "${ing.grams.roundToInt()} g"
                val lineKcal = (ing.kcalPer100g * ing.grams / 100.0).roundToInt()
                canvas.drawText("• ${ing.foodName}", MARGIN_L + 6f, y, boldSmall)
                canvas.drawText("$qty · $lineKcal kcal", MARGIN_R - 145f, y, smallPaint)
                y += 15f
            }
        }
        y += 8f

        // Preparation
        if (recipe.preparationNotes.isNotBlank()) {
            y = ensureSpace(40f, y)
            canvas.drawText("Preparation", MARGIN_L, y, titlePaint)
            y += 14f
            recipe.preparationNotes.split("\n").forEach { rawLine ->
                wrapText(rawLine, bodyPaint, CONTENT_W - 10f).forEach { line ->
                    y = ensureSpace(16f, y)
                    canvas.drawText(line, MARGIN_L + 6f, y, bodyPaint)
                    y += 13.5f
                }
            }
            y += 8f
        }

        // Method
        if (recipe.methodSteps.isNotBlank()) {
            y = ensureSpace(40f, y)
            canvas.drawText("Method", MARGIN_L, y, titlePaint)
            y += 14f
            recipe.methodSteps.split("\n").forEach { rawLine ->
                wrapText(rawLine, bodyPaint, CONTENT_W - 10f).forEach { line ->
                    y = ensureSpace(16f, y)
                    canvas.drawText(line, MARGIN_L + 6f, y, bodyPaint)
                    y += 13.5f
                }
                y += 2f
            }
        }

        drawFooter(canvas, settings, pageNum, smallPaint, divider)
        pdf.finishPage(page)

        val basePdfBytes = ByteArrayOutputStream().use { out ->
            pdf.writeTo(out)
            out.toByteArray()
        }
        pdf.close()

        val thumbB64 = RecipeImageStore.encodeThumbnailBase64(context, recipe.imagePath)
        val payloadJson = encodeRecipePayload(recipe, ingredients, thumbB64)
        val finalBytes = embedPayloadIntoPdfBytes(basePdfBytes, payloadJson)
        file.writeBytes(finalBytes)
        file
    }

    fun exportTemplatePdf(
        context: Context,
        template: DietTemplateEntity,
        settings: ClinicalSettings = ClinicalSettings(),
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val slug = template.name.trim().ifBlank { "template_${template.id}" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).trim('_').ifBlank { "template" }
        val file = File(dir, "Sunkita_Template_${slug}.pdf")

        val pdf = PdfDocument()
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 18f; isFakeBoldText = true }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 12f; isFakeBoldText = true }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_MUTED; textSize = 10f }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_MUTED; textSize = 8.4f }
        val boldSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_INK; textSize = 10f; isFakeBoldText = true }
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_BORDER; strokeWidth = 1f }
        val surfaceBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_SURFACE }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COL_BORDER; style = Paint.Style.STROKE; strokeWidth = 1f }

        val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        val canvas = page.canvas
        var y = drawBrandHeader(context, canvas, "Diet Template · Sunkita Importable", template.pattern, inkPaint, bodyPaint, divider)

        canvas.drawText(template.name.ifBlank { "Untitled Template" }, MARGIN_L, y, inkPaint)
        y += 18f
        val conditions = template.conditionTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").ifBlank { "General Wellness" }
        canvas.drawText("Conditions: $conditions  ·  Pattern: ${template.pattern}", MARGIN_L, y, bodyPaint)
        y += 15f
        canvas.drawText("Energy Target: ${template.targetKcal} kcal/day  ·  Guardrails: Na < ${template.sodiumMaxMg} mg · K+ < ${template.potassiumMaxMg} mg", MARGIN_L, y, boldSmall)
        y += 18f

        // Macro split bar
        val barTop = y
        val barH = 18f
        val total = (template.carbsPct + template.proteinPct + template.fatPct).coerceAtLeast(1).toFloat()
        val cw = CONTENT_W * (template.carbsPct / total)
        val pw = CONTENT_W * (template.proteinPct / total)
        canvas.drawRect(MARGIN_L, barTop, MARGIN_L + cw, barTop + barH, Paint().apply { color = COL_CARBS })
        canvas.drawRect(MARGIN_L + cw, barTop, MARGIN_L + cw + pw, barTop + barH, Paint().apply { color = COL_PROTEIN })
        canvas.drawRect(MARGIN_L + cw + pw, barTop, MARGIN_R, barTop + barH, Paint().apply { color = COL_FAT })
        y += barH + 14f
        canvas.drawText("Carbs ${template.carbsPct}%    ·    Protein ${template.proteinPct}%    ·    Fat ${template.fatPct}%", MARGIN_L, y, boldSmall)
        y += 22f

        // Slots table
        val slots = template.slotsJson.split("|").mapNotNull { part ->
            val seg = part.split(":")
            if (seg.size == 2 && seg[0].isNotBlank()) seg[0].trim() to (seg[1].toIntOrNull() ?: 0) else null
        }
        canvas.drawText("Meal Slot Energy Splits", MARGIN_L, y, titlePaint)
        y += 10f
        val boxTop = y
        val rowH = 22f
        val boxBottom = boxTop + (maxOf(slots.size, 1) * rowH) + 16f
        canvas.drawRoundRect(RectF(MARGIN_L, boxTop, MARGIN_R, boxBottom), 8f, 8f, surfaceBg)
        canvas.drawRoundRect(RectF(MARGIN_L, boxTop, MARGIN_R, boxBottom), 8f, 8f, cardBorder)
        var sy = boxTop + 20f
        if (slots.isEmpty()) {
            canvas.drawText("No meal slot splits configured.", MARGIN_L + 12f, sy, bodyPaint)
        } else {
            slots.forEach { (slot, kcal) ->
                canvas.drawText(slot, MARGIN_L + 12f, sy, boldSmall)
                canvas.drawText("$kcal kcal", MARGIN_R - 72f, sy, bodyPaint)
                sy += rowH
            }
        }
        y = boxBottom + 18f

        if (template.notes.isNotBlank()) {
            canvas.drawText("Clinical Notes", MARGIN_L, y, titlePaint)
            y += 14f
            template.notes.split("\n").forEach { rawLine ->
                wrapText(rawLine, bodyPaint, CONTENT_W - 8f).forEach { line ->
                    if (y < PAGE_H - 72f) {
                        canvas.drawText(line, MARGIN_L + 6f, y, bodyPaint)
                        y += 14f
                    }
                }
            }
        }

        drawFooter(canvas, settings, 1, smallPaint, divider)
        pdf.finishPage(page)

        val basePdfBytes = ByteArrayOutputStream().use { out ->
            pdf.writeTo(out)
            out.toByteArray()
        }
        pdf.close()

        val payloadJson = encodeTemplatePayload(template)
        file.writeBytes(embedPayloadIntoPdfBytes(basePdfBytes, payloadJson))
        file
    }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title — open this PDF to view/print, or import it directly into Sunkita.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
    }

    fun importFromPdfUri(context: Context, uri: Uri): Result<ImportedLibraryPayload> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                require(total <= MAX_IMPORT_BYTES) { "Selected PDF is larger than the 10 MB import limit." }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: error("Unable to open selected PDF.")
        parsePayloadFromPdfBytes(bytes).getOrThrow()
    }

    internal fun embedPayloadIntoPdfBytes(pdfBytes: ByteArray, payloadJson: JSONObject): ByteArray {
        val jsonBytes = payloadJson.toString().toByteArray(StandardCharsets.UTF_8)
        require(jsonBytes.size <= MAX_PAYLOAD_JSON_BYTES) { "Export payload exceeds size limit." }
        val sha = sha256Hex(jsonBytes)
        val b64 = Base64.encodeToString(jsonBytes, Base64.NO_WRAP)
        val chunked = b64.chunked(76).joinToString("\n") { "%$it" }
        val block = buildString {
            append('\n')
            append(BEGIN_MARKER).append('\n')
            append("%SHA256:").append(sha).append('\n')
            append(chunked).append('\n')
            append(END_MARKER).append('\n')
        }.toByteArray(StandardCharsets.ISO_8859_1)

        val eofToken = "%%EOF".toByteArray(StandardCharsets.ISO_8859_1)
        val eofIndex = lastIndexOfBytes(pdfBytes, eofToken)
        if (eofIndex < 0) {
            return pdfBytes + block
        }
        val out = ByteArrayOutputStream(pdfBytes.size + block.size)
        out.write(pdfBytes, 0, eofIndex)
        out.write(block)
        out.write(pdfBytes, eofIndex, pdfBytes.size - eofIndex)
        return out.toByteArray()
    }

    internal fun parsePayloadFromPdfBytes(pdfBytes: ByteArray): Result<ImportedLibraryPayload> = runCatching {
        require(pdfBytes.size <= MAX_IMPORT_BYTES) { "PDF exceeds maximum import size (10 MB)." }
        val text = String(pdfBytes, StandardCharsets.ISO_8859_1)
        val startIdx = text.lastIndexOf(BEGIN_MARKER)
        val endIdx = text.lastIndexOf(END_MARKER)
        require(startIdx >= 0 && endIdx > startIdx) {
            "This PDF does not contain Sunkita recipe or template import data."
        }
        val rawSection = text.substring(startIdx + BEGIN_MARKER.length, endIdx)
        val lines = rawSection.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val shaLine = lines.firstOrNull { it.startsWith("%SHA256:") }
            ?: error("Missing checksum in shared Sunkita PDF.")
        val expectedSha = shaLine.removePrefix("%SHA256:").trim().lowercase()
        val b64 = lines
            .filter { !it.startsWith("%SHA256:") && it.startsWith("%") }
            .joinToString("") { it.removePrefix("%") }
        require(b64.isNotEmpty()) { "Empty import payload inside PDF." }

        val decodedBytes = Base64.decode(b64, Base64.NO_WRAP)
        require(decodedBytes.size <= MAX_PAYLOAD_JSON_BYTES) { "Import payload exceeds limit." }
        val actualSha = sha256Hex(decodedBytes)
        require(actualSha.equals(expectedSha, ignoreCase = true)) {
            "Shared PDF payload failed integrity verification."
        }

        val root = JSONObject(String(decodedBytes, StandardCharsets.UTF_8))
        val version = root.optInt("version", -1)
        require(version == PAYLOAD_VERSION) { "Unsupported Sunkita import version." }

        when (root.optString("type")) {
            "recipe" -> {
                val r = root.getJSONObject("recipe")
                val name = r.getString("name").trim().take(160)
                require(name.isNotEmpty()) { "Imported recipe is missing a name." }
                val ingArr = root.optJSONArray("ingredients") ?: JSONArray()
                require(ingArr.length() <= MAX_INGREDIENTS) { "Imported recipe has too many ingredients." }
                val ingredients = (0 until ingArr.length()).map { i ->
                    val o = ingArr.getJSONObject(i)
                    RecipeIngredientEntity(
                        recipeId = 0,
                        foodName = o.getString("foodName").trim().take(160),
                        source = o.optString("source", "IMPORTED").take(40),
                        externalId = o.optString("externalId").take(80),
                        grams = o.optDouble("grams", 0.0).safeNonNeg().coerceAtMost(20_000.0),
                        kcalPer100g = o.optDouble("kcalPer100g", 0.0).safeNonNeg().coerceAtMost(1000.0),
                        carbsPer100g = o.optDouble("carbsPer100g", 0.0).safeNonNeg().coerceAtMost(150.0),
                        proteinPer100g = o.optDouble("proteinPer100g", 0.0).safeNonNeg().coerceAtMost(150.0),
                        fatPer100g = o.optDouble("fatPer100g", 0.0).safeNonNeg().coerceAtMost(120.0),
                        fibrePer100g = o.optDouble("fibrePer100g", 0.0).safeNonNeg().coerceAtMost(120.0),
                        sodiumMgPer100g = o.optDouble("sodiumMgPer100g", 0.0).safeNonNeg().coerceAtMost(45_000.0),
                        potassiumMgPer100g = o.optDouble("potassiumMgPer100g", 0.0).safeNonNeg().coerceAtMost(15_000.0),
                        measureLabel = o.optString("measureLabel").take(60),
                    )
                }
                val category = r.optString("category", "Veg").let { if (it in setOf("Veg", "Non-Veg", "Vegan")) it else "Veg" }
                ImportedLibraryPayload.RecipePayload(
                    recipe = RecipeEntity(
                        id = 0,
                        name = name,
                        category = category,
                        portionGrams = r.optInt("portionGrams", 200).coerceIn(10, 5000),
                        rawIngredientsSummary = r.optString("rawIngredientsSummary").take(600),
                        cookedYieldGrams = r.optDouble("cookedYieldGrams", 200.0).safeNonNeg().coerceIn(1.0, 20_000.0),
                        kcalPer100g = r.optDouble("kcalPer100g", 0.0).safeNonNeg().coerceAtMost(1000.0),
                        carbsPer100g = r.optDouble("carbsPer100g", 0.0).safeNonNeg().coerceAtMost(150.0),
                        proteinPer100g = r.optDouble("proteinPer100g", 0.0).safeNonNeg().coerceAtMost(150.0),
                        fatPer100g = r.optDouble("fatPer100g", 0.0).safeNonNeg().coerceAtMost(120.0),
                        fibrePer100g = r.optDouble("fibrePer100g", 0.0).safeNonNeg().coerceAtMost(120.0),
                        sodiumMgPer100g = r.optDouble("sodiumMgPer100g", 0.0).safeNonNeg().coerceAtMost(45_000.0),
                        potassiumMgPer100g = r.optDouble("potassiumMgPer100g", 0.0).safeNonNeg().coerceAtMost(15_000.0),
                        isDraft = false,
                        preparationNotes = r.optString("preparationNotes").take(4000),
                        methodSteps = r.optString("methodSteps").take(8000),
                        imagePath = "",
                        tagsCsv = r.optString("tagsCsv").take(400),
                        source = RecipeSources.IMPORTED,
                        sourceUrl = r.optString("sourceUrl").take(400).let { if (it.startsWith("https://")) it else "" },
                        servings = r.optInt("servings", 1).coerceIn(1, 24),
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                    ingredients = ingredients,
                    thumbnailBase64 = root.optString("thumbnailBase64", "").take(120_000),
                )
            }
            "template" -> {
                val t = root.getJSONObject("template")
                val name = t.getString("name").trim().take(160)
                require(name.isNotEmpty()) { "Imported template is missing a name." }
                val pattern = t.optString("pattern", "Veg").let { if (it in setOf("Veg", "Non-Veg", "Vegan")) it else "Veg" }
                ImportedLibraryPayload.TemplatePayload(
                    template = DietTemplateEntity(
                        id = 0,
                        name = name,
                        conditionTagsCsv = t.optString("conditionTagsCsv").take(300),
                        pattern = pattern,
                        targetKcal = t.optInt("targetKcal", 1800).coerceIn(0, 10_000),
                        carbsPct = t.optInt("carbsPct", 50).coerceIn(0, 100),
                        proteinPct = t.optInt("proteinPct", 20).coerceIn(0, 100),
                        fatPct = t.optInt("fatPct", 30).coerceIn(0, 100),
                        guardrailSummary = t.optString("guardrailSummary").take(300),
                        sodiumMaxMg = t.optInt("sodiumMaxMg", 2000).coerceIn(0, 20_000),
                        potassiumMaxMg = t.optInt("potassiumMaxMg", 3500).coerceIn(0, 20_000),
                        slotsJson = t.optString("slotsJson").take(1000),
                        isDraft = false,
                        notes = t.optString("notes").take(4000),
                        source = "IMPORTED",
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
            else -> error("Unknown Sunkita import type.")
        }
    }

    internal fun encodeRecipePayload(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
        thumbnailBase64: String = "",
    ): JSONObject = JSONObject().apply {
        put("app", "Sunkita")
        put("version", PAYLOAD_VERSION)
        put("type", "recipe")
        put("recipe", JSONObject().apply {
            put("name", recipe.name)
            put("category", recipe.category)
            put("portionGrams", recipe.portionGrams)
            put("rawIngredientsSummary", recipe.rawIngredientsSummary)
            put("cookedYieldGrams", recipe.cookedYieldGrams)
            put("kcalPer100g", recipe.kcalPer100g)
            put("carbsPer100g", recipe.carbsPer100g)
            put("proteinPer100g", recipe.proteinPer100g)
            put("fatPer100g", recipe.fatPer100g)
            put("fibrePer100g", recipe.fibrePer100g)
            put("sodiumMgPer100g", recipe.sodiumMgPer100g)
            put("potassiumMgPer100g", recipe.potassiumMgPer100g)
            put("preparationNotes", recipe.preparationNotes)
            put("methodSteps", recipe.methodSteps)
            put("tagsCsv", recipe.tagsCsv)
            put("sourceUrl", recipe.sourceUrl)
            put("servings", recipe.servings)
        })
        put("ingredients", JSONArray().apply {
            ingredients.forEach { ing ->
                put(JSONObject().apply {
                    put("foodName", ing.foodName)
                    put("source", ing.source)
                    put("externalId", ing.externalId)
                    put("grams", ing.grams)
                    put("kcalPer100g", ing.kcalPer100g)
                    put("carbsPer100g", ing.carbsPer100g)
                    put("proteinPer100g", ing.proteinPer100g)
                    put("fatPer100g", ing.fatPer100g)
                    put("fibrePer100g", ing.fibrePer100g)
                    put("sodiumMgPer100g", ing.sodiumMgPer100g)
                    put("potassiumMgPer100g", ing.potassiumMgPer100g)
                    put("measureLabel", ing.measureLabel)
                })
            }
        })
        if (thumbnailBase64.isNotBlank()) put("thumbnailBase64", thumbnailBase64)
    }

    internal fun encodeTemplatePayload(template: DietTemplateEntity): JSONObject = JSONObject().apply {
        put("app", "Sunkita")
        put("version", PAYLOAD_VERSION)
        put("type", "template")
        put("template", JSONObject().apply {
            put("name", template.name)
            put("conditionTagsCsv", template.conditionTagsCsv)
            put("pattern", template.pattern)
            put("targetKcal", template.targetKcal)
            put("carbsPct", template.carbsPct)
            put("proteinPct", template.proteinPct)
            put("fatPct", template.fatPct)
            put("guardrailSummary", template.guardrailSummary)
            put("sodiumMaxMg", template.sodiumMaxMg)
            put("potassiumMaxMg", template.potassiumMaxMg)
            put("slotsJson", template.slotsJson)
            put("notes", template.notes)
        })
    }

    private fun drawBrandHeader(
        context: Context,
        canvas: Canvas,
        rightTop: String,
        badgeText: String,
        inkPaint: Paint,
        bodyPaint: Paint,
        divider: Paint,
    ): Float {
        runCatching {
            val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.sunkita_logo)
            if (bmp != null) {
                val h = 24f
                val w = (bmp.width.toFloat() / bmp.height.toFloat()) * h
                canvas.drawBitmap(bmp, null, RectF(MARGIN_L, 26f, MARGIN_L + w, 26f + h), null)
                bmp.recycle()
            } else {
                canvas.drawText("Sunkita", MARGIN_L, 44f, inkPaint)
            }
        }.onFailure { canvas.drawText("Sunkita", MARGIN_L, 44f, inkPaint) }

        val rightPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(rightTop, MARGIN_R, 36f, rightPaint)
        val badgeCol = if (badgeText.equals("Non-Veg", true)) COL_NONVEG else COL_PRIMARY
        canvas.drawText(badgeText, MARGIN_R, 49f, Paint(rightPaint).apply { color = badgeCol; isFakeBoldText = true })
        canvas.drawLine(MARGIN_L, 60f, MARGIN_R, 60f, divider)
        return 82f
    }

    private fun drawFooter(
        canvas: Canvas,
        settings: ClinicalSettings,
        pageNum: Int,
        smallPaint: Paint,
        divider: Paint,
    ) {
        val fy = PAGE_H - 46f
        canvas.drawLine(MARGIN_L, fy - 10f, MARGIN_R, fy - 10f, divider)
        val profileLine = buildList {
            if (settings.dietitianName.isNotBlank()) add(settings.dietitianName)
            if (settings.dietitianDesignation.isNotBlank()) add(settings.dietitianDesignation)
            if (settings.dietitianPhone.isNotBlank()) add(settings.dietitianPhone)
            if (settings.dietitianEmail.isNotBlank()) add(settings.dietitianEmail)
        }.joinToString(" · ")
        if (profileLine.isNotBlank()) {
            canvas.drawText(profileLine, MARGIN_L, fy + 2f, smallPaint)
            canvas.drawText("Importable in Sunkita · Page $pageNum", MARGIN_L, fy + 14f, smallPaint)
        } else {
            canvas.drawText("Generated by Sunkita · Open Library → Import to add this item · Page $pageNum", MARGIN_L, fy + 6f, smallPaint)
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(w)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun lastIndexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in haystack.size - needle.size downTo 0) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun Double.safeNonNeg(): Double = if (isFinite() && this >= 0.0) this else 0.0
}
