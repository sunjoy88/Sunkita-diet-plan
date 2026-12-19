package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClinicalEngine
import com.example.data.ClinicalSettings
import com.example.data.SettingsStore
import com.example.data.SunkitaRepository
import com.example.data.ThemeMode
import com.example.data.db.SunkitaDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodState
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.PlanStatus
import com.example.data.model.RecipeEntity
import com.example.util.AppUpdateChecker
import com.example.util.BackupSnapshot
import com.example.util.ClinicalPdfExporter
import com.example.util.EncryptedBackupManager
import com.example.util.ReleaseUpdateInfo
import com.example.util.SunkitaSyncWorker
import com.example.util.UpdateCheckResult
import com.example.widget.RecentPlansWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val opdId: String = "OPD-${(4830..4999).random()}",
    val age: Int = 45,
    val sex: String = "Male",
    val activityLevel: String = "Sedentary",
    val heightCm: Double = 168.0,
    val weightKg: Double = 70.0,
    val waistCm: Double = 88.0,
    val bodyFatPct: Double = 24.0,
    val physioStatus: String = "None",
    val conditions: Set<String> = emptySet(),
    val equation: String = "ICMR-NIN 2020",
    val targetKcal: Int = 1850,
    val targetCarbsG: Int = 240,
    val targetProteinG: Int = 74,
    val targetFatG: Int = 52,
    val targetFibreG: Int = 32,
    val sodiumLimitMg: Int = 1500,
    val potassiumLimitMg: Int = 2500,
    val hideLabsOnPdf: Boolean = true,
    val passwordProtectPdf: Boolean = false,
    val status: String = PlanStatus.ACTIVE,
    val versionTag: String = "v1.0",
    val timestampLabel: String = "Today · Just now",
    val slots: List<String> = listOf("Early", "Breakfast", "Lunch", "Evening", "Dinner"),
    val activeSlot: String = "Lunch",
    val meals: List<MealItemEntity> = emptyList(),
    val labs: List<LabParameterEntity> = emptyList(),
    val labAlertDismissed: Boolean = false,
    val activeTab: BuilderTab = BuilderTab.DETAILS,
    val patientStep: Int = 1,
) {
    fun toEntity(statusOverride: String = status): DietPlanEntity = DietPlanEntity(
        id = id,
        patientName = patientName.ifBlank { "Unnamed Patient" },
        opdId = opdId.ifBlank { "OPD-NEW" },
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
        passwordProtectPdf = passwordProtectPdf,
        timestampLabel = timestampLabel,
        versionTag = versionTag,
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

    private var tempLocalIdCounter = -1L
    private fun nextTempId(): Long = tempLocalIdCounter--

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            val prefs = repository.settings.first()
            SunkitaSyncWorker.schedulePeriodicWifiSync(getApplication(), prefs.autoSyncOnWifi)
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            _isSeeded.value = true
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun startNewPlan(initialTab: BuilderTab = BuilderTab.DETAILS) {
        viewModelScope.launch {
            val prefs = repository.settings.first()
            val eq = prefs.defaultEquation
            val targets = ClinicalEngine.computeDailyTargets(
                equation = eq, age = 46, sex = "Male", activityLevel = "Sedentary",
                heightCm = 168.0, weightKg = 72.0, physioStatus = "None", conditions = setOf("Diabetes"),
            )
            _draft.value = DraftPlanState(
                id = 0L,
                patientName = "",
                opdId = "OPD-${(4830..4999).random()}",
                age = 46,
                sex = "Male",
                activityLevel = "Sedentary",
                heightCm = 168.0,
                weightKg = 72.0,
                waistCm = 90.0,
                bodyFatPct = 26.0,
                physioStatus = "None",
                conditions = setOf("Diabetes"),
                equation = eq,
                targetKcal = targets.kcal,
                targetCarbsG = targets.carbsG,
                targetProteinG = targets.proteinG,
                targetFatG = targets.fatG,
                targetFibreG = targets.fibreG,
                sodiumLimitMg = 2000,
                potassiumLimitMg = 3500,
                hideLabsOnPdf = prefs.hideLabsOnPdf,
                timestampLabel = currentTimestampLabel(),
                activeTab = initialTab,
                patientStep = 1,
            )
        }
    }

    fun loadExistingPlan(planId: Long, initialTab: BuilderTab = BuilderTab.PLAN) {
        viewModelScope.launch {
            val entity = repository.getPlanById(planId) ?: return@launch
            val meals = repository.getMealsForPlan(planId)
            val labs = repository.getLabsForPlan(planId)
            val slotsFromMeals = meals.map { it.slotName }.distinct()
            val defaultSlots = listOf("Early", "Breakfast", "Lunch", "Evening", "Dinner")
            val mergedSlots = (defaultSlots + slotsFromMeals).distinct()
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
                passwordProtectPdf = entity.passwordProtectPdf,
                status = entity.status,
                versionTag = entity.versionTag,
                timestampLabel = entity.timestampLabel,
                slots = mergedSlots,
                activeSlot = "Lunch",
                meals = meals,
                labs = labs,
                activeTab = initialTab,
                patientStep = 1,
            )
        }
    }

    fun updateDraft(transform: (DraftPlanState) -> DraftPlanState) {
        _draft.update(transform)
    }

    fun recalculateTargetsFromAnthropometrics() {
        _draft.update { state ->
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
            val guardrails = ClinicalEngine.resolveGuardrails(state.conditions)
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
            )
        }
    }

    fun addCustomCondition(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _draft.update { state ->
            val next = state.conditions + trimmed
            val guardrails = ClinicalEngine.resolveGuardrails(next)
            state.copy(
                conditions = next,
                sodiumLimitMg = guardrails.sodiumMaxMg,
                potassiumLimitMg = guardrails.potassiumMaxMg,
            )
        }
    }

    fun addMealSlot(slotName: String) {
        val trimmed = slotName.trim()
        if (trimmed.isEmpty()) return
        _draft.update { state ->
            if (state.slots.any { it.equals(trimmed, ignoreCase = true) }) {
                state.copy(activeSlot = state.slots.first { it.equals(trimmed, ignoreCase = true) })
            } else {
                state.copy(slots = state.slots + trimmed, activeSlot = trimmed)
            }
        }
    }

    fun addFoodToActiveSlot(food: FoodItemEntity, grams: Double, measureLabel: String) {
        val scaled = ClinicalEngine.scaleFood(food, grams)
        _draft.update { state ->
            val newItem = MealItemEntity(
                id = nextTempId(),
                planId = state.id,
                slotName = state.activeSlot,
                foodName = food.name,
                source = food.source,
                state = food.state,
                grams = grams,
                measureLabel = measureLabel,
                kcal = scaled.kcal,
                carbsG = scaled.carbsG,
                proteinG = scaled.proteinG,
                fatG = scaled.fatG,
                fibreG = scaled.fibreG,
                sodiumMg = scaled.sodiumMg,
                potassiumMg = scaled.potassiumMg,
                sortOrder = state.meals.size,
            )
            state.copy(meals = state.meals + newItem)
        }
    }

    fun addRecipeToActiveSlot(recipe: RecipeEntity, grams: Double) {
        val factor = grams / 100.0
        _draft.update { state ->
            val newItem = MealItemEntity(
                id = nextTempId(),
                planId = state.id,
                slotName = state.activeSlot,
                foodName = recipe.name,
                source = "Recipe",
                state = FoodState.COOKED,
                grams = grams,
                measureLabel = "${grams.roundToInt()} g cooked",
                kcal = recipe.kcalPer100g * factor,
                carbsG = recipe.carbsPer100g * factor,
                proteinG = recipe.proteinPer100g * factor,
                fatG = recipe.fatPer100g * factor,
                fibreG = recipe.fibrePer100g * factor,
                sodiumMg = recipe.sodiumMgPer100g * factor,
                potassiumMg = recipe.potassiumMgPer100g * factor,
                sortOrder = state.meals.size,
            )
            state.copy(meals = state.meals + newItem)
        }
    }

    fun updateMealItemGrams(itemId: Long, newGrams: Double) {
        val safeGrams = newGrams.coerceAtLeast(1.0)
        _draft.update { state ->
            val updated = state.meals.map { item ->
                if (item.id == itemId && item.grams > 0.0) {
                    val ratio = safeGrams / item.grams
                    item.copy(
                        grams = safeGrams,
                        measureLabel = "${safeGrams.roundToInt()} g ${item.state.lowercase()}",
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
        val flag = when {
            name.contains("HbA1c", true) && value > 5.6 -> "High"
            name.contains("K+", true) && value > 5.1 -> "High"
            name.contains("K+", true) && value < 3.5 -> "Low"
            name.contains("eGFR", true) && value < 60 -> "Low"
            name.contains("Sugar", true) && value > 125 -> "High"
            else -> "Normal"
        }
        _draft.update { state ->
            val newLab = LabParameterEntity(
                id = nextTempId(),
                planId = state.id,
                name = name.trim(),
                refRange = refRange.ifBlank { "Custom" },
                value = value,
                unit = unit.ifBlank { "units" },
                altUnit = altUnit,
                flag = flag,
            )
            state.copy(labs = state.labs + newLab)
        }
    }

    fun updateLabValue(labId: Long, newValue: Double) {
        _draft.update { state ->
            val next = state.labs.map { lab ->
                if (lab.id == labId) lab.copy(value = newValue) else lab
            }
            state.copy(labs = next)
        }
    }

    fun toggleLabUnit(labId: Long) {
        _draft.update { state ->
            val next = state.labs.map { lab ->
                if (lab.id == labId && lab.altUnit.isNotBlank()) {
                    val converted = ClinicalEngine.convertLabValue(lab.name, lab.value, lab.unit, lab.altUnit)
                    lab.copy(value = converted, unit = lab.altUnit, altUnit = lab.unit)
                } else lab
            }
            state.copy(labs = next)
        }
    }

    fun saveDraftPlan(status: String = PlanStatus.DRAFT, onSaved: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            val current = _draft.value.copy(timestampLabel = currentTimestampLabel(), status = status)
            val savedId = repository.saveFullPlan(current.toEntity(status), current.meals, current.labs)
            _draft.update { it.copy(id = savedId, status = status, timestampLabel = current.timestampLabel) }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            _statusMessage.value = if (status == PlanStatus.DRAFT) "Draft Saved" else "Plan Saved"
            onSaved?.invoke(savedId)
        }
    }

    fun exportCurrentPlanPdf(context: Context, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val current = _draft.value.copy(status = PlanStatus.SHARED, timestampLabel = currentTimestampLabel())
            val savedId = repository.saveFullPlan(current.toEntity(PlanStatus.SHARED), current.meals, current.labs)
            _draft.update { it.copy(id = savedId, status = PlanStatus.SHARED, timestampLabel = current.timestampLabel) }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.exportAndSharePlan(
                    context = context,
                    plan = current.toEntity(PlanStatus.SHARED).copy(id = savedId),
                    meals = current.meals,
                    labs = current.labs,
                )
            }
            if (result.isSuccess) {
                _statusMessage.value = "PDF Ready"
                onComplete(true)
            } else {
                _statusMessage.value = "Unable to share PDF"
                onComplete(false)
            }
        }
    }

    fun prepareDraftPdfPreview(context: Context, onReady: () -> Unit) {
        viewModelScope.launch {
            val current = _draft.value.copy(timestampLabel = currentTimestampLabel())
            val savedId = repository.saveFullPlan(current.toEntity(current.status), current.meals, current.labs)
            _draft.update { it.copy(id = savedId, timestampLabel = current.timestampLabel) }
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            val entity = current.toEntity(current.status).copy(id = savedId)
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.generatePlanPdf(context, entity, current.meals, current.labs)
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
            val result = withContext(Dispatchers.IO) {
                ClinicalPdfExporter.generatePlanPdf(context, entity, meals, labs)
            }
            result.onSuccess { file ->
                _pdfPreview.value = PdfPreviewPayload(file, entity.patientName, entity.opdId)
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
            _statusMessage.value = "Diet plan deleted"
        }
    }

    fun duplicateTemplate(template: DietTemplateEntity) {
        viewModelScope.launch {
            repository.duplicateTemplate(template)
            _statusMessage.value = "Template copied"
        }
    }

    fun saveTemplate(template: DietTemplateEntity, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.saveTemplate(template)
            _statusMessage.value = "Template saved"
            onDone()
        }
    }

    fun deleteTemplate(id: Long) {
        viewModelScope.launch { repository.deleteTemplate(id) }
    }

    suspend fun getTemplateById(id: Long): DietTemplateEntity? = repository.getTemplateById(id)

    fun saveRecipe(recipe: RecipeEntity, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.saveRecipe(recipe)
            _statusMessage.value = "Recipe saved"
            onDone()
        }
    }

    suspend fun getRecipeById(id: Long): RecipeEntity? = repository.getRecipeById(id)

    fun triggerSync() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            SunkitaSyncWorker.enqueueImmediateSync(getApplication())
            delay(650L)
            repository.setLastSyncLabel("Just now")
            RecentPlansWidgetProvider.refreshAllWidgets(getApplication())
            _isSyncing.value = false
            _statusMessage.value = "Workspace synced & widget refreshed"
        }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoSync(enabled)
            SunkitaSyncWorker.schedulePeriodicWifiSync(getApplication(), enabled)
            _statusMessage.value = if (enabled) {
                "Background Wi-Fi sync scheduled"
            } else {
                "Background Wi-Fi sync paused"
            }
        }
    }

    fun setHideLabs(enabled: Boolean) {
        viewModelScope.launch { repository.setHideLabs(enabled) }
    }

    fun setDefaultEquation(equation: String) {
        viewModelScope.launch { repository.setDefaultEquation(equation) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repository.setUseDynamicColor(enabled) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBiometricLockEnabled(enabled) }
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
        val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        return "Today · ${fmt.format(Date())}"
    }
}
