package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DietTemplateEntity
import com.example.data.model.RecipeEntity
import com.example.ui.components.FilterChipPill
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.MacroSplitBar
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

@Composable
fun LibraryScreen(
    templates: List<DietTemplateEntity>,
    recipes: List<RecipeEntity>,
    initialTab: String = "templates",
    isSyncing: Boolean,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNewTemplate: () -> Unit,
    onEditTemplate: (Long) -> Unit,
    onCopyTemplate: (DietTemplateEntity) -> Unit,
    onApplyTemplate: (DietTemplateEntity) -> Unit,
    onNewRecipe: () -> Unit,
    onEditRecipe: (Long) -> Unit,
    onUseRecipe: (RecipeEntity) -> Unit,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var templateFilter by remember { mutableStateOf("All") }

    val filterOptions = listOf("All", "Diabetes", "Hypertension", "Thyroid")

    val filteredTemplates = remember(templates, searchQuery, templateFilter) {
        val q = searchQuery.trim().lowercase()
        templates.filter { tpl ->
            val tagOk = templateFilter == "All" || tpl.conditionTagsCsv.contains(templateFilter, ignoreCase = true)
            val textOk = q.isEmpty() || tpl.name.lowercase().contains(q) || tpl.conditionTagsCsv.lowercase().contains(q)
            tagOk && textOk
        }
    }

    val filteredRecipes = remember(recipes, searchQuery) {
        val q = searchQuery.trim().lowercase()
        recipes.filter { rec ->
            q.isEmpty() || rec.name.lowercase().contains(q) || rec.rawIngredientsSummary.lowercase().contains(q)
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
                    Button(
                        onClick = { if (activeTab == "templates") onNewTemplate() else onNewRecipe() },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("library_new_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("New", style = MaterialTheme.typography.labelLarge)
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
                    listOf("templates" to "Templates", "recipes" to "Recipes").forEach { (key, label) ->
                        val selected = activeTab == key
                        Surface(
                            onClick = { activeTab = key },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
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
                    placeholder = { Text("Search templates or recipes", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = SunkitaColors.semantic.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input"),
                )
            }

            if (activeTab == "templates") {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filterOptions) { tag ->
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
                                "No templates saved yet. Create your first reusable clinical template."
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
                            onApply = { onApplyTemplate(tpl) },
                        )
                    }
                }
            } else {
                if (filteredRecipes.isEmpty()) {
                    item {
                        EmptyLibraryCard(
                            isFirstLaunch = recipes.isEmpty(),
                            message = if (recipes.isEmpty()) {
                                "No recipes saved yet. Build a cooked dish from raw food ingredients."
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
                            onEdit = { onEditRecipe(rec.id) },
                            onUse = { onUseRecipe(rec) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: DietTemplateEntity,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(template.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "%,d kcal · %s".format(template.targetKcal, template.guardrailSummary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = template.pattern,
                    containerColor = if (isVeg) MaterialTheme.colorScheme.primaryContainer else SunkitaColors.semantic.surfaceContainer,
                    contentColor = if (isVeg) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroSplitBar(
                    carbsPct = template.carbsPct,
                    proteinPct = template.proteinPct,
                    fatPct = template.fatPct,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MacroDotLabel("Carbs ${template.carbsPct}%", MaterialTheme.colorScheme.primary)
                    MacroDotLabel("Protein ${template.proteinPct}%", SunkitaColors.semantic.accent)
                    MacroDotLabel("Fat ${template.fatPct}%", MaterialTheme.colorScheme.secondary)
                }
            }

            HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onCopy,
                    shape = RoundedCornerShape(8.dp),
                    color = SunkitaColors.semantic.surfaceDim,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(
                        text = stringResource(R.string.action_copy),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                SpacerWidth8()
                Surface(
                    onClick = onEdit,
                    shape = RoundedCornerShape(8.dp),
                    color = SunkitaColors.semantic.surfaceDim,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(
                        text = stringResource(R.string.action_edit),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                SpacerWidth8()
                Surface(
                    onClick = onApply,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(R.string.action_apply),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeCard(
    recipe: RecipeEntity,
    onEdit: () -> Unit,
    onUse: () -> Unit,
) {
    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(recipe.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                FoodStateBadge("COOKED")
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceDim,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(recipe.rawIngredientsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Cooked Yield: ${recipe.cookedYieldGrams.roundToInt()} g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "Per 100 g: ${recipe.kcalPer100g.roundToInt()} kcal · C ${"%.1f".format(recipe.carbsPer100g)} g · P ${"%.1f".format(recipe.proteinPer100g)} g · F ${"%.1f".format(recipe.fatPer100g)} g",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    onClick = onEdit,
                    shape = RoundedCornerShape(8.dp),
                    color = SunkitaColors.semantic.surfaceDim,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(
                        text = stringResource(R.string.action_edit),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                SpacerWidth8()
                Surface(
                    onClick = onUse,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(R.string.action_use),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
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
private fun SpacerWidth8() {
    Box(modifier = Modifier.padding(start = 8.dp))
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
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
