package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FoodItemEntity
import com.example.data.model.RecipeEntity
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

private data class RecipeIngredientDraft(
    val id: Long,
    val name: String,
    val source: String,
    val grams: Double,
    val kcal: Double,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val fibreG: Double,
    val sodiumMg: Double,
    val potassiumMg: Double,
)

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
    var dishName by remember { mutableStateOf("Palak Paneer (Home)") }
    var category by remember { mutableStateOf("Veg") }
    var portionStr by remember { mutableStateOf("150") }
    var yieldStr by remember { mutableStateOf("450") }
    var ingredientSearch by remember { mutableStateOf("") }
    var nextId by remember { mutableStateOf(100L) }

    val ingredients = remember {
        mutableStateListOf(
            RecipeIngredientDraft(1L, "Spinach (Palak)", "IFCT", 200.0, 52.0, 7.2, 5.8, 0.7, 4.8, 158.0, 1116.0),
            RecipeIngredientDraft(2L, "Paneer (Cow Milk)", "IFCT", 100.0, 265.0, 1.8, 18.3, 20.8, 0.0, 22.0, 98.0),
            RecipeIngredientDraft(3L, "Cooking Oil", "IFCT", 10.0, 90.0, 0.0, 0.0, 10.0, 0.0, 0.0, 0.0),
        )
    }

    LaunchedEffect(recipeId) {
        if (recipeId > 0L) {
            viewModel.getRecipeById(recipeId)?.let { rec ->
                dishName = rec.name
                category = rec.category
                portionStr = rec.portionGrams.toString()
                yieldStr = rec.cookedYieldGrams.roundToInt().toString()
            }
        }
    }

    val rawWeight = ingredients.sumOf { it.grams }
    val rawKcal = ingredients.sumOf { it.kcal }
    val rawCarbs = ingredients.sumOf { it.carbsG }
    val rawProtein = ingredients.sumOf { it.proteinG }
    val rawFat = ingredients.sumOf { it.fatG }
    val rawFibre = ingredients.sumOf { it.fibreG }
    val rawSodium = ingredients.sumOf { it.sodiumMg }
    val rawPotassium = ingredients.sumOf { it.potassiumMg }

    val yieldG = (yieldStr.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
    val factor100 = 100.0 / yieldG

    val matchingRawFoods = remember(foods, ingredientSearch) {
        val q = ingredientSearch.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else foods.filter { it.state == "RAW" && (it.name.lowercase().contains(q) || it.aliases.lowercase().contains(q)) }.take(4)
    }

    val performSave = {
        val summary = "Raw: " + ingredients.joinToString(" + ") { "${it.name.substringBefore(" (")} ${it.grams.roundToInt()} g" }
        val entity = RecipeEntity(
            id = if (recipeId > 0L) recipeId else 0L,
            name = dishName.ifBlank { "Custom Recipe" },
            category = category,
            portionGrams = portionStr.toIntOrNull() ?: 150,
            rawIngredientsSummary = summary,
            cookedYieldGrams = yieldG,
            kcalPer100g = rawKcal * factor100,
            carbsPer100g = rawCarbs * factor100,
            proteinPer100g = rawProtein * factor100,
            fatPer100g = rawFat * factor100,
            fibrePer100g = rawFibre * factor100,
            sodiumMgPer100g = rawSodium * factor100,
            potassiumMgPer100g = rawPotassium * factor100,
        )
        viewModel.saveRecipe(entity, onDone)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = onLogoClick,
            onSyncClick = onSyncClick,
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onDone,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    ) {
                        Box(modifier = Modifier.padding(10.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = if (recipeId > 0L) "Edit Recipe" else "New Recipe",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = performSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.height(48.dp).testTag("recipe_save_top_button"),
                ) { Text(stringResource(R.string.action_save)) }
            }

            // Dish Details Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClinicalTextField("Dish Name", dishName, "Enter dish name", { dishName = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalDropdownField("Category", category, listOf("Veg", "Non-Veg", "Vegan"), { category = it }, Modifier.weight(1f))
                        ClinicalNumberField("Portion (gms)", portionStr, { portionStr = it }, Modifier.weight(1f))
                    }
                }
            }

            // Raw Ingredients Builder Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ingredients", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        FoodStateBadge("RAW")
                    }

                    OutlinedTextField(
                        value = ingredientSearch,
                        onValueChange = { ingredientSearch = it },
                        placeholder = { Text("Add raw ingredient (palak, paneer, oil, tomato)", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SunkitaColors.semantic.border,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    matchingRawFoods.forEach { food ->
                        Surface(
                            onClick = {
                                val g = 50.0
                                val f = g / 100.0
                                ingredients.add(
                                    RecipeIngredientDraft(
                                        id = nextId++,
                                        name = food.name,
                                        source = food.source,
                                        grams = g,
                                        kcal = food.kcalPer100g * f,
                                        carbsG = food.carbsPer100g * f,
                                        proteinG = food.proteinPer100g * f,
                                        fatG = food.fatPer100g * f,
                                        fibreG = food.fibrePer100g * f,
                                        sodiumMg = food.sodiumMgPer100g * f,
                                        potassiumMg = food.potassiumMgPer100g * f,
                                    ),
                                )
                                ingredientSearch = ""
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("+ ${food.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("50 g raw", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }

                    ingredients.forEach { ing ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(ing.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = SunkitaColors.semantic.surfaceDim,
                                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                        ) {
                                            Text(
                                                text = ing.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${ing.grams.roundToInt()} g raw · ${ing.kcal.roundToInt()} kcal",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { ingredients.remove(ing) }) {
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

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunkitaColors.semantic.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Raw Batch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${rawWeight.roundToInt()} g · ${rawKcal.roundToInt()} kcal",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Cooked Yield & Per-100g Output Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Yield", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        FoodStateBadge("COOKED")
                    }

                    ClinicalNumberField("Final Cooked Weight (g)", yieldStr, { yieldStr = it })

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Saved Profile (Per 100 g COOKED)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "${(rawKcal * factor100).roundToInt()} kcal · C ${"%.1f".format(rawCarbs * factor100)} g · P ${"%.1f".format(rawProtein * factor100)} g · F ${"%.1f".format(rawFat * factor100)} g",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = performSave,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("recipe_save_bottom_button"),
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
