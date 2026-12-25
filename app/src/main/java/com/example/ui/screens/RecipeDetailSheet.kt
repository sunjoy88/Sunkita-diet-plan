package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ClinicalValidator
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.SunkitaColors
import com.example.util.RecipeImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailSheet(
    recipe: RecipeEntity,
    loadIngredients: suspend (Long) -> List<RecipeIngredientEntity>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onSharePdf: () -> Unit,
    onSaveScaledCopy: (ingredients: List<RecipeIngredientEntity>, targetKcal: Int) -> Unit,
    onAddScaledToPlan: (scaleFactor: Double, customLabel: String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val ingredients by produceState<List<RecipeIngredientEntity>>(initialValue = emptyList(), key1 = recipe.id) {
        value = loadIngredients(recipe.id)
    }
    val dishBitmap by produceState<Bitmap?>(initialValue = null, key1 = recipe.imagePath) {
        value = if (recipe.imagePath.isNotBlank()) {
            withContext(Dispatchers.IO) { RecipeImageStore.loadBitmap(context, recipe.imagePath, 720) }
        } else null
    }

    val baseServingKcal = (recipe.kcalPer100g * recipe.portionGrams / 100.0).coerceAtLeast(1.0)
    val baseServingCarbs = recipe.carbsPer100g * recipe.portionGrams / 100.0
    val baseServingProtein = recipe.proteinPer100g * recipe.portionGrams / 100.0
    val baseServingFat = recipe.fatPer100g * recipe.portionGrams / 100.0
    val baseServingFibre = recipe.fibrePer100g * recipe.portionGrams / 100.0

    val initialTarget = baseServingKcal.roundToInt().coerceIn(50, 2000)
    var targetKcal by remember(recipe.id) { mutableStateOf(initialTarget) }
    var targetKcalInput by remember(recipe.id) { mutableStateOf(initialTarget.toString()) }

    val scaleFactor = (targetKcal.toDouble() / baseServingKcal).coerceIn(0.2, 5.0)
    val scaledPortionG = (recipe.portionGrams * scaleFactor).roundToInt().coerceAtLeast(10)
    val scaledCarbs = baseServingCarbs * scaleFactor
    val scaledProtein = baseServingProtein * scaleFactor
    val scaledFat = baseServingFat * scaleFactor
    val scaledFibre = baseServingFibre * scaleFactor
    val scaledKcal = (baseServingKcal * scaleFactor).roundToInt()

    val tags = remember(recipe.tagsCsv) {
        recipe.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    val isVeg = recipe.category.equals("Veg", true) || recipe.category.equals("Vegan", true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(recipe.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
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
                        }
                        if (recipe.source == RecipeSources.PROTEIN_ATLAS) {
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
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close")
                }
            }

            // Dish picture
            if (dishBitmap != null) {
                Image(
                    bitmap = dishBitmap!!.asImageBitmap(),
                    contentDescription = recipe.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            // Tags
            if (tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SunkitaColors.semantic.surfaceDim,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // Customize for Calorie Goal Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Customize for Calorie Goal",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Scale factor: ${"%.2f".format(scaleFactor)}x · $scaledPortionG g serving",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        OutlinedTextField(
                            value = targetKcalInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                targetKcalInput = digits
                                digits.toIntOrNull()?.let { v ->
                                    targetKcal = v.coerceIn(50, 2500)
                                }
                            },
                            label = { Text("kcal") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(96.dp).testTag("recipe_scale_kcal_input"),
                        )
                    }

                    Slider(
                        value = targetKcal.toFloat().coerceIn(100f, 1200f),
                        onValueChange = { v ->
                            val rounded = (v / 10f).roundToInt() * 10
                            targetKcal = rounded
                            targetKcalInput = rounded.toString()
                        },
                        valueRange = 100f..1200f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("recipe_scale_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MacroDonutRingChart(
                            totalKcal = scaledKcal,
                            carbsG = scaledCarbs,
                            proteinG = scaledProtein,
                            fatG = scaledFat,
                            fibreG = scaledFibre,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Protein: ${"%.1f".format(scaledProtein)} g", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                            Text("Carbs: ${"%.1f".format(scaledCarbs)} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Fat: ${"%.1f".format(scaledFat)} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Fibre: ${"%.1f".format(scaledFibre)} g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSaveScaledCopy(ingredients, scaledKcal) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_save_scaled_copy"),
                        ) {
                            Text("Save Copy", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = {
                                onAddScaledToPlan(scaleFactor, "$scaledPortionG g ($scaledKcal kcal)")
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(1.3f).height(48.dp).testTag("recipe_add_scaled_to_plan"),
                        ) {
                            Text("Add to Plan", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Ingredients
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Ingredients (scaled for $scaledKcal kcal)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (ingredients.isEmpty()) {
                    Text(
                        text = recipe.rawIngredientsSummary.ifBlank { "No ingredient breakdown saved." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunkitaColors.semantic.surfaceDim,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ingredients.forEachIndexed { idx, ing ->
                                if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                                val scaledG = ing.grams * scaleFactor
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = ing.foodName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Text(
                                        text = "${ClinicalValidator.formatClinicalNumber(scaledG)} g",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Preparation
            if (recipe.preparationNotes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Preparation", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Text(recipe.preparationNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Method
            if (recipe.methodSteps.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Method", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Text(recipe.methodSteps, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Source attribution link (Protein Atlas)
            if (recipe.sourceUrl.isNotBlank() && recipe.sourceUrl.startsWith("https://")) {
                Surface(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recipe.sourceUrl)))
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = SunkitaColors.semantic.surfaceContainer,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Source: Protein Atlas (attribution)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(Icons.Outlined.OpenInNew, contentDescription = "Open source", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Edit & Share PDF actions
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_detail_edit_button"),
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit")
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_detail_share_button"),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share PDF")
                }
            }
        }
    }
}
