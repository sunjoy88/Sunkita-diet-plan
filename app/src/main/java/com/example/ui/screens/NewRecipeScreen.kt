package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ClinicalValidator
import com.example.data.model.FoodItemEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FilterChipPill
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import com.example.util.RecipeImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val QUICK_RECIPE_TAGS = listOf(
    "High Protein",
    "Low Carb",
    "Keto",
    "Gluten-Free",
    "Plant-Based",
    "Low Sodium",
    "Quick",
    "Meal Prep",
)

private data class RecipeIngredientDraft(
    val localId: Long,
    val name: String,
    val source: String,
    val externalId: String,
    val gramsStr: String,
    val measureLabel: String,
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val fibrePer100g: Double,
    val sodiumMgPer100g: Double,
    val potassiumMgPer100g: Double,
) {
    val grams: Double get() = gramsStr.toDoubleOrNull() ?: 0.0
    val factor: Double get() = grams.coerceAtLeast(0.0) / 100.0
    val kcal: Double get() = kcalPer100g * factor
    val carbsG: Double get() = carbsPer100g * factor
    val proteinG: Double get() = proteinPer100g * factor
    val fatG: Double get() = fatPer100g * factor
    val fibreG: Double get() = fibrePer100g * factor
    val sodiumMg: Double get() = sodiumMgPer100g * factor
    val potassiumMg: Double get() = potassiumMgPer100g * factor
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewRecipeScreen(
    recipeId: Long,
    foods: List<FoodItemEntity>,
    isSyncing: Boolean,
    viewModel: SunkitaViewModel,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val usdaResults by viewModel.usdaResults.collectAsStateWithLifecycle()
    val isSearchingUsda by viewModel.isSearchingUsda.collectAsStateWithLifecycle()
    val usdaError by viewModel.usdaError.collectAsStateWithLifecycle()

    var currentRecipeId by remember { mutableLongStateOf(if (recipeId > 0L) recipeId else 0L) }
    var existingSource by remember { mutableStateOf(RecipeSources.CUSTOM) }
    var existingSourceUrl by remember { mutableStateOf("") }
    var isDraftOrigin by remember { mutableStateOf(recipeId <= 0L) }
    var isLoaded by remember { mutableStateOf(false) }
    var isDirty by remember { mutableStateOf(false) }
    var savedOrDiscarded by remember { mutableStateOf(false) }

    var dishName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Veg") }
    var portionStr by remember { mutableStateOf("") }
    var yieldStr by remember { mutableStateOf("") }
    var servingsStr by remember { mutableStateOf("1") }
    var preparationNotes by remember { mutableStateOf("") }
    var methodSteps by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf("") }
    var selectedTags by remember { mutableStateOf(emptySet<String>()) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    var ingredientSearch by remember { mutableStateOf("") }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var nextId by remember { mutableLongStateOf(1L) }
    var showErrors by remember { mutableStateOf(false) }

    val ingredients = remember { mutableStateListOf<RecipeIngredientDraft>() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = RecipeImageStore.importFromPhotoPickerUri(context, uri)
                res.onSuccess { newPath ->
                    if (imagePath.isNotBlank() && imagePath != newPath) {
                        RecipeImageStore.deleteImage(context, imagePath)
                    }
                    imagePath = newPath
                    isDirty = true
                }.onFailure { err ->
                    viewModel.showMessage(err.message ?: "Could not load selected photo.")
                }
            }
        }
    }

    val dishBitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
        value = if (imagePath.isNotBlank()) {
            withContext(Dispatchers.IO) { RecipeImageStore.loadBitmap(context, imagePath, 720) }
        } else null
    }

    LaunchedEffect(recipeId) {
        viewModel.clearUsdaSearchState()
        if (recipeId > 0L) {
            viewModel.getRecipeById(recipeId)?.let { rec ->
                currentRecipeId = rec.id
                existingSource = rec.source
                existingSourceUrl = rec.sourceUrl
                isDraftOrigin = rec.isDraft
                dishName = rec.name
                category = rec.category
                portionStr = if (rec.portionGrams > 0) rec.portionGrams.toString() else ""
                yieldStr = if (rec.cookedYieldGrams > 0.0) ClinicalValidator.formatClinicalNumber(rec.cookedYieldGrams) else ""
                servingsStr = rec.servings.coerceAtLeast(1).toString()
                preparationNotes = rec.preparationNotes
                methodSteps = rec.methodSteps
                imagePath = rec.imagePath
                selectedTags = rec.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            }
            val savedIngredients = viewModel.getIngredientsForRecipe(recipeId)
            ingredients.clear()
            savedIngredients.forEach { ing ->
                ingredients.add(
                    RecipeIngredientDraft(
                        localId = nextId++,
                        name = ing.foodName,
                        source = ing.source,
                        externalId = ing.externalId,
                        gramsStr = ClinicalValidator.formatClinicalNumber(ing.grams),
                        measureLabel = ing.measureLabel,
                        kcalPer100g = ing.kcalPer100g,
                        carbsPer100g = ing.carbsPer100g,
                        proteinPer100g = ing.proteinPer100g,
                        fatPer100g = ing.fatPer100g,
                        fibrePer100g = ing.fibrePer100g,
                        sodiumMgPer100g = ing.sodiumMgPer100g,
                        potassiumMgPer100g = ing.potassiumMgPer100g,
                    ),
                )
            }
        }
        isLoaded = true
    }

    val rawWeight = ingredients.sumOf { it.grams }
    val rawKcal = ingredients.sumOf { it.kcal }
    val rawCarbs = ingredients.sumOf { it.carbsG }
    val rawProtein = ingredients.sumOf { it.proteinG }
    val rawFat = ingredients.sumOf { it.fatG }
    val rawFibre = ingredients.sumOf { it.fibreG }
    val rawSodium = ingredients.sumOf { it.sodiumMg }
    val rawPotassium = ingredients.sumOf { it.potassiumMg }

    val yieldG = yieldStr.toDoubleOrNull() ?: 0.0
    val effectiveYieldG = when {
        yieldG > 0.0 -> yieldG
        rawWeight > 0.0 -> rawWeight
        else -> 100.0
    }
    val factor100 = 100.0 / effectiveYieldG
    val servingsCount = (servingsStr.toIntOrNull() ?: 1).coerceIn(1, 24)

    fun buildRecipeEntities(isDraftFlag: Boolean): Pair<RecipeEntity, List<RecipeIngredientEntity>> {
        val summary = if (ingredients.isNotEmpty()) {
            "Ingredients: " + ingredients.joinToString(" + ") {
                "${it.name.substringBefore(" (")} ${ClinicalValidator.formatClinicalNumber(it.grams)} g"
            }
        } else ""
        val portionInt = portionStr.toIntOrNull()?.takeIf { it > 0 }
            ?: (effectiveYieldG / servingsCount).roundToInt().coerceAtLeast(1)
        val rec = RecipeEntity(
            id = currentRecipeId,
            name = dishName.trim().ifBlank { if (isDraftFlag) "Untitled Recipe Draft" else "" },
            category = category,
            portionGrams = portionInt,
            rawIngredientsSummary = summary,
            cookedYieldGrams = effectiveYieldG,
            kcalPer100g = rawKcal * factor100,
            carbsPer100g = rawCarbs * factor100,
            proteinPer100g = rawProtein * factor100,
            fatPer100g = rawFat * factor100,
            fibrePer100g = rawFibre * factor100,
            sodiumMgPer100g = rawSodium * factor100,
            potassiumMgPer100g = rawPotassium * factor100,
            isDraft = isDraftFlag,
            preparationNotes = preparationNotes.trim(),
            methodSteps = methodSteps.trim(),
            imagePath = imagePath,
            tagsCsv = selectedTags.joinToString(","),
            source = existingSource,
            sourceUrl = existingSourceUrl,
            servings = servingsCount,
            updatedAtMillis = System.currentTimeMillis(),
        )
        val ings = ingredients.map { ing ->
            RecipeIngredientEntity(
                recipeId = currentRecipeId,
                foodName = ing.name,
                source = ing.source,
                externalId = ing.externalId,
                grams = ing.grams.coerceAtLeast(0.0),
                kcalPer100g = ing.kcalPer100g,
                carbsPer100g = ing.carbsPer100g,
                proteinPer100g = ing.proteinPer100g,
                fatPer100g = ing.fatPer100g,
                fibrePer100g = ing.fibrePer100g,
                sodiumMgPer100g = ing.sodiumMgPer100g,
                potassiumMgPer100g = ing.potassiumMgPer100g,
                measureLabel = ing.measureLabel,
            )
        }
        return rec to ings
    }

    fun hasMeaningfulContent(): Boolean =
        dishName.isNotBlank() ||
            ingredients.isNotEmpty() ||
            preparationNotes.isNotBlank() ||
            methodSteps.isNotBlank() ||
            imagePath.isNotBlank() ||
            selectedTags.isNotEmpty()

    fun autoSaveDraftNow(silent: Boolean) {
        if (!isLoaded || savedOrDiscarded || !isDirty || !hasMeaningfulContent()) return
        val (rec, ings) = buildRecipeEntities(isDraftFlag = true)
        viewModel.saveRecipeDraft(rec, ings, silent = silent) { savedId ->
            currentRecipeId = savedId
            isDraftOrigin = true
        }
        isDirty = false
    }

    fun exitWithAutoSave(action: () -> Unit) {
        if (!savedOrDiscarded && isDirty && hasMeaningfulContent()) {
            val (rec, ings) = buildRecipeEntities(isDraftFlag = true)
            savedOrDiscarded = true
            viewModel.saveRecipeDraft(rec, ings, silent = false) { savedId ->
                currentRecipeId = savedId
            }
        }
        action()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                autoSaveDraftNow(silent = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler { exitWithAutoSave(onDone) }

    val hasInvalidWeight = ingredients.any { it.grams <= 0.0 || !it.grams.isFinite() || it.grams > 20_000.0 }
    val errors = remember(dishName, portionStr, yieldStr, ingredients.size, hasInvalidWeight) {
        ClinicalValidator.validateRecipe(
            name = dishName,
            portionStr = portionStr.ifBlank { (effectiveYieldG / servingsCount).roundToInt().toString() },
            yieldStr = yieldStr.ifBlank { if (rawWeight > 0.0) ClinicalValidator.formatClinicalNumber(rawWeight) else "" },
            ingredientCount = ingredients.size,
            hasInvalidIngredientWeight = hasInvalidWeight,
        )
    }

    val matchingFoods = remember(foods, ingredientSearch) {
        val q = ingredientSearch.trim().lowercase()
        val list = if (q.isEmpty()) {
            foods.take(15)
        } else {
            foods.filter {
                it.name.lowercase().contains(q) || it.aliases.lowercase().contains(q)
            }.take(20)
        }
        list
    }

    val addFoodAsIngredient: (FoodItemEntity, Boolean) -> Unit = { food, fromUsda ->
        val defaultGrams = if (food.defaultMeasureGrams in 1.0..500.0) food.defaultMeasureGrams else 100.0
        val defaultLabel = food.defaultMeasureLabel.ifBlank { "${ClinicalValidator.formatClinicalNumber(defaultGrams)} g" }
        val insertDraft: (FoodItemEntity) -> Unit = { target ->
            ingredients.add(
                RecipeIngredientDraft(
                    localId = nextId++,
                    name = target.name,
                    source = target.source,
                    externalId = target.externalId,
                    gramsStr = ClinicalValidator.formatClinicalNumber(defaultGrams),
                    measureLabel = defaultLabel,
                    kcalPer100g = target.kcalPer100g,
                    carbsPer100g = target.carbsPer100g,
                    proteinPer100g = target.proteinPer100g,
                    fatPer100g = target.fatPer100g,
                    fibrePer100g = target.fibrePer100g,
                    sodiumMgPer100g = target.sodiumMgPer100g,
                    potassiumMgPer100g = target.potassiumMgPer100g,
                ),
            )
            isDirty = true
        }
        if (fromUsda) {
            scope.launch {
                val cached = viewModel.cacheUsdaFood(food)
                insertDraft(cached)
            }
        } else {
            insertDraft(food)
        }
        ingredientSearch = ""
        dropdownExpanded = false
        viewModel.clearUsdaSearchState()
    }

    val performSave = {
        showErrors = true
        if (errors.isNotEmpty()) {
            viewModel.showMessage(errors.values.first())
        } else {
            savedOrDiscarded = true
            isDirty = false
            val (rec, ings) = buildRecipeEntities(isDraftFlag = false)
            viewModel.saveRecipeWithIngredients(rec, ings, onDone)
        }
    }

    val performShare = {
        val (rec, ings) = buildRecipeEntities(isDraftFlag = isDraftOrigin)
        viewModel.shareRecipeEntityPdf(context, rec, ings)
    }

    val allTagOptions = remember(selectedTags) {
        (QUICK_RECIPE_TAGS + selectedTags).distinct()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = { exitWithAutoSave(onLogoClick) },
            onSyncClick = { exitWithAutoSave(onSyncClick) },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        onClick = { exitWithAutoSave(onDone) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        modifier = Modifier.size(48.dp).testTag("recipe_back_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = when {
                            recipeId > 0L && isDraftOrigin -> "Edit Draft"
                            recipeId > 0L -> "Edit Recipe"
                            else -> "New Recipe"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = performShare,
                        modifier = Modifier.testTag("recipe_share_top_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share recipe PDF",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Button(
                        onClick = performSave,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.height(48.dp).testTag("recipe_save_top_button"),
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }

            // Picture & Dish Details Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Dish Picture Picker (Zero-permission Photo Picker)
                    if (dishBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SunkitaColors.semantic.surfaceContainer),
                        ) {
                            Image(
                                bitmap = dishBitmap!!.asImageBitmap(),
                                contentDescription = "Completed dish picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_pick_photo_button"),
                        ) {
                            Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (dishBitmap != null) "Change Picture" else "Add Dish Picture")
                        }
                        if (imagePath.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    RecipeImageStore.deleteImage(context, imagePath)
                                    imagePath = ""
                                    isDirty = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("recipe_remove_photo_button"),
                            ) {
                                Text("Remove", color = SunkitaColors.semantic.error)
                            }
                        }
                    }

                    ClinicalTextField(
                        label = "Dish Name",
                        value = dishName,
                        placeholder = "e.g., Chicken Avocado Cherry Tomato Bowl",
                        onValueChange = { dishName = it; isDirty = true },
                        errorText = if (showErrors) errors["name"] else null,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalDropdownField(
                            label = "Category",
                            selected = category,
                            options = listOf("Veg", "Non-Veg", "Vegan"),
                            onSelected = { category = it; isDirty = true },
                            modifier = Modifier.weight(1.2f),
                        )
                        ClinicalNumberField(
                            label = "Servings",
                            value = servingsStr,
                            onValueChange = { servingsStr = it; isDirty = true },
                            allowDecimal = false,
                            modifier = Modifier.weight(0.8f),
                        )
                        ClinicalNumberField(
                            label = "Portion (g)",
                            value = portionStr,
                            onValueChange = { portionStr = it; isDirty = true },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["portion"] else null,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Tags
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Surface(
                                onClick = { showAddTagDialog = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("recipe_add_tag_button"),
                            ) {
                                Text(
                                    text = "+ Custom Tag",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            allTagOptions.forEach { tag ->
                                FilterChipPill(
                                    label = tag,
                                    selected = tag in selectedTags,
                                    onClick = {
                                        selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                                        isDirty = true
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 1. Ingredients Searchable Dropdown & Macro Calculation
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("1. Ingredients", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "${ingredients.size} added",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = ingredientSearch,
                        onValueChange = {
                            ingredientSearch = it
                            dropdownExpanded = true
                        },
                        placeholder = { Text("Select ingredient (cherry tomato, chicken, avocado...)", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                        trailingIcon = {
                            IconButton(onClick = { dropdownExpanded = !dropdownExpanded }) {
                                Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Toggle ingredient dropdown")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SunkitaColors.semantic.border,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("recipe_ingredient_search"),
                    )

                    if (dropdownExpanded) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                if (matchingFoods.isEmpty()) {
                                    Text(
                                        text = "No offline foods matched. Try Search USDA Live below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                } else {
                                    matchingFoods.forEachIndexed { idx, food ->
                                        if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { addFoodAsIngredient(food, false) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = food.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "${food.kcalPer100g.roundToInt()} kcal · C ${"%.1f".format(food.carbsPer100g)} · P ${"%.1f".format(food.proteinPer100g)} · F ${"%.1f".format(food.fatPer100g)} /100 g",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            FoodStateBadge(food.state)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${foods.size} offline foods ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { viewModel.searchUsdaLive(ingredientSearch) },
                            enabled = ingredientSearch.trim().length >= 2 && !isSearchingUsda,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp).testTag("recipe_search_usda_button"),
                        ) {
                            if (isSearchingUsda) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Search USDA Live", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (!usdaError.isNullOrBlank()) {
                        Text(usdaError!!, style = MaterialTheme.typography.labelSmall, color = SunkitaColors.semantic.error)
                    }

                    usdaResults.take(5).forEach { food ->
                        Surface(
                            onClick = { addFoodAsIngredient(food, true) },
                            shape = RoundedCornerShape(8.dp),
                            color = SunkitaColors.semantic.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("+ ${food.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Text("USDA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    if (showErrors && errors["ingredients"] != null) {
                        Text(errors["ingredients"]!!, style = MaterialTheme.typography.labelSmall, color = SunkitaColors.semantic.error)
                    }

                    if (ingredients.isEmpty()) {
                        Text(
                            text = "Tap the dropdown above to select ingredients and enter quantities for live macro calculation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ingredients.forEachIndexed { idx, ing ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ing.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        text = "${ing.kcal.roundToInt()} kcal · C ${"%.1f".format(ing.carbsG)} · P ${"%.1f".format(ing.proteinG)} · F ${"%.1f".format(ing.fatG)} g",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                ClinicalNumberField(
                                    label = "",
                                    value = ing.gramsStr,
                                    onValueChange = { updated ->
                                        ingredients[idx] = ing.copy(gramsStr = updated)
                                        isDirty = true
                                    },
                                    allowDecimal = true,
                                    errorText = if (showErrors && ing.grams <= 0.0) ">0 g" else null,
                                    modifier = Modifier.width(82.dp),
                                )
                                Text("g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                                IconButton(
                                    onClick = {
                                        ingredients.removeAt(idx)
                                        isDirty = true
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.cd_delete_item),
                                        tint = SunkitaColors.semantic.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Live Approximate Macros Visual Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MacroDonutRingChart(
                                totalKcal = (rawKcal / servingsCount).roundToInt(),
                                carbsG = rawCarbs / servingsCount,
                                proteinG = rawProtein / servingsCount,
                                fatG = rawFat / servingsCount,
                                fibreG = rawFibre / servingsCount,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Approx. per serving ($servingsCount)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${(rawKcal / servingsCount).roundToInt()} kcal · P ${"%.1f".format(rawProtein / servingsCount)} g",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "C ${"%.1f".format(rawCarbs / servingsCount)} g · F ${"%.1f".format(rawFat / servingsCount)} g · Fib ${"%.1f".format(rawFibre / servingsCount)} g",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Batch total: ${ClinicalValidator.formatClinicalNumber(rawWeight)} g (${rawKcal.roundToInt()} kcal)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    ClinicalNumberField(
                        label = "Final Cooked Weight / Yield (g)",
                        value = yieldStr,
                        onValueChange = { yieldStr = it; isDirty = true },
                        allowDecimal = true,
                        errorText = if (showErrors) errors["yield"] else null,
                    )
                }
            }

            // 2. Preparation (Pre-prep instructions)
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Preparation", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = preparationNotes,
                        onValueChange = { preparationNotes = it; isDirty = true },
                        placeholder = { Text("Pre-prep instructions (e.g., marinate chicken, halve cherry tomatoes, finely chop green chilli...)", style = MaterialTheme.typography.bodySmall) },
                        minLines = 3,
                        maxLines = 8,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SunkitaColors.semantic.border,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("recipe_preparation_input"),
                    )
                }
            }

            // 3. Method (Cooking instructions)
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3. Method", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = methodSteps,
                        onValueChange = { methodSteps = it; isDirty = true },
                        placeholder = { Text("Step-by-step instructions on how to cook and assemble the dish...", style = MaterialTheme.typography.bodySmall) },
                        minLines = 5,
                        maxLines = 14,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SunkitaColors.semantic.border,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("recipe_method_input"),
                    )
                }
            }

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showDiscardDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_discard_button"),
                ) {
                    Text("Discard", color = SunkitaColors.semantic.error)
                }
                Button(
                    onClick = performSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(2f).height(48.dp).testTag("recipe_save_bottom_button"),
                ) {
                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddTagDialog) {
        var customTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Custom Tag", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalTextField(
                    label = "Tag",
                    value = customTag,
                    placeholder = "e.g., Post-Workout, PCOS-Friendly",
                    onValueChange = { customTag = it },
                )
            },
            dismissButton = { OutlinedButton(onClick = { showAddTagDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val cleaned = customTag.trim().replace(",", " ")
                    if (cleaned.isNotEmpty()) {
                        selectedTags = selectedTags + cleaned
                        isDirty = true
                    }
                    showAddTagDialog = false
                }) { Text("Add") }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Discard changes?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = if (currentRecipeId > 0L && isDraftOrigin) {
                        "This recipe draft will be permanently removed."
                    } else {
                        "Unsaved edits will be discarded."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = { OutlinedButton(onClick = { showDiscardDialog = false }) { Text("Keep Editing") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                    onClick = {
                        showDiscardDialog = false
                        savedOrDiscarded = true
                        isDirty = false
                        if (currentRecipeId > 0L && isDraftOrigin) {
                            viewModel.deleteRecipe(context, currentRecipeId)
                        }
                        onDone()
                    },
                ) { Text("Discard", color = Color.White) }
            },
        )
    }
}
