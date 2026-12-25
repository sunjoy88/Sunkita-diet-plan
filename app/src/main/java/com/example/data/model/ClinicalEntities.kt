package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object FoodState {
    const val RAW = "RAW"
    const val COOKED = "COOKED"
}

object PlanStatus {
    const val ACTIVE = "Active"
    const val DRAFT = "Draft"
    const val SHARED = "Shared"
}

object FoodSourceIds {
    const val IFCT = "IFCT"
    const val INDB = "INDB"
    const val USDA = "USDA"
    const val COFID = "CoFID"
}

object FoodSourceStatus {
    const val NOT_SYNCED = "NOT_SYNCED"
    const val SYNCING = "SYNCING"
    const val SYNCED = "SYNCED"
    const val LIVE_API = "LIVE_API"
    const val ERROR = "ERROR"
}

@Entity(
    tableName = "food_items",
    indices = [Index(value = ["source", "externalId"], unique = true)],
)
data class FoodItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String = "",
    val name: String,
    val aliases: String,
    val source: String, // IFCT, INDB, USDA, CoFID
    val state: String,  // RAW or COOKED
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val fibrePer100g: Double,
    val sodiumMgPer100g: Double,
    val potassiumMgPer100g: Double,
    val defaultMeasureLabel: String,
    val defaultMeasureGrams: Double,
)

@Entity(tableName = "food_sources")
data class FoodSourceEntity(
    @PrimaryKey val sourceId: String,
    val displayName: String,
    val version: String,
    val itemCount: Int,
    val lastSyncedAtMillis: Long,
    val lastSyncedLabel: String,
    val sha256: String,
    val status: String,
    val errorMessage: String,
    val attributionUrl: String,
)

@Entity(tableName = "diet_plans")
data class DietPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val patientName: String,
    val opdId: String,
    val age: Int,
    val sex: String, // Male / Female
    val activityLevel: String, // Sedentary / Moderate / Heavy
    val heightCm: Double,
    val weightKg: Double,
    val waistCm: Double,
    val bodyFatPct: Double,
    val physioStatus: String, // None / Pregnant / Lactating
    val conditionsCsv: String,
    val equation: String, // ICMR-NIN 2020 / Mifflin-St Jeor / Adjusted BW
    val status: String,   // Active / Draft / Shared
    val targetKcal: Int,
    val targetCarbsG: Int,
    val targetProteinG: Int,
    val targetFatG: Int,
    val targetFibreG: Int,
    val sodiumLimitMg: Int,
    val potassiumLimitMg: Int,
    val hideLabsOnPdf: Boolean = true,
    val passwordProtectPdf: Boolean = false,
    val timestampLabel: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val versionTag: String = "v1.0",
    val totalDays: Int = 1,
    val activeDay: Int = 1,
    val activeSlot: String = "Early",
    val activeTab: String = "DETAILS",
    val activePatientStep: Int = 1,
    val recommendedOil: String = "",
    val recommendedWater: String = "",
    val nutritionistAdvice: String = "",
    val showMacrosOnPdf: Boolean = false,
)

@Entity(
    tableName = "meal_items",
    foreignKeys = [
        ForeignKey(
            entity = DietPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planId")],
)
data class MealItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val slotName: String, // Early, Breakfast, Lunch, Evening, Dinner, or custom
    val foodName: String,
    val source: String,
    val state: String,    // RAW / COOKED
    val grams: Double,
    val measureLabel: String,
    val kcal: Double,
    val carbsG: Double,
    val proteinG: Double,
    val fatG: Double,
    val fibreG: Double,
    val sodiumMg: Double,
    val potassiumMg: Double,
    val sortOrder: Int = 0,
    val dayNumber: Int = 1,
)

@Entity(
    tableName = "lab_parameters",
    foreignKeys = [
        ForeignKey(
            entity = DietPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planId")],
)
data class LabParameterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val name: String,
    val refRange: String,
    val value: Double,
    val unit: String,
    val altUnit: String = "",
    val flag: String, // High, Low, Normal
)

@Entity(tableName = "diet_templates")
data class DietTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val conditionTagsCsv: String,
    val pattern: String, // Veg / Non-Veg / Vegan
    val targetKcal: Int,
    val carbsPct: Int,
    val proteinPct: Int,
    val fatPct: Int,
    val guardrailSummary: String,
    val sodiumMaxMg: Int,
    val potassiumMaxMg: Int,
    val slotsJson: String, // Simple "Breakfast:350|Lunch:550|Evening:200|Dinner:500"
    val isDraft: Boolean = false,
    val notes: String = "",
    val source: String = "CUSTOM", // CUSTOM, IMPORTED
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

object RecipeSources {
    const val CUSTOM = "CUSTOM"
    const val PROTEIN_ATLAS = "PROTEIN_ATLAS"
    const val IMPORTED = "IMPORTED"
}

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // Veg / Non-Veg / Vegan
    val portionGrams: Int,
    val rawIngredientsSummary: String,
    val cookedYieldGrams: Double,
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val fibrePer100g: Double,
    val sodiumMgPer100g: Double,
    val potassiumMgPer100g: Double,
    val isDraft: Boolean = false,
    val preparationNotes: String = "",
    val methodSteps: String = "",
    val imagePath: String = "",
    val tagsCsv: String = "",
    val source: String = RecipeSources.CUSTOM,
    val sourceUrl: String = "",
    val servings: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "recipe_ingredients",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class RecipeIngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val foodName: String,
    val source: String,
    val externalId: String = "",
    val grams: Double,
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val fibrePer100g: Double,
    val sodiumMgPer100g: Double,
    val potassiumMgPer100g: Double,
    val measureLabel: String = "",
)
