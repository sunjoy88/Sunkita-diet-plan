package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClinicalEngine
import com.example.data.ClinicalSettings
import com.example.data.ClinicalValidator
import com.example.data.MeasurementSystem
import com.example.data.SettingsStore
import com.example.data.SunkitaRepository
import com.example.data.ThemeMode
import com.example.data.db.SunkitaDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodSourceEntity
import com.example.data.model.FoodState
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.PlanStatus
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.data.model.RecipeSources
import com.example.util.AppUpdateChecker
import com.example.util.BackupSnapshot
import com.example.util.ClinicalPdfExporter
import com.example.util.EncryptedBackupManager
import com.example.util.FoodDataSyncManager
import com.example.util.ImportedLibraryPayload
import com.example.util.RecipeImageStore
import com.example.util.ReleaseUpdateInfo
import com.example.util.ShareableLibraryPdfCodec
import com.example.util.SunkitaSyncWorker
import com.example.util.UpdateCheckResult
import com.example.util.UsdaSearchResult
import com.example.widget.RecentPlansWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class PdfPreviewPayload(
    val file: File,
    val patientName: String,
    val opdId: String,
)

enum class BuilderTab { DETAILS, PLAN, REVIEW }

data class DraftPlanState(
    val id: Long = 0L,
    val patientName: String = "",
    val opdId: String = "",
    val age: Int = 0,
    val sex: String = "Male",
    val activityLevel: String = "Sedentary",
    val heightCm: Double = 0.0,
    val weightKg: Double = 0.0,
    val waistCm: Double = 0.0,
    val bodyFatPct: Double = 0.0,
    val physioStatus: String = "None",
    val conditions: Set<String> = emptySet(),
    val equation: String = "ICMR-NIN 2020",
    val targetKcal: Int = 0,
    val targetCarbsG: Int = 0,
    val targetProteinG: Int = 0,
    val targetFatG: Int = 0,
    val targetFibreG: Int = 0,
    val sodiumLimitMg: Int = 2300,
    val potassiumLimitMg: Int = 3500,
    val hideLabsOnPdf: Boolean = true,
    val showMacrosOnPdf: Boolean = false,
    val passwordProtectPdf: Boolean = false,
    val status: String = PlanStatus.DRAFT,
    val versionTag: String = "v1.0",
    val timestampLabel: String = "",
    val slots: List<String> = listOf("Early", "Breakfast", "Lunch", "Evening", "Dinner"),
    val activeSlot: String = "Early",
    val meals: List<MealItemEntity> = emptyList(),
    val labs: List<LabParameterEntity> = emptyList(),
    val labAlertDismissed: Boolean = false,
    val activeTab: BuilderTab = BuilderTab.DETAILS,
    val patientStep: Int = 1,
    val showValidationErrors: Boolean = false,
    val totalDays: Int = 1,
    val activeDay: Int = 1,
    val recommendedOil: String = "",
    val recommendedWater: String = "",
    val nutritionistAdvice: String = "",
) {
    fun toEntity(statusOverride: String = status): DietPlanEntity = DietPlanEntity(
        id = id,
        patientName = patientName.trim(),
        opdId = opdId.trim(),
        age = age,
        sex = sex,
        activityLevel = activityLevel,
        heightCm = heightCm,
        weightKg = weightKg,
        waistCm = waistCm,
        bodyFatPct = bodyFatPct,
        physioStatus = physioStatus,
        conditionsCsv = conditions.joinToString(","),
        equation = equation,
        status = statusOverride,
        targetKcal = targetKcal,
        targetCarbsG = targetCarbsG,
        targetProteinG = targetProteinG,
        targetFatG = targetFatG,
        targetFibreG = targetFibreG,
        sodiumLimitMg = sodiumLimitMg,
        potassiumLimitMg = potassiumLimitMg,
        hideLabsOnPdf = hideLabsOnPdf,
        showMacrosOnPdf = showMacrosOnPdf,
        passwordProtectPdf = passwordProtectPdf,
        timestampLabel = timestampLabel,
        versionTag = versionTag,
        totalDays = totalDays.coerceIn(1, 7),
        activeDay = activeDay.coerceIn(1, totalDays.coerceIn(1, 7)),
        activeSlot = activeSlot.ifBlank { "Early" },
        activeTab = activeTab.name,
        activePatientStep = patientStep.coerceIn(1, 3),
        recommendedOil = recommendedOil.trim(),
        recommendedWater = recommendedWater.trim(),
        nutritionistAdvice = nutritionistAdvice.trim(),
    )
}

class SunkitaViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SunkitaRepository(
        SunkitaDatabase.getInstance(application),
        SettingsStore(application),
    )

    private val _isSeeded = MutableStateFlow(false)
    val isSeeded: StateFlow<Boolean> = _isSeeded.asStateFlow()

    val foods: StateFlow<List<FoodItemEntity>> = repository.allFoods
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val foodSources: StateFlow<List<FoodSourceEntity>> = repository.allFoodSources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val plans: StateFlow<List<DietPlanEntity>> = repository.allPlans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val templates: StateFlow<List<DietTemplateEntity>> = repository.allTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recipes: StateFlow<List<RecipeEntity>> = repository.allRecipes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ClinicalSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ClinicalSettings())

    private val _draft = MutableStateFlow(DraftPlanState())
    val draft: StateFlow<DraftPlanState> = _draft.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pdfPreview = MutableStateFlow<PdfPreviewPayload?>(null)
    val pdfPreview: StateFlow<PdfPreviewPayload?> = _pdfPreview.asStateFlow()

    private val _isBusyBackup = MutableStateFlow(false)
    val isBusyBackup: StateFlow<Boolean> = _isBusyBackup.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _availableUpdate = MutableStateFlow<ReleaseUpdateInfo?>(null)
    val availableUpdate: StateFlow<ReleaseUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _usdaResults = MutableStateFlow<List<FoodItemEntity>>(emptyList())
    val usdaResults: StateFlow<List<FoodItemEntity>> = _usdaResults.asStateFlow()

    private val _isSearchingUsda = MutableStateFlow(false)
    val isSearchingUsda: StateFlow<Boolean> = _isSearchingUsda.asStateFlow()

    private val _usdaError = MutableStateFlow<String?>(null)
    val usdaError: StateFlow<String?> = _usdaError.asStateFlow()

    private var tempLocalIdCounter = -1L
    private fun nextTempId(): Long = tempLocalIdCounter--

    private val autoSaveMutex = Mutex()
    private var autoBackupJob: Job? = null
    @Volatile
    private var draftSessionActive = false
    @Volatile
    private var draftDiscarded = false

    init {
        viewModelScope.launch {
            repository.ensureInitialized(getApplication())
            val prefs = repository.settings.first()
            SunkitaSyncWorker.schedulePeriodicWifiSync(getApplication(), prefs.autoSyncOnWifi)
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            _isSeeded.value = true
        }
    }

    private fun scheduleAutoEncryptedBackup() {
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch {
            delay(800L)
            repository.persistAutoEncryptedBackup(getApplication())
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun clearUsdaSearchState() {
        _usdaResults.value = emptyList()
        _usdaError.value = null
        _isSearchingUsda.value = false
    }

    fun searchUsdaLive(query: String) {
        if (_isSearchingUsda.value) return
        viewModelScope.launch {
            _isSearchingUsda.value = true
            _usdaError.value = null
            val key = repository.settings.first().usdaApiKey
            when (val res = FoodDataSyncManager.searchUsdaLive(query, key)) {
                is UsdaSearchResult.Success -> {
                    _usdaResults.value = res.items
                    if (res.items.isEmpty()) {
                        _usdaError.value = "No USDA foods matched \"$query\"."
                    }
                }
                is UsdaSearchResult.Error -> {
                    _usdaResults.value = emptyList()
                    _usdaError.value = res.message
                }
            }
            _isSearchingUsda.value = false
        }
    }

    suspend fun cacheUsdaFood(food: FoodItemEntity): FoodItemEntity {
        val savedId = repository.upsertFoodItem(food)
        return food.copy(id = savedId)
    }

    fun startNewPlan(initialTab: BuilderTab = BuilderTab.DETAILS) {
        draftSessionActive = true
        draftDiscarded = false
        viewModelScope.launch {
            val prefs = repository.settings.first()
            _draft.value = DraftPlanState(
                id = 0L,
                patientName = "",
                opdId = "",
                age = 0,
                sex = "Male",
                activityLevel = "Sedentary",
                heightCm = 0.0,
                weightKg = 0.0,
                waistCm = 0.0,
                bodyFatPct = 0.0,
                physioStatus = "None",
                conditions = emptySet(),
                equation = prefs.defaultEquation,
                targetKcal = 0,
                targetCarbsG = 0,
                targetProteinG = 0,
                targetFatG = 0,
                targetFibreG = 0,
                sodiumLimitMg = 2300,
                potassiumLimitMg = 3500,
                hideLabsOnPdf = prefs.hideLabsOnPdf,
                showMacrosOnPdf = prefs.showMacrosOnPdfDefault,
                status = PlanStatus.DRAFT,
                timestampLabel = currentTimestampLabel(),
                activeSlot = "Early",
                activeTab = initialTab,
                patientStep = 1,
                totalDays = 1,
                activeDay = 1,
                recommendedOil = "",
                recommendedWater = "",
                nutritionistAdvice = "",
                showValidationErrors = false,
            )
        }
    }

    fun loadExistingPlan(planId: Long, initialTab: BuilderTab? = null) {
        draftSessionActive = true
        draftDiscarded = false
        viewModelScope.launch {
            val entity = repository.getPlanById(planId) ?: return@launch
            val meals = repository.getMealsForPlan(planId)
            val labs = repository.getLabsForPlan(planId)
            val slotsFromMeals = meals.map { it.slotName }.distinct()
            val defaultSlots = listOf("Early", "Breakfast", "Lunch", "Evening", "Dinner")
            val mergedSlots = (defaultSlots + slotsFromMeals).distinct()
            val maxMealDay = meals.maxOfOrNull { it.dayNumber.coerceAtLeast(1) } ?: 1
            val safeTotalDays = maxOf(entity.totalDays, maxMealDay).coerceIn(1, 7)
            val restoredTab = if (initialTab != null) {
                initialTab
            } else {
                BuilderTab.entries.firstOrNull { it.name == entity.activeTab } ?: BuilderTab.DETAILS
            }
            val restoredSlot = entity.activeSlot.takeIf { it.isNotBlank() }?.let { savedSlot ->
                if (savedSlot in mergedSlots) savedSlot else "Early"
            } ?: "Early"
            val restoredDay = entity.activeDay.coerceIn(1, safeTotalDays)
            val restoredStep = entity.activePatientStep.coerceIn(1, 3)

            _draft.value = DraftPlanState(
                id = entity.id,
                patientName = entity.patientName,
                opdId = entity.opdId,
                age = entity.age,
                sex = entity.sex,
                activityLevel = entity.activityLevel,
                heightCm = entity.heightCm,
                weightKg = entity.weightKg,
                waistCm = entity.waistCm,
                bodyFatPct = entity.bodyFatPct,
                physioStatus = entity.physioStatus,
                conditions = entity.conditionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
                equation = entity.equation,
                targetKcal = entity.targetKcal,
                targetCarbsG = entity.targetCarbsG,
                targetProteinG = entity.targetProteinG,
                targetFatG = entity.targetFatG,
                targetFibreG = entity.targetFibreG,
                sodiumLimitMg = entity.sodiumLimitMg,
                potassiumLimitMg = entity.potassiumLimitMg,
                hideLabsOnPdf = entity.hideLabsOnPdf,
                showMacrosOnPdf = entity.showMacrosOnPdf,
                passwordProtectPdf = entity.passwordProtectPdf,
                status = entity.status,
                versionTag = entity.versionTag,
                timestampLabel = entity.timestampLabel,
                slots = mergedSlots,
                activeSlot = restoredSlot,
                meals = meals.map { it.copy(dayNumber = it.dayNumber.coerceIn(1, 7)) },
                labs = labs,
                activeTab = restoredTab,
                patientStep = restoredStep,
                totalDays = safeTotalDays,
                activeDay = restoredDay,
                recommendedOil = entity.recommendedOil,
                recommendedWater = entity.recommendedWater,
                nutritionistAdvice = entity.nutritionistAdvice,
                showValidationErrors = false,
            )
        }
    }

    fun selectDay(dayNumber: Int) {
        _draft.update { state ->
            state.copy(activeDay = dayNumber.coerceIn(1, state.totalDays.coerceIn(1, 7)))
        }
    }

    fun addDay(copyPrevious: Boolean) {
        _draft.update { state ->
            if (state.totalDays >= 7) {
                _statusMessage.value = "Plans support up to 7 days."
                return@update state
            }
            val newDay = state.totalDays + 1
            val copiedMeals = if (copyPrevious) {
                state.meals
                    .filter { it.dayNumber.coerceAtLeast(1) == state.totalDays }
                    .mapIndexed { idx, item ->
                        item.copy(
                            id = nextTempId(),
                            dayNumber = newDay,
                            sortOrder = state.meals.size + idx,
                        )
                    }
            } else {
                emptyList()
            }
            _statusMessage.value = if (copyPrevious) {
                "Added Day $newDay (copied Day ${state.totalDays})"
            } else {
                "Added Day $newDay"
            }
            state.copy(
                totalDays = newDay,
                activeDay = newDay,
                meals = state.meals + copiedMeals,
            )
        }
    }

    fun removeDay(dayNumber: Int) {
        _draft.update { state ->
            if (state.totalDays <= 1 || dayNumber !in 1..state.totalDays) return@update state
            val updatedMeals = state.meals
                .filterNot { it.dayNumber.coerceAtLeast(1) == dayNumber }
                .map { item ->
                    val d = item.dayNumber.coerceAtLeast(1)
                    if (d > dayNumber) item.copy(dayNumber = d - 1) else item
                }
            val newTotal = (state.totalDays - 1).coerceAtLeast(1)
            val newActive = state.activeDay.coerceAtMost(newTotal)
            _statusMessage.value = "Removed Day $dayNumber"
            state.copy(
                totalDays = newTotal,
                activeDay = newActive,
                meals = updatedMeals,
            )
        }
    }

    fun updateDraft(transform: (DraftPlanState) -> DraftPlanState) {
        _draft.update(transform)
    }

    fun recalculateTargetsFromAnthropometrics() {
        _draft.update { state ->
            val guardrails = ClinicalEngine.resolveGuardrails(state.conditions)
            val ready = state.age in 1..120 && state.heightCm in 40.0..250.0 && state.weightKg in 1.0..350.0
            if (!ready) {
                return@update state.copy(
                    sodiumLimitMg = guardrails.sodiumMaxMg,
                    potassiumLimitMg = guardrails.potassiumMaxMg,
                )
            }
            val t = ClinicalEngine.computeDailyTargets(
                equation = state.equation,
                age = state.age,
                sex = state.sex,
                activityLevel = state.activityLevel,
                heightCm = state.heightCm,
                weightKg = state.weightKg,
                physioStatus = state.physioStatus,
                conditions = state.conditions,
            )
            state.copy(
                targetKcal = t.kcal,
                targetCarbsG = t.carbsG,
                targetProteinG = t.proteinG,
                targetFatG = t.fatG,
                targetFibreG = t.fibreG,
                sodiumLimitMg = guardrails.sodiumMaxMg,
                potassiumLimitMg = guardrails.potassiumMaxMg,
            )
        }
    }

    fun toggleCondition(condition: String) {
        _draft.update { state ->
            val next = if (condition in state.conditions) state.conditions - condition else state.conditions + condition
            val guardrails = ClinicalEngine.resolveGuardrails(next)
            state.copy(
                conditions = next,
                sodiumLimitMg = guardrails.sodiumMaxMg,
                potassiumLimitMg = guardrails.potassiumMaxMg,
                labAlertDismissed = false,
            )
        }
        recalculateTargetsFromAnthropometrics()
    }

    fun addCustomCondition(name: String): String? {
        val error = ClinicalValidator.validateCustomCondition(name, _draft.value.conditions)
        if (error != null) return error
        val trimmed = name.trim()
        _draft.update { state ->
            val next = state.conditions + trimmed
            val guardrails = ClinicalEngine.resolveGuardrails(next)
            state.copy(
                conditions = next,
                sodiumLimitMg = guardrails.sodiumMaxMg,
                potassiumLimitMg = guardrails.potassiumMaxMg,
                labAlertDismissed = false,
            )
        }
        recalculateTargetsFromAnthropometrics()
        return null
    }

    fun addMealSlot(slotName: String): String? {
        val error = ClinicalValidator.validateCustomSlot(slotName, _draft.value.slots)
        if (error != null) return error
        val trimmed = slotName.trim()
        _draft.update { state ->
            state.copy(slots = state.slots + trimmed, activeSlot = trimmed)
        }
        return null
    }

    fun addFoodToActiveSlot(food: FoodItemEntity, grams: Double, measureLabel: String) {
        val safeGrams = grams.coerceIn(1.0, 5000.0)
        val scaled = ClinicalEngine.scaleFood(food, safeGrams)
        _draft.update { state ->
            val newItem = MealItemEntity(
                id = nextTempId(),
                planId = state.id,
                slotName = state.activeSlot,
                foodName = food.name,
                source = food.source,
                state = food.state,
                grams = safeGrams,
                measureLabel = measureLabel,
                kcal = scaled.kcal,
                carbsG = scaled.carbsG,
                proteinG = scaled.proteinG,
                fatG = scaled.fatG,
                fibreG = scaled.fibreG,
                sodiumMg = scaled.sodiumMg,
                potassiumMg = scaled.potassiumMg,
                sortOrder = state.meals.size,
                dayNumber = state.activeDay.coerceIn(1, state.totalDays.coerceIn(1, 7)),
            )
            state.copy(meals = state.meals + newItem)
        }
    }

    fun addUsdaFoodToActiveSlot(food: FoodItemEntity, grams: Double, measureLabel: String) {
        viewModelScope.launch {
            val saved = cacheUsdaFood(food)
            addFoodToActiveSlot(saved, grams, measureLabel)
            _statusMessage.value = "Added & cached ${saved.name} (USDA)"
        }
    }

    fun addRecipeToActiveSlot(recipe: RecipeEntity, grams: Double) {
        val safeGrams = grams.coerceIn(1.0, 5000.0)
        val factor = safeGrams / 100.0
        _draft.update { state ->
            val newItem = MealItemEntity(
                id = nextTempId(),
                planId = state.id,
                slotName = state.activeSlot,
                foodName = recipe.name,
                source = "Recipe",
                state = FoodState.COOKED,
                grams = safeGrams,
                measureLabel = "${ClinicalValidator.formatClinicalNumber(safeGrams)} g cooked",
                kcal = recipe.kcalPer100g * factor,
                carbsG = recipe.carbsPer100g * factor,
                proteinG = recipe.proteinPer100g * factor,
                fatG = recipe.fatPer100g * factor,
                fibreG = recipe.fibrePer100g * factor,
                sodiumMg = recipe.sodiumMgPer100g * factor,
                potassiumMg = recipe.potassiumMgPer100g * factor,
                sortOrder = state.meals.size,
                dayNumber = state.activeDay.coerceIn(1, state.totalDays.coerceIn(1, 7)),
            )
            state.copy(meals = state.meals + newItem)
        }
    }

    fun updateMealItemGrams(itemId: Long, newGrams: Double) {
        val safeGrams = newGrams.coerceIn(1.0, 5000.0)
        _draft.update { state ->
            val updated = state.meals.map { item ->
                if (item.id == itemId && item.grams > 0.0) {
                    val ratio = safeGrams / item.grams
                    item.copy(
                        grams = safeGrams,
                        measureLabel = "${ClinicalValidator.formatClinicalNumber(safeGrams)} g ${item.state.lowercase(Locale.ROOT)}",
                        kcal = item.kcal * ratio,
                        carbsG = item.carbsG * ratio,
                        proteinG = item.proteinG * ratio,
                        fatG = item.fatG * ratio,
                        fibreG = item.fibreG * ratio,
                        sodiumMg = item.sodiumMg * ratio,
                        potassiumMg = item.potassiumMg * ratio,
                    )
                } else item
            }
            state.copy(meals = updated)
        }
    }

    fun deleteMealItem(itemId: Long) {
        _draft.update { state -> state.copy(meals = state.meals.filterNot { it.id == itemId }) }
    }

    fun addLabParameter(name: String, refRange: String, value: Double, unit: String, altUnit: String) {
        val trimmedName = name.trim()
        val trimmedUnit = unit.trim()
        val trimmedRef = refRange.trim()
        val flag = ClinicalValidator.evaluateLabFlag(trimmedName, value, trimmedUnit, trimmedRef)
        _draft.update { state ->
            val newLab = LabParameterEntity(
                id = nextTempId(),
                planId = state.id,
                name = trimmedName,
                refRange = trimmedRef.ifBlank { "Unspecified" },
                value = value,
                unit = trimmedUnit,
                altUnit = altUnit,
                flag = flag,
            )
            state.copy(labs = state.labs + newLab, labAlertDismissed = false)
        }
    }

    fun deleteLabParameter(labId: Long) {
        _draft.update { state -> state.copy(labs = state.labs.filterNot { it.id == labId }, labAlertDismissed = false) }
    }

    fun toggleLabUnit(labId: Long) {
        _draft.update { state ->
            val next = state.labs.map { lab ->
                if (lab.id == labId && lab.altUnit.isNotBlank()) {
                    val converted = ClinicalEngine.convertLabValue(lab.name, lab.value, lab.unit, lab.altUnit)
                    val flag = ClinicalValidator.evaluateLabFlag(lab.name, converted, lab.altUnit, lab.refRange)
                    lab.copy(value = converted, unit = lab.altUnit, altUnit = lab.unit, flag = flag)
                } else lab
            }
            state.copy(labs = next)
        }
    }

    /**
     * Checks whether the draft satisfies all strict requirements for Active/Export actions.
     * Returns null when valid, or navigates to the offending step and returns an error message.
     */
    fun validateForActiveOrExport(requireMeals: Boolean = false): String? {
        val s = _draft.value
        val step1Errors = ClinicalValidator.validatePatientStep1(
            s.patientName, s.age, s.heightCm, s.weightKg, s.waistCm, s.bodyFatPct,
        )
        if (step1Errors.isNotEmpty()) {
            _draft.update { it.copy(showValidationErrors = true, activeTab = BuilderTab.DETAILS, patientStep = 1) }
            return step1Errors.values.first()
        }
        val targetErrors = ClinicalValidator.validateTargets(
            s.targetKcal, s.targetCarbsG, s.targetProteinG, s.targetFatG, s.targetFibreG,
            s.sodiumLimitMg, s.potassiumLimitMg,
        )
        if (targetErrors.isNotEmpty()) {
            _draft.update { it.copy(showValidationErrors = true, activeTab = BuilderTab.DETAILS, patientStep = 3) }
            return targetErrors.values.first()
        }
        if (requireMeals && s.meals.isEmpty()) {
            _draft.update { it.copy(showValidationErrors = true, activeTab = BuilderTab.PLAN) }
            return "Add at least one meal item before exporting a patient PDF."
        }
        return null
    }

    fun markDraftDiscarded() {
        draftDiscarded = true
        draftSessionActive = false
    }

    fun endDraftSession() {
        draftSessionActive = false
        draftDiscarded = false
    }

    /**
     * Immediately persists the active in-progress diet plan as a Draft (or preserves its
     * existing non-draft status if editing a saved plan) unless the user explicitly discarded it.
     * Protected by a Mutex so rapid ON_STOP and navigation dispose events never create duplicates.
     */
    fun autoSaveDraftIfActive(silent: Boolean = false, closeSessionAfter: Boolean = false) {
        if (!draftSessionActive || draftDiscarded) return
        val snapshot = _draft.value
        val targetStatus = if (snapshot.id == 0L || snapshot.status == PlanStatus.DRAFT) {
            PlanStatus.DRAFT
        } else {
            snapshot.status
        }
        viewModelScope.launch {
            autoSaveMutex.withLock {
                if (!draftSessionActive || draftDiscarded) return@withLock
                val currentState = _draft.value
                val stamped = currentState.copy(
                    timestampLabel = currentTimestampLabel(),
                    status = targetStatus,
                )
                val savedId = repository.saveFullPlan(
                    stamped.toEntity(targetStatus),
                    stamped.meals,
                    stamped.labs,
                )
                _draft.update { it.copy(id = savedId, status = targetStatus, timestampLabel = stamped.timestampLabel) }
                if (closeSessionAfter) {
                    draftSessionActive = false
                    draftDiscarded = false
                }
                RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
                scheduleAutoEncryptedBackup()
                if (!silent) {
                    _statusMessage.value = "Draft auto-saved"
                }
            }
        }
    }

    fun saveDraftPlan(status: String = PlanStatus.DRAFT, onSaved: ((Long) -> Unit)? = null) {
        if (status != PlanStatus.DRAFT) {
            val error = validateForActiveOrExport(requireMeals = false)
            if (error != null) {
                _statusMessage.value = error
                return
            }
        }
        viewModelScope.launch {
            autoSaveMutex.withLock {
                val s = _draft.value
                val isIncomplete = ClinicalValidator.validatePatientStep1(
                    s.patientName, s.age, s.heightCm, s.weightKg, s.waistCm, s.bodyFatPct,
                ).isNotEmpty() || ClinicalValidator.validateTargets(
                    s.targetKcal, s.targetCarbsG, s.targetProteinG, s.targetFatG, s.targetFibreG,
                    s.sodiumLimitMg, s.potassiumLimitMg,
                ).isNotEmpty()

                val current = s.copy(timestampLabel = currentTimestampLabel(), status = status)
                val savedId = repository.saveFullPlan(current.toEntity(status), current.meals, current.labs)
                _draft.update { it.copy(id = savedId, status = status, timestampLabel = current.timestampLabel) }
                if (status != PlanStatus.DRAFT) {
                    draftSessionActive = false
                    draftDiscarded = false
                }
                RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
                scheduleAutoEncryptedBackup()
                _statusMessage.value = when {
                    status == PlanStatus.DRAFT && isIncomplete -> "Incomplete draft saved"
                    status == PlanStatus.DRAFT -> "Draft saved"
                    else -> "Plan saved"
                }
                onSaved?.invoke(savedId)
            }
        }
    }

    fun exportCurrentPlanPdf(context: Context, onComplete: (Boolean) -> Unit = {}) {
        val error = validateForActiveOrExport(requireMeals = true)
        if (error != null) {
            _statusMessage.value = error
            onComplete(false)
            return
        }
        viewModelScope.launch {
            val current = _draft.value.copy(status = PlanStatus.SHARED, timestampLabel = currentTimestampLabel())
            val savedId = repository.saveFullPlan(current.toEntity(PlanStatus.SHARED), current.meals, current.labs)
            _draft.update { it.copy(id = savedId, status = PlanStatus.SHARED, timestampLabel = current.timestampLabel) }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            scheduleAutoEncryptedBackup()
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.exportAndSharePlan(
                    context = context,
                    plan = current.toEntity(PlanStatus.SHARED).copy(id = savedId),
                    meals = current.meals,
                    labs = current.labs,
                    measurementSystem = currentSettings.measurementSystem,
                    settings = currentSettings,
                )
            }
            if (result.isSuccess) {
                _statusMessage.value = "PDF ready"
                onComplete(true)
            } else {
                _statusMessage.value = "Unable to share PDF"
                onComplete(false)
            }
        }
    }

    fun shareSavedPlanPdf(context: Context, planId: Long) {
        viewModelScope.launch {
            val entity = repository.getPlanById(planId) ?: run {
                _statusMessage.value = "Diet plan not found"
                return@launch
            }
            val meals = repository.getMealsForPlan(planId)
            val labs = repository.getLabsForPlan(planId)
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.exportAndSharePlan(
                    context = context,
                    plan = entity,
                    meals = meals,
                    labs = labs,
                    measurementSystem = currentSettings.measurementSystem,
                    settings = currentSettings,
                )
            }
            if (result.isSuccess) {
                _statusMessage.value = "Sharing diet plan PDF"
            } else {
                _statusMessage.value = "Unable to share PDF"
            }
        }
    }

    fun prepareDraftPdfPreview(context: Context, onReady: () -> Unit) {
        val error = validateForActiveOrExport(requireMeals = true)
        if (error != null) {
            _statusMessage.value = error
            return
        }
        viewModelScope.launch {
            val current = _draft.value.copy(timestampLabel = currentTimestampLabel())
            val savedId = repository.saveFullPlan(current.toEntity(current.status), current.meals, current.labs)
            _draft.update { it.copy(id = savedId, timestampLabel = current.timestampLabel) }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            scheduleAutoEncryptedBackup()
            val entity = current.toEntity(current.status).copy(id = savedId)
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.generatePlanPdf(
                    context = context,
                    plan = entity,
                    meals = current.meals,
                    labs = current.labs,
                    measurementSystem = currentSettings.measurementSystem,
                    settings = currentSettings,
                )
            }
            result.onSuccess { file ->
                _pdfPreview.value = PdfPreviewPayload(file, entity.patientName, entity.opdId)
                onReady()
            }.onFailure {
                _statusMessage.value = "Unable to generate PDF preview"
            }
        }
    }

    fun prepareSavedPlanPdfPreview(context: Context, planId: Long, onReady: () -> Unit) {
        viewModelScope.launch {
            val entity = repository.getPlanById(planId) ?: run {
                _statusMessage.value = "Diet plan not found"
                return@launch
            }
            val meals = repository.getMealsForPlan(planId)
            val labs = repository.getLabsForPlan(planId)
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.generatePlanPdf(
                    context = context,
                    plan = entity,
                    meals = meals,
                    labs = labs,
                    measurementSystem = currentSettings.measurementSystem,
                    settings = currentSettings,
                )
            }
            result.onSuccess { file ->
                _pdfPreview.value = PdfPreviewPayload(file, entity.patientName.ifBlank { "Untitled Draft" }, entity.opdId)
                onReady()
            }.onFailure {
                _statusMessage.value = "Unable to generate PDF preview"
            }
        }
    }

    fun clearPdfPreview() {
        _pdfPreview.value = null
    }

    suspend fun getMealsForPlan(planId: Long): List<MealItemEntity> = repository.getMealsForPlan(planId)
    suspend fun getLabsForPlan(planId: Long): List<LabParameterEntity> = repository.getLabsForPlan(planId)

    fun applyTemplateToDraft(template: DietTemplateEntity) {
        val tags = template.conditionTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val carbsG = ((template.targetKcal * (template.carbsPct / 100.0)) / 4.0).roundToInt()
        val proteinG = ((template.targetKcal * (template.proteinPct / 100.0)) / 4.0).roundToInt()
        val fatG = ((template.targetKcal * (template.fatPct / 100.0)) / 9.0).roundToInt()
        _draft.update { state ->
            state.copy(
                conditions = state.conditions + tags,
                targetKcal = template.targetKcal,
                targetCarbsG = carbsG,
                targetProteinG = proteinG,
                targetFatG = fatG,
                sodiumLimitMg = template.sodiumMaxMg,
                potassiumLimitMg = template.potassiumMaxMg,
                activeTab = BuilderTab.PLAN,
            )
        }
        _statusMessage.value = "Applied ${template.name}"
    }

    fun deletePlan(planId: Long) {
        viewModelScope.launch {
            repository.deletePlan(planId)
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Diet plan deleted"
        }
    }

    fun duplicateTemplate(template: DietTemplateEntity) {
        viewModelScope.launch {
            repository.duplicateTemplate(template)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Template copied"
        }
    }

    fun saveTemplate(template: DietTemplateEntity, onDone: () -> Unit) {
        viewModelScope.launch {
            autoSaveMutex.withLock {
                repository.saveTemplate(
                    template.copy(
                        isDraft = false,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
                scheduleAutoEncryptedBackup()
                _statusMessage.value = "Template saved"
                onDone()
            }
        }
    }

    fun saveTemplateDraft(
        template: DietTemplateEntity,
        silent: Boolean = true,
        onSaved: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            autoSaveMutex.withLock {
                val savedId = repository.saveTemplate(
                    template.copy(
                        isDraft = true,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
                scheduleAutoEncryptedBackup()
                onSaved(savedId)
                if (!silent) _statusMessage.value = "Template draft saved"
            }
        }
    }

    fun deleteTemplate(id: Long) {
        viewModelScope.launch {
            repository.deleteTemplate(id)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Template deleted"
        }
    }

    suspend fun getTemplateById(id: Long): DietTemplateEntity? = repository.getTemplateById(id)

    fun saveRecipeWithIngredients(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            autoSaveMutex.withLock {
                repository.saveRecipeWithIngredients(
                    recipe.copy(
                        isDraft = false,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                    ingredients,
                )
                scheduleAutoEncryptedBackup()
                _statusMessage.value = "Recipe saved"
                onDone()
            }
        }
    }

    fun saveRecipeDraft(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
        silent: Boolean = true,
        onSaved: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            autoSaveMutex.withLock {
                val savedId = repository.saveRecipeWithIngredients(
                    recipe.copy(
                        isDraft = true,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                    ingredients,
                )
                scheduleAutoEncryptedBackup()
                onSaved(savedId)
                if (!silent) _statusMessage.value = "Recipe draft saved"
            }
        }
    }

    fun deleteRecipe(context: Context, id: Long) {
        viewModelScope.launch {
            val existing = repository.getRecipeById(id)
            if (existing != null && existing.imagePath.isNotBlank()) {
                RecipeImageStore.deleteImage(context, existing.imagePath)
            }
            repository.deleteRecipe(id)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Recipe deleted"
        }
    }

    fun shareRecipePdf(context: Context, recipeId: Long) {
        viewModelScope.launch {
            val recipe = repository.getRecipeById(recipeId) ?: run {
                _statusMessage.value = "Recipe not found"
                return@launch
            }
            val ingredients = repository.getIngredientsForRecipe(recipeId)
            shareRecipeEntityPdf(context, recipe, ingredients)
        }
    }

    fun shareRecipeEntityPdf(
        context: Context,
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
    ) {
        viewModelScope.launch {
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ShareableLibraryPdfCodec.exportRecipePdf(context, recipe, ingredients, currentSettings)
                    .onSuccess { file ->
                        ShareableLibraryPdfCodec.sharePdfFile(context, file, recipe.name.ifBlank { "Recipe" })
                    }
            }
            if (result.isSuccess) {
                _statusMessage.value = "Sharing recipe PDF"
            } else {
                _statusMessage.value = "Unable to export recipe PDF"
            }
        }
    }

    fun shareTemplatePdf(context: Context, template: DietTemplateEntity) {
        viewModelScope.launch {
            val currentSettings = repository.settings.first()
            val result = withContext(Dispatchers.IO) {
                ShareableLibraryPdfCodec.exportTemplatePdf(context, template, currentSettings)
                    .onSuccess { file ->
                        ShareableLibraryPdfCodec.sharePdfFile(context, file, template.name.ifBlank { "Template" })
                    }
            }
            if (result.isSuccess) {
                _statusMessage.value = "Sharing template PDF"
            } else {
                _statusMessage.value = "Unable to export template PDF"
            }
        }
    }

    fun importLibraryPdfFromUri(
        context: Context,
        uri: Uri,
        onPreview: (ImportedLibraryPayload) -> Unit,
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShareableLibraryPdfCodec.importFromPdfUri(context, uri)
            }
            result.onSuccess { payload ->
                onPreview(payload)
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "This PDF does not contain valid Sunkita data."
            }
        }
    }

    fun confirmImportLibraryPayload(
        context: Context,
        payload: ImportedLibraryPayload,
        onComplete: (tab: String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            when (payload) {
                is ImportedLibraryPayload.RecipePayload -> {
                    val savedImagePath = withContext(Dispatchers.IO) {
                        if (payload.thumbnailBase64.isNotBlank()) {
                            RecipeImageStore.saveFromBase64Thumbnail(context, payload.thumbnailBase64).orEmpty()
                        } else {
                            ""
                        }
                    }
                    repository.saveRecipeWithIngredients(
                        payload.recipe.copy(
                            id = 0L,
                            isDraft = false,
                            source = RecipeSources.IMPORTED,
                            imagePath = savedImagePath,
                            updatedAtMillis = now,
                        ),
                        payload.ingredients.map { it.copy(id = 0L, recipeId = 0L) },
                    )
                    scheduleAutoEncryptedBackup()
                    _statusMessage.value = "Imported recipe: ${payload.recipe.name}"
                    onComplete("recipes")
                }
                is ImportedLibraryPayload.TemplatePayload -> {
                    repository.saveTemplate(
                        payload.template.copy(
                            id = 0L,
                            isDraft = false,
                            source = RecipeSources.IMPORTED,
                            updatedAtMillis = now,
                        ),
                    )
                    scheduleAutoEncryptedBackup()
                    _statusMessage.value = "Imported template: ${payload.template.name}"
                    onComplete("templates")
                }
            }
        }
    }

    fun addScaledRecipeToActiveSlot(
        recipe: RecipeEntity,
        scaleFactor: Double,
        customLabel: String = "",
    ) {
        val safeScale = scaleFactor.coerceIn(0.2, 5.0)
        val scaledGrams = (recipe.portionGrams * safeScale).coerceIn(1.0, 5000.0)
        val factor = scaledGrams / 100.0
        val label = customLabel.ifBlank {
            "${ClinicalValidator.formatClinicalNumber(scaledGrams)} g (${"%.2f".format(safeScale)}x)"
        }
        _draft.update { state ->
            val newItem = MealItemEntity(
                id = nextTempId(),
                planId = state.id,
                slotName = state.activeSlot,
                foodName = recipe.name,
                source = if (recipe.source == RecipeSources.PROTEIN_ATLAS) "ProteinAtlas" else "Recipe",
                state = FoodState.COOKED,
                grams = scaledGrams,
                measureLabel = label,
                kcal = recipe.kcalPer100g * factor,
                carbsG = recipe.carbsPer100g * factor,
                proteinG = recipe.proteinPer100g * factor,
                fatG = recipe.fatPer100g * factor,
                fibreG = recipe.fibrePer100g * factor,
                sodiumMg = recipe.sodiumMgPer100g * factor,
                potassiumMg = recipe.potassiumMgPer100g * factor,
                sortOrder = state.meals.size,
                dayNumber = state.activeDay.coerceIn(1, state.totalDays.coerceIn(1, 7)),
            )
            state.copy(meals = state.meals + newItem)
        }
    }

    fun saveScaledRecipeCopy(
        recipe: RecipeEntity,
        ingredients: List<RecipeIngredientEntity>,
        targetKcal: Int,
        onDone: (Long) -> Unit = {},
    ) {
        viewModelScope.launch {
            val baseServingKcal = (recipe.kcalPer100g * recipe.portionGrams / 100.0).coerceAtLeast(1.0)
            val scale = (targetKcal.toDouble() / baseServingKcal).coerceIn(0.2, 5.0)
            val scaledPortion = (recipe.portionGrams * scale).roundToInt().coerceAtLeast(10)
            val scaledYield = (recipe.cookedYieldGrams * scale).coerceAtLeast(10.0)
            val scaledIngredients = ingredients.map { it.copy(id = 0L, recipeId = 0L, grams = it.grams * scale) }
            val copyName = "${recipe.name} ($targetKcal kcal)"
            val savedId = repository.saveRecipeWithIngredients(
                recipe.copy(
                    id = 0L,
                    name = copyName,
                    portionGrams = scaledPortion,
                    cookedYieldGrams = scaledYield,
                    isDraft = false,
                    source = RecipeSources.CUSTOM,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
                scaledIngredients,
            )
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Saved customized recipe ($targetKcal kcal)"
            onDone(savedId)
        }
    }

    suspend fun getRecipeById(id: Long): RecipeEntity? = repository.getRecipeById(id)
    suspend fun getIngredientsForRecipe(recipeId: Long): List<RecipeIngredientEntity> =
        repository.getIngredientsForRecipe(recipeId)

    fun triggerSync(targetSourceId: String? = null) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val prefs = repository.settings.first()
            val report = FoodDataSyncManager.syncFromManifest(
                repository = repository,
                customBaseUrl = prefs.customDatasetsUrl,
                targetSourceId = targetSourceId,
            )
            if (report.overallSuccess) {
                val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                repository.setLastSyncLabel(fmt.format(Date()))
            }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            _isSyncing.value = false
            _statusMessage.value = report.summaryMessage
        }
    }

    fun importDatasetFromUri(
        context: Context,
        sourceId: String,
        sourceUri: Uri,
        fileName: String,
        replaceExisting: Boolean,
    ) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val outcome = withContext(Dispatchers.IO) {
                val stream = context.contentResolver.openInputStream(sourceUri)
                    ?: return@withContext null
                FoodDataSyncManager.importLocalDataset(
                    repository = repository,
                    sourceId = sourceId,
                    fileName = fileName,
                    stream = stream,
                    replaceExisting = replaceExisting,
                )
            }
            _isSyncing.value = false
            if (outcome == null) {
                _statusMessage.value = "Unable to open selected file."
            } else {
                if (outcome.success) {
                    val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                    repository.setLastSyncLabel(fmt.format(Date()))
                }
                _statusMessage.value = outcome.message
            }
        }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoSync(enabled)
            SunkitaSyncWorker.schedulePeriodicWifiSync(getApplication(), enabled)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = if (enabled) {
                "Background Wi-Fi sync scheduled"
            } else {
                "Background Wi-Fi sync paused"
            }
        }
    }

    fun setHideLabs(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHideLabs(enabled)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setShowMacrosOnPdfDefault(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShowMacrosOnPdfDefault(enabled)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setDietitianProfile(name: String, designation: String, phone: String, email: String) {
        viewModelScope.launch {
            repository.setDietitianProfile(name, designation, phone, email)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Dietitian profile saved"
        }
    }

    fun setDefaultEquation(equation: String) {
        viewModelScope.launch {
            repository.setDefaultEquation(equation)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUseDynamicColor(enabled)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricLockEnabled(enabled)
            scheduleAutoEncryptedBackup()
        }
    }

    fun setMeasurementSystem(system: MeasurementSystem) {
        viewModelScope.launch {
            repository.setMeasurementSystem(system)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = "Units set to ${system.label}"
        }
    }

    fun setUsdaApiKey(apiKey: String) {
        viewModelScope.launch {
            repository.setUsdaApiKey(apiKey)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = if (apiKey.isBlank()) {
                "USDA key cleared (using DEMO_KEY)"
            } else {
                "Personal USDA API key saved locally"
            }
        }
    }

    fun setCustomDatasetsUrl(url: String) {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true)) {
            _statusMessage.value = "Dataset host URL must start with https://"
            return
        }
        viewModelScope.launch {
            repository.setCustomDatasetsUrl(trimmed)
            scheduleAutoEncryptedBackup()
            _statusMessage.value = if (trimmed.isEmpty()) {
                "Dataset host reset to default"
            } else {
                "Dataset host URL saved"
            }
        }
    }

    fun exportEncryptedBackup(
        context: Context,
        destinationUri: Uri,
        passphrase: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        if (_isBusyBackup.value) return
        val chars = passphrase.toCharArray()
        viewModelScope.launch {
            _isBusyBackup.value = true
            val result = withContext(Dispatchers.IO) {
                try {
                    val snapshot = repository.createBackupSnapshot()
                    val encryptedJson = EncryptedBackupManager.encryptSnapshot(snapshot, chars).getOrThrow()
                    val stream = context.contentResolver.openOutputStream(destinationUri)
                        ?: error("Unable to open selected destination file.")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                        writer.write(encryptedJson)
                    }
                    Result.success(snapshot.summaryLabel)
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    Arrays.fill(chars, '\u0000')
                }
            }
            _isBusyBackup.value = false
            result.onSuccess { summary ->
                val label = currentTimestampLabel()
                repository.setLastBackupLabel(label)
                _statusMessage.value = "Encrypted backup saved ($summary)"
                onComplete(true, summary)
            }.onFailure { err ->
                val msg = err.message ?: "Backup export failed."
                _statusMessage.value = msg
                onComplete(false, msg)
            }
        }
    }

    fun decryptBackupFile(
        context: Context,
        sourceUri: Uri,
        passphrase: String,
        onResult: (Result<BackupSnapshot>) -> Unit,
    ) {
        if (_isBusyBackup.value) return
        val chars = passphrase.toCharArray()
        viewModelScope.launch {
            _isBusyBackup.value = true
            val result = withContext(Dispatchers.IO) {
                try {
                    val stream = context.contentResolver.openInputStream(sourceUri)
                        ?: error("Unable to read selected backup file.")
                    val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    EncryptedBackupManager.decryptSnapshot(raw, chars)
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    Arrays.fill(chars, '\u0000')
                }
            }
            _isBusyBackup.value = false
            onResult(result)
        }
    }

    fun applyBackupRestore(snapshot: BackupSnapshot, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusyBackup.value = true
            val res = withContext(Dispatchers.IO) {
                runCatching { repository.restoreFromBackup(snapshot) }
            }
            _isBusyBackup.value = false
            res.onSuccess {
                repository.setLastBackupLabel("Restored ${currentTimestampLabel()}")
                SunkitaSyncWorker.schedulePeriodicWifiSync(getApplication(), snapshot.autoSyncOnWifi)
                RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
                _statusMessage.value = "Backup restored (${snapshot.summaryLabel})"
                onComplete()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Restore failed"
            }
        }
    }

    fun checkForUpdates() {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            when (val result = AppUpdateChecker.checkForUpdates()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableUpdate.value = result.info
                }
                UpdateCheckResult.UpToDate -> {
                    _statusMessage.value = "You're up to date (v${com.example.BuildConfig.VERSION_NAME})"
                }
                UpdateCheckResult.NotConfigured -> {
                    _statusMessage.value = "Updates activate on builds published via GitHub Actions"
                }
                is UpdateCheckResult.Unavailable -> {
                    _statusMessage.value = result.reason
                }
            }
            _isCheckingUpdates.value = false
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    private fun currentTimestampLabel(): String {
        val fmt = SimpleDateFormat("dd MMM · hh:mm a", Locale.getDefault())
        return fmt.format(Date())
    }
}
