package com.example

import com.example.data.ClinicalEngine
import com.example.data.ClinicalSettings
import com.example.data.ThemeMode
import com.example.ui.DraftPlanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ClinicalDefaultsAndOpdTest {

    @Test
    fun clinicalSettings_defaultsToLightThemeAndLockOff() {
        val defaults = ClinicalSettings()
        assertEquals(ThemeMode.LIGHT, defaults.themeMode)
        assertFalse(defaults.biometricLockEnabled)
    }

    @Test
    fun draftPlanState_preservesBlankOpdIdWithoutFabricatingPlaceholders() {
        val draft = DraftPlanState(patientName = "Riya Nair", opdId = "   ")
        val entity = draft.toEntity()
        assertEquals("Riya Nair", entity.patientName)
        assertEquals("", entity.opdId)
    }

    @Test
    fun formatPatientTitle_omitsSeparatorWhenOpdIsBlank() {
        assertEquals("Riya Nair", ClinicalEngine.formatPatientTitle("Riya Nair", ""))
        assertEquals("Riya Nair", ClinicalEngine.formatPatientTitle("Riya Nair", "   "))
        assertEquals("Riya Nair · OPD-402", ClinicalEngine.formatPatientTitle("Riya Nair", "OPD-402"))
        assertEquals("Untitled Draft", ClinicalEngine.formatPatientTitle("", ""))
    }

    @Test
    fun safePdfFileSlug_fallsBackFromOpdToPatientNameToPlanId() {
        assertEquals("OPD-402", ClinicalEngine.safePdfFileSlug("Riya Nair", "OPD-402", 7L))
        assertEquals("Riya_Nair", ClinicalEngine.safePdfFileSlug("Riya Nair", "", 7L))
        assertEquals("plan_7", ClinicalEngine.safePdfFileSlug("", "", 7L))
        assertEquals("plan_9", ClinicalEngine.safePdfFileSlug("   ", "///", 9L))
    }
}
