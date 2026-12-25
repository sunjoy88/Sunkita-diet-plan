package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodSourceEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SunkitaDao {
    // Food database
    @Query("SELECT * FROM food_items ORDER BY name ASC")
    fun observeAllFoods(): Flow<List<FoodItemEntity>>

    @Query("SELECT COUNT(*) FROM food_items")
    suspend fun getFoodCount(): Int

    @Query("SELECT COUNT(*) FROM food_items WHERE source = :source")
    suspend fun getFoodCountBySource(source: String): Int

    @Query("SELECT * FROM food_items WHERE source = :source AND externalId = :externalId LIMIT 1")
    suspend fun getFoodBySourceAndExternalId(source: String, externalId: String): FoodItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFood(item: FoodItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFoods(items: List<FoodItemEntity>)

    @Query("DELETE FROM food_items WHERE source = :source")
    suspend fun deleteFoodsBySource(source: String)

    // Food source sync registry
    @Query("SELECT * FROM food_sources ORDER BY sourceId ASC")
    fun observeAllFoodSources(): Flow<List<FoodSourceEntity>>

    @Query("SELECT * FROM food_sources ORDER BY sourceId ASC")
    suspend fun getAllFoodSourcesList(): List<FoodSourceEntity>

    @Query("SELECT * FROM food_sources WHERE sourceId = :sourceId LIMIT 1")
    suspend fun getFoodSource(sourceId: String): FoodSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFoodSource(source: FoodSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFoodSources(sources: List<FoodSourceEntity>)

    // Diet plans
    @Query("SELECT * FROM diet_plans ORDER BY createdAtMillis DESC")
    fun observeAllPlans(): Flow<List<DietPlanEntity>>

    @Query("SELECT * FROM diet_plans WHERE id = :planId LIMIT 1")
    suspend fun getPlanById(planId: Long): DietPlanEntity?

    @Query("SELECT COUNT(*) FROM diet_plans")
    suspend fun getPlanCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: DietPlanEntity): Long

    @Update
    suspend fun updatePlan(plan: DietPlanEntity)

    @Query("DELETE FROM diet_plans WHERE id = :planId")
    suspend fun deletePlanById(planId: Long)

    // Meal items
    @Query("SELECT * FROM meal_items WHERE planId = :planId ORDER BY sortOrder ASC, id ASC")
    fun observeMealsForPlan(planId: Long): Flow<List<MealItemEntity>>

    @Query("SELECT * FROM meal_items WHERE planId = :planId ORDER BY sortOrder ASC, id ASC")
    suspend fun getMealsForPlan(planId: Long): List<MealItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealItem(item: MealItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealItems(items: List<MealItemEntity>)

    @Update
    suspend fun updateMealItem(item: MealItemEntity)

    @Query("DELETE FROM meal_items WHERE id = :id")
    suspend fun deleteMealItemById(id: Long)

    @Query("DELETE FROM meal_items WHERE planId = :planId")
    suspend fun deleteMealsForPlan(planId: Long)

    // Lab parameters
    @Query("SELECT * FROM lab_parameters WHERE planId = :planId ORDER BY id ASC")
    fun observeLabsForPlan(planId: Long): Flow<List<LabParameterEntity>>

    @Query("SELECT * FROM lab_parameters WHERE planId = :planId ORDER BY id ASC")
    suspend fun getLabsForPlan(planId: Long): List<LabParameterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLab(lab: LabParameterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLabs(labs: List<LabParameterEntity>)

    @Update
    suspend fun updateLab(lab: LabParameterEntity)

    @Query("DELETE FROM lab_parameters WHERE id = :id")
    suspend fun deleteLabById(id: Long)

    @Query("DELETE FROM lab_parameters WHERE planId = :planId")
    suspend fun deleteLabsForPlan(planId: Long)

    // Templates
    @Query("SELECT * FROM diet_templates ORDER BY isDraft DESC, updatedAtMillis DESC, id DESC")
    fun observeAllTemplates(): Flow<List<DietTemplateEntity>>

    @Query("SELECT * FROM diet_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: Long): DietTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: DietTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<DietTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: DietTemplateEntity)

    @Query("DELETE FROM diet_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: Long)

    // Recipes
    @Query("SELECT * FROM recipes ORDER BY isDraft DESC, CASE WHEN source = 'CUSTOM' THEN 0 WHEN source = 'IMPORTED' THEN 1 ELSE 2 END, updatedAtMillis DESC, id DESC")
    fun observeAllRecipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes WHERE id = :id LIMIT 1")
    suspend fun getRecipeById(id: Long): RecipeEntity?

    @Query("SELECT COUNT(*) FROM recipes WHERE source = :source")
    suspend fun getRecipeCountBySource(source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipes(recipes: List<RecipeEntity>)

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteRecipeById(id: Long)

    // Recipe ingredients
    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :recipeId ORDER BY id ASC")
    suspend fun getIngredientsForRecipe(recipeId: Long): List<RecipeIngredientEntity>

    @Query("SELECT * FROM recipe_ingredients ORDER BY recipeId ASC, id ASC")
    suspend fun getAllRecipeIngredientsList(): List<RecipeIngredientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipeIngredients(items: List<RecipeIngredientEntity>)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredientsForRecipe(recipeId: Long)

    // Snapshot & Widget helpers
    @Query("SELECT * FROM food_items ORDER BY id ASC")
    suspend fun getAllFoodsList(): List<FoodItemEntity>

    @Query("SELECT * FROM diet_plans ORDER BY createdAtMillis DESC")
    suspend fun getAllPlansList(): List<DietPlanEntity>

    @Query("SELECT * FROM diet_plans ORDER BY createdAtMillis DESC LIMIT :limit")
    suspend fun getRecentPlans(limit: Int): List<DietPlanEntity>

    @Query("SELECT * FROM meal_items ORDER BY planId ASC, sortOrder ASC, id ASC")
    suspend fun getAllMealsList(): List<MealItemEntity>

    @Query("SELECT * FROM lab_parameters ORDER BY planId ASC, id ASC")
    suspend fun getAllLabsList(): List<LabParameterEntity>

    @Query("SELECT * FROM diet_templates ORDER BY id ASC")
    suspend fun getAllTemplatesList(): List<DietTemplateEntity>

    @Query("SELECT * FROM recipes ORDER BY id ASC")
    suspend fun getAllRecipesList(): List<RecipeEntity>

    @Query("DELETE FROM meal_items")
    suspend fun clearAllMeals()

    @Query("DELETE FROM lab_parameters")
    suspend fun clearAllLabs()

    @Query("DELETE FROM diet_plans")
    suspend fun clearAllPlans()

    @Query("DELETE FROM food_items")
    suspend fun clearAllFoods()

    @Query("DELETE FROM diet_templates")
    suspend fun clearAllTemplates()

    @Query("DELETE FROM recipe_ingredients")
    suspend fun clearAllRecipeIngredients()

    @Query("DELETE FROM recipes")
    suspend fun clearAllRecipes()
}
