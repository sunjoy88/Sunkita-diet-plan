package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DietTemplateEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.ui.components.FilterChipPill
import com.example.ui.components.MacroSplitBar
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import com.example.util.ImportedLibraryPayload
import com.example.util.RecipeImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    templates: List<DietTemplateEntity>,
    recipes: List<RecipeEntity>,
    initialTab: String = "templates",
    isSyncing: Boolean,
    loadIngredientsForRecipe: suspend (Long) -> List<RecipeIngredientEntity> = { emptyList() },
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNewTemplate: () -> Unit,
    onEditTemplate: (Long) -> Unit,
    onCopyTemplate: (DietTemplateEntity) -> Unit,
    onApplyTemplate: (DietTemplateEntity) -> Unit,
    onShareTemplatePdf: (DietTemplateEntity) -> Unit = {},
    onDeleteTemplate: (Long) -> Unit = {},
    onNewRecipe: () -> Unit,
    onEditRecipe: (Long) -> Unit,
    onUseRecipe: (RecipeEntity) -> Unit,
    onUseScaledRecipe: (RecipeEntity, Double, String) -> Unit = { r, _, _ -> onUseRecipe(r) },
    onSaveScaledRecipeCopy: (RecipeEntity, List<RecipeIngredientEntity>, Int) -> Unit = { _, _, _ -> },
    onShareRecipePdf: (Long) -> Unit = {},
    onDeleteRecipe: (Long) -> Unit = {},
    onImportPdf: (uri: Uri, onPreview: (ImportedLibraryPayload) -> Unit) -> Unit = { _, _ -> },
    onConfirmImport: (payload: ImportedLibraryPayload, onComplete: (String) -> Unit) -> Unit = { _, _ -> },
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var templateFilter by remember { mutableStateOf("All") }

    var recipeCategoryFilter by remember { mutableStateOf("All") }
    var recipeSourceFilter by remember { mutableStateOf("All") }
    var recipeTagFilter by remember { mutableStateOf("All") }

    var selectedRecipeForDetail by remember { mutableStateOf<RecipeEntity?>(null) }
    var pendingImportPayload by remember { mutableStateOf<ImportedLibraryPayload?>(null) }
    var deleteTemplateTarget by remember { mutableStateOf<DietTemplateEntity?>(null) }
    var deleteRecipeTarget by remember { mutableStateOf<RecipeEntity?>(null) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportPdf(uri) { payload ->
                pendingImportPayload = payload
            }
        }
    }

    val templateFilterOptions = listOf("All", "Drafts", "Diabetes", "Hypertension", "Thyroid", "CKD")
    val recipeCategoryOptions = listOf("All", "Veg", "Non-Veg", "Vegan")
    val recipeSourceOptions = listOf("All", "My Recipes", "Protein Atlas", "Drafts")

    val availableRecipeTags = remember(recipes) {
        val counts = mutableMapOf<String, Int>()
        recipes.forEach { rec ->
            rec.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        val popular = counts.entries.sortedByDescending { it.value }.map { it.key }.take(10)
        val defaults = listOf("High Protein", "Low Carb", "Keto", "Gluten-Free", "Quick")
        (listOf("All") + (popular + defaults).distinct())
    }

    val filteredTemplates = remember(templates, searchQuery, templateFilter) {
        val q = searchQuery.trim().lowercase()
        templates.filter { tpl ->
            val filterOk = when (templateFilter) {
                "All" -> true
                "Drafts" -> tpl.isDraft
                else -> tpl.conditionTagsCsv.contains(templateFilter, ignoreCase = true)
            }
            val textOk = q.isEmpty() ||
                tpl.name.lowercase().contains(q) ||
                tpl.conditionTagsCsv.lowercase().contains(q) ||
                tpl.notes.lowercase().contains(q)
            filterOk && textOk
        }
    }

    val filteredRecipes = remember(recipes, searchQuery, recipeCategoryFilter, recipeSourceFilter, recipeTagFilter) {
        val q = searchQuery.trim().lowercase()
        recipes.filter { rec ->
            val catOk = recipeCategoryFilter == "All" || rec.category.equals(recipeCategoryFilter, ignoreCase = true)
            val srcOk = when (recipeSourceFilter) {
                "All" -> true
                "My Recipes" -> rec.source == RecipeSources.CUSTOM || rec.source == RecipeSources.IMPORTED
                "Protein Atlas" -> rec.source == RecipeSources.PROTEIN_ATLAS
                "Drafts" -> rec.isDraft
                else -> true
            }
            val tagOk = recipeTagFilter == "All" || rec.tagsCsv.split(",").any {
                it.trim().equals(recipeTagFilter, ignoreCase = true)
            }
            val textOk = q.isEmpty() ||
                rec.name.lowercase().contains(q) ||
                rec.rawIngredientsSummary.lowercase().contains(q) ||
                rec.tagsCsv.lowercase().contains(q)
            catOk && srcOk && tagOk && textOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = onLogoClick,
            onSyncClick = onSyncClick,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.nav_library),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp).testTag("library_import_pdf_button"),
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { if (activeTab == "templates") onNewTemplate() else onNewRecipe() },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp).testTag("library_new_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("New", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Segmented Toggle
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SunkitaColors.semantic.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        "templates" to "Templates (${templates.size})",
                        "recipes" to "Recipes (${recipes.size})",
                    ).forEach { (key, label) ->
                        val selected = activeTab == key
                        Surface(
                            onClick = { activeTab = key },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("library_tab_$key"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, SunkitaColors.semantic.border) else null,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Search Input
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search templates, recipes, ingredients, or tags", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = SunkitaColors.semantic.border,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
                )
            }

            if (activeTab == "templates") {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(templateFilterOptions) { tag ->
                            FilterChipPill(
                                label = tag,
                                selected = templateFilter == tag,
                                onClick = { templateFilter = tag },
                            )
                        }
                    }
                }

                if (filteredTemplates.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            isFirstLaunch = templates.isEmpty(),
                            message = if (templates.isEmpty()) {
                                "No templates saved yet. Create a reusable template or import a shared Sunkita PDF."
                            } else {
                                stringResource(R.string.empty_library_message)
                            },
                            actionLabel = if (templates.isEmpty()) "New Template" else null,
                            onAction = onNewTemplate,
                        )
                    }
                } else {
                    items(filteredTemplates, key = { "tpl_${it.id}" }) { tpl ->
                        TemplateCard(
                            template = tpl,
                            onCopy = { onCopyTemplate(tpl) },
                            onEdit = { onEditTemplate(tpl.id) },
                            onShare = { onShareTemplatePdf(tpl) },
                            onDelete = { deleteTemplateTarget = tpl },
                            onApply = { onApplyTemplate(tpl) },
                        )
                    }
                }
            } else {
                // Recipe Filters: Category + Source + Tags
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recipeCategoryOptions) { cat ->
                                FilterChipPill(
                                    label = cat,
                                    selected = recipeCategoryFilter == cat,
                                    onClick = { recipeCategoryFilter = cat },
                                    modifier = Modifier.testTag("recipe_cat_${cat.lowercase()}"),
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recipeSourceOptions) { src ->
                                FilterChipPill(
                                    label = src,
                                    selected = recipeSourceFilter == src,
                                    onClick = { recipeSourceFilter = src },
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(availableRecipeTags) { tag ->
                                FilterChipPill(
                                    label = if (tag == "All") "All Tags" else tag,
                                    selected = recipeTagFilter == tag,
                                    onClick = { recipeTagFilter = tag },
                                )
                            }
                        }
                    }
                }

                if (filteredRecipes.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            isFirstLaunch = recipes.isEmpty(),
                            message = if (recipes.isEmpty()) {
                                "No recipes saved yet. Build a cooked dish or import a shared Sunkita PDF."
                            } else {
                                stringResource(R.string.empty_library_message)
                            },
                            actionLabel = if (recipes.isEmpty()) "New Recipe" else null,
                            onAction = onNewRecipe,
                        )
                    }
                } else {
                    items(filteredRecipes, key = { "rec_${it.id}" }) { rec ->
                        RecipeCard(
                            recipe = rec,
                            onOpenDetails = { selectedRecipeForDetail = rec },
                            onEdit = { onEditRecipe(rec.id) },
                            onShare = { onShareRecipePdf(rec.id) },
                            onDelete = { deleteRecipeTarget = rec },
                            onUse = { onUseRecipe(rec) },
                        )
                    }
                }
            }
        }
    }

    // Recipe Detail & Calorie-Goal Scaler Sheet
    val detailRecipe = selectedRecipeForDetail
    if (detailRecipe != null) {
        RecipeDetailSheet(
            recipe = detailRecipe,
            loadIngredients = loadIngredientsForRecipe,
            onDismiss = { selectedRecipeForDetail = null },
            onEdit = {
                selectedRecipeForDetail = null
                onEditRecipe(detailRecipe.id)
            },
            onSharePdf = { onShareRecipePdf(detailRecipe.id) },
            onSaveScaledCopy = { ings, targetKcal ->
                selectedRecipeForDetail = null
                onSaveScaledRecipeCopy(detailRecipe, ings, targetKcal)
            },
            onAddScaledToPlan = { scaleFactor, label ->
                selectedRecipeForDetail = null
                onUseScaledRecipe(detailRecipe, scaleFactor, label)
            },
        )
    }

    // Import Confirmation Preview Dialog
    val payload = pendingImportPayload
    if (payload != null) {
        AlertDialog(
            onDismissRequest = { pendingImportPayload = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = when (payload) {
                        is ImportedLibraryPayload.RecipePayload -> "Import Recipe?"
                        is ImportedLibraryPayload.TemplatePayload -> "Import Template?"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (payload) {
                        is ImportedLibraryPayload.RecipePayload -> {
                            Text(payload.recipe.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text("Category: ${payload.recipe.category} · ${payload.ingredients.size} ingredients", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (payload.recipe.tagsCsv.isNotBlank()) {
                                Text("Tags: ${payload.recipe.tagsCsv.replace(",", ", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "Per 100 g: ${payload.recipe.kcalPer100g.roundToInt()} kcal · P ${"%.1f".format(payload.recipe.proteinPer100g)} g · C ${"%.1f".format(payload.recipe.carbsPer100g)} g · F ${"%.1f".format(payload.recipe.fatPer100g)} g",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        is ImportedLibraryPayload.TemplatePayload -> {
                            Text(payload.template.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text("${payload.template.pattern} · ${payload.template.targetKcal} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("C ${payload.template.carbsPct}% · P ${payload.template.proteinPct}% · F ${payload.template.fatPct}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(payload.template.guardrailSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        text = "SHA-256 signature verified. This item will be added to your offline Library.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SunkitaColors.semantic.success,
                    )
                }
            },
            dismissButton = { OutlinedButton(onClick = { pendingImportPayload = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val toSave = payload
                        pendingImportPayload = null
                        onConfirmImport(toSave) { targetTab -> activeTab = targetTab }
                    },
                    modifier = Modifier.testTag("confirm_import_library_button"),
                ) { Text("Import") }
            },
        )
    }

    // Delete Confirmations
    val tplToDelete = deleteTemplateTarget
    if (tplToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTemplateTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Template?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Remove \"${tplToDelete.name}\" from your Library?", style = MaterialTheme.typography.bodySmall) },
            dismissButton = { OutlinedButton(onClick = { deleteTemplateTarget = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                    onClick = {
                        deleteTemplateTarget = null
                        onDeleteTemplate(tplToDelete.id)
                    },
                ) { Text("Delete", color = Color.White) }
            },
        )
    }

    val recToDelete = deleteRecipeTarget
    if (recToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteRecipeTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete Recipe?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Remove \"${recToDelete.name}\" from your Library?", style = MaterialTheme.typography.bodySmall) },
            dismissButton = { OutlinedButton(onClick = { deleteRecipeTarget = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                    onClick = {
                        deleteRecipeTarget = null
                        onDeleteRecipe(recToDelete.id)
                    },
                ) { Text("Delete", color = Color.White) }
            },
        )
    }
}

@Composable
private fun TemplateCard(
    template: DietTemplateEntity,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onApply: () -> Unit,
) {
    val isVeg = template.pattern.equals("Veg", true) || template.pattern.equals("Vegan", true)
    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(template.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "%,d kcal · %s".format(template.targetKcal, template.guardrailSummary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (template.isDraft) {
                        StatusPill(
                            text = "Draft",
                            containerColor = Color(0xFFFFF3E0),
                            contentColor = Color(0xFFB45309),
                        )
                    } else if (template.source == RecipeSources.IMPORTED) {
                        StatusPill(
                            text = "Imported",
                            containerColor = SunkitaColors.semantic.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = template.pattern,
                        containerColor = if (isVeg) MaterialTheme.colorScheme.primaryContainer else SunkitaColors.semantic.surfaceContainer,
                        contentColor = if (isVeg) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroSplitBar(carbsPct = template.carbsPct, proteinPct = template.proteinPct, fatPct = template.fatPct)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MacroDotLabel("Carbs ${template.carbsPct}%", MaterialTheme.colorScheme.primary)
                    MacroDotLabel("Protein ${template.proteinPct}%", SunkitaColors.semantic.accent)
                    MacroDotLabel("Fat ${template.fatPct}%", MaterialTheme.colorScheme.secondary)
                }
            }

            HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onShare) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share template PDF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete template", tint = SunkitaColors.semantic.error, modifier = Modifier.size(18.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionPill(stringResource(R.string.action_copy), onCopy)
                    SmallActionPill(stringResource(R.string.action_edit), onEdit)
                    Surface(onClick = onApply, shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            text = stringResource(R.string.action_apply),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeCard(
    recipe: RecipeEntity,
    onOpenDetails: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onUse: () -> Unit,
) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = recipe.imagePath) {
        value = if (recipe.imagePath.isNotBlank()) {
            withContext(Dispatchers.IO) { RecipeImageStore.loadBitmap(context, recipe.imagePath, 240) }
        } else null
    }
    val tags = remember(recipe.tagsCsv) {
        recipe.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(4)
    }
    val isVeg = recipe.category.equals("Veg", true) || recipe.category.equals("Vegan", true)
    val servingFactor = recipe.portionGrams.coerceAtLeast(1) / 100.0

    SunkitaCard {
        Column(
            modifier = Modifier.clickable { onOpenDetails() },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = recipe.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(recipe.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            text = recipe.category,
                            containerColor = if (isVeg) MaterialTheme.colorScheme.primaryContainer else Color(0xFFFBEDE8),
                            contentColor = if (isVeg) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFFA8422D),
                        )
                        if (recipe.isDraft) {
                            StatusPill(
                                text = "Draft",
                                containerColor = Color(0xFFFFF3E0),
                                contentColor = Color(0xFFB45309),
                            )
                        } else if (recipe.source == RecipeSources.PROTEIN_ATLAS) {
                            StatusPill(
                                text = "Protein Atlas",
                                containerColor = SunkitaColors.semantic.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        } else if (recipe.source == RecipeSources.IMPORTED) {
                            StatusPill(
                                text = "Imported",
                                containerColor = SunkitaColors.semantic.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SunkitaColors.semantic.surfaceDim,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceDim,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Serving (${recipe.portionGrams} g): ${(recipe.kcalPer100g * servingFactor).roundToInt()} kcal · P ${"%.1f".format(recipe.proteinPer100g * servingFactor)} g · C ${"%.1f".format(recipe.carbsPer100g * servingFactor)} g · F ${"%.1f".format(recipe.fatPer100g * servingFactor)} g",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (recipe.rawIngredientsSummary.isNotBlank()) {
                        Text(
                            text = recipe.rawIngredientsSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
            }

            HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onShare) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share recipe PDF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete recipe", tint = SunkitaColors.semantic.error, modifier = Modifier.size(18.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionPill("Scale", onOpenDetails)
                    SmallActionPill(stringResource(R.string.action_edit), onEdit)
                    Surface(onClick = onUse, shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            text = stringResource(R.string.action_use),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallActionPill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = SunkitaColors.semantic.surfaceDim,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun MacroDotLabel(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyLibraryCard(
    isFirstLaunch: Boolean,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    SunkitaCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (isFirstLaunch) Icons.Filled.Add else Icons.Outlined.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
