package com.example.data

import com.example.data.db.SunkitaDao
import com.example.data.db.SunkitaDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.PlanStatus
import com.example.data.model.RecipeEntity
import kotlinx.coroutines.flow.Flow

class SunkitaRepository(
    private val db: SunkitaDatabase,
    private val settingsStore: SettingsStore,
) {
    private val dao: SunkitaDao = db.sunkitaDao()

    val allFoods: Flow<List<FoodItemEntity>> = dao.observeAllFoods()
    val allPlans: Flow<List<DietPlanEntity>> = dao.observeAllPlans()
    val allTemplates: Flow<List<DietTemplateEntity>> = dao.observeAllTemplates()
    val allRecipes: Flow<List<RecipeEntity>> = dao.observeAllRecipes()
    val settings: Flow<ClinicalSettings> = settingsStore.settings

    suspend fun ensureSeeded() {
        SunkitaDatabase.ensureSeeded(db)
    }

    suspend fun getPlanById(planId: Long): DietPlanEntity? = dao.getPlanById(planId)
    suspend fun getMealsForPlan(planId: Long): List<MealItemEntity> = dao.getMealsForPlan(planId)
    suspend fun getLabsForPlan(planId: Long): List<LabParameterEntity> = dao.getLabsForPlan(planId)

    suspend fun saveFullPlan(
        plan: DietPlanEntity,
        meals: List<MealItemEntity>,
        labs: List<LabParameterEntity>,
    ): Long {
        val savedPlanId = if (plan.id == 0L) {
            dao.insertPlan(plan.copy(createdAtMillis = System.currentTimeMillis()))
        } else {
            dao.updatePlan(plan)
            dao.deleteMealsForPlan(plan.id)
            dao.deleteLabsForPlan(plan.id)
            plan.id
        }
        if (meals.isNotEmpty()) {
            dao.insertMealItems(meals.mapIndexed { index, item -> item.copy(id = 0, planId = savedPlanId, sortOrder = index) })
        }
        if (labs.isNotEmpty()) {
            dao.insertLabs(labs.map { it.copy(id = 0, planId = savedPlanId) })
        }
        return savedPlanId
    }

    suspend fun updatePlanStatus(planId: Long, status: String) {
        val existing = dao.getPlanById(planId) ?: return
        dao.updatePlan(existing.copy(status = status))
    }

    suspend fun deletePlan(planId: Long) = dao.deletePlanById(planId)

    suspend fun saveTemplate(template: DietTemplateEntity): Long = dao.insertTemplate(template)

    suspend fun duplicateTemplate(template: DietTemplateEntity): Long {
        val copyName = if (template.name.contains("(Copy)")) template.name else "${template.name} (Copy)"
        return dao.insertTemplate(template.copy(id = 0, name = copyName))
    }

    suspend fun deleteTemplate(id: Long) = dao.deleteTemplateById(id)

    suspend fun getTemplateById(id: Long): DietTemplateEntity? = dao.getTemplateById(id)

    suspend fun saveRecipe(recipe: RecipeEntity): Long = dao.insertRecipe(recipe)

    suspend fun getRecipeById(id: Long): RecipeEntity? = dao.getRecipeById(id)

    suspend fun deleteRecipe(id: Long) = dao.deleteRecipeById(id)

    suspend fun setAutoSync(enabled: Boolean) = settingsStore.setAutoSync(enabled)
    suspend fun setHideLabs(enabled: Boolean) = settingsStore.setHideLabs(enabled)
    suspend fun setDefaultEquation(equation: String) = settingsStore.setDefaultEquation(equation)
    suspend fun setLastSyncLabel(label: String) = settingsStore.setLastSyncLabel(label)
}
