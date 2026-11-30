package com.example

import com.example.localization.AppLanguage
import com.example.localization.EnStrings
import com.example.localization.UkStrings
import com.example.localization.stringsFor
import com.example.model.ActivityAction
import com.example.model.AnimalRecord
import com.example.model.AnimalSex
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.MediaType
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.isValidWebUrl
import com.example.viewmodel.PawGuardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PawGuardUnitTest {

    @Test
    fun `enum deserialization falls back safely on unknown values`() {
        assertEquals(AnimalStatus.PLACED, AnimalStatus.fromRaw("PLACED"))
        assertEquals(AnimalStatus.ON_STREET, AnimalStatus.fromRaw("INVALID_STATUS"))
        assertEquals(AnimalSpecies.CAT, AnimalSpecies.fromRaw("cat"))
        assertEquals(AnimalSpecies.DOG, AnimalSpecies.fromRaw(null))
        assertEquals(AnimalSex.FEMALE, AnimalSex.fromRaw("FEMALE"))
        assertEquals(AnimalSex.UNKNOWN, AnimalSex.fromRaw("other"))
        assertEquals(UserRole.ADMIN, UserRole.fromRaw("admin"))
        assertEquals(UserRole.VIEWER, UserRole.fromRaw("unknown_role"))
        assertEquals(MediaType.MEDICAL_CARD, MediaType.fromRaw("MEDICAL_CARD"))
        assertEquals(ActivityAction.STATUS_CHANGED, ActivityAction.fromRaw("STATUS_CHANGED"))
    }

    @Test
    fun `user role write permissions enforce access levels`() {
        assertTrue(UserRole.ADMIN.canWrite())
        assertTrue(UserRole.VOLUNTEER.canWrite())
        assertFalse(UserRole.VIEWER.canWrite())
    }

    @Test
    fun `english and ukrainian localization cover all four statuses`() {
        assertEquals(EnStrings, stringsFor(AppLanguage.EN))
        assertEquals(UkStrings, stringsFor(AppLanguage.UK))
        assertEquals(AppLanguage.UK, AppLanguage.fromCode("uk"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("fr"))

        assertEquals("Placed", AnimalStatus.PLACED.label(EnStrings))
        assertEquals("In a shelter", AnimalStatus.IN_SHELTER.label(EnStrings))
        assertEquals("In foster care", AnimalStatus.IN_FOSTER.label(EnStrings))
        assertEquals("On the street", AnimalStatus.ON_STREET.label(EnStrings))

        assertEquals("Прилаштовано", AnimalStatus.PLACED.label(UkStrings))
        assertEquals("У притулку", AnimalStatus.IN_SHELTER.label(UkStrings))
        assertEquals("На перетримці", AnimalStatus.IN_FOSTER.label(UkStrings))
        assertEquals("На вулиці", AnimalStatus.ON_STREET.label(UkStrings))
    }

    @Test
    fun `animal record defaults and helpers are null-safe`() {
        val defaultAnimal = AnimalRecord()
        assertEquals(AnimalSpecies.DOG, defaultAnimal.resolvedSpecies())
        assertEquals(AnimalStatus.ON_STREET, defaultAnimal.resolvedStatus())
        assertEquals(AnimalSex.UNKNOWN, defaultAnimal.resolvedSex())
        assertFalse(defaultAnimal.urgentAdoption)
    }

    @Test
    fun `video url validator accepts http and https and rejects unsafe schemes`() {
        assertTrue(isValidWebUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(isValidWebUrl("http://example.com/rescue/video.mp4"))
        assertTrue(isValidWebUrl("  https://drive.google.com/file/d/12345/view  "))

        assertFalse(isValidWebUrl(null))
        assertFalse(isValidWebUrl(""))
        assertFalse(isValidWebUrl("   "))
        assertFalse(isValidWebUrl("javascript:alert(1)"))
        assertFalse(isValidWebUrl("file:///etc/passwd"))
        assertFalse(isValidWebUrl("tel:+380441234567"))
        assertFalse(isValidWebUrl("intent://scan/#Intent;end"))
        assertFalse(isValidWebUrl("https://example.com/has space"))
        assertFalse(isValidWebUrl("ftp://example.com/file.mp4"))
    }

    @Test
    fun `cold start role defaults to least-privilege VIEWER until profile loads`() {
        assertEquals(
            UserRole.VIEWER,
            PawGuardViewModel.resolveSafeUserRole(
                profile = null,
                authEmail = "volunteer@example.com",
                isEmailVerified = true
            )
        )
        assertEquals(
            UserRole.VIEWER,
            PawGuardViewModel.resolveSafeUserRole(
                profile = null,
                authEmail = "punkfranuk@gmail.com",
                isEmailVerified = false
            )
        )
        assertEquals(
            UserRole.ADMIN,
            PawGuardViewModel.resolveSafeUserRole(
                profile = null,
                authEmail = "punkfranuk@gmail.com",
                isEmailVerified = true
            )
        )
        assertEquals(
            UserRole.VOLUNTEER,
            PawGuardViewModel.resolveSafeUserRole(
                profile = UserProfile(uid = "u1", role = "volunteer"),
                authEmail = "volunteer@example.com",
                isEmailVerified = true
            )
        )
    }

    @Test
    fun `audit action labels are localized in English and Ukrainian`() {
        assertEquals("Animal added", EnStrings.actionLabel(ActivityAction.ANIMAL_CREATED.name))
        assertEquals("Status changed", EnStrings.actionLabel(ActivityAction.STATUS_CHANGED.name))
        assertEquals("Додано тварину", UkStrings.actionLabel(ActivityAction.ANIMAL_CREATED.name))
        assertEquals("Змінено статус", UkStrings.actionLabel(ActivityAction.STATUS_CHANGED.name))
        assertEquals("Видалено запис", UkStrings.actionLabel(ActivityAction.ANIMAL_DELETED.name))
        assertEquals("Експортовано звіт", UkStrings.actionLabel(ActivityAction.REPORT_EXPORTED.name))
    }
}
