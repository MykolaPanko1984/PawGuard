package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthUserIdentity
import com.example.fakes.FakeAuthIdentityProvider
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.firebase.isQuotaExceededError
import com.example.model.AnimalRecord
import com.example.model.AnimalSpecies
import com.example.model.AnimalStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.viewmodel.PawGuardTab
import com.example.viewmodel.PawGuardViewModel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuotaFallbackTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun isQuotaExceededError_detectsResourceExhaustedCodeAndMessages() {
        val codeErr = FirebaseFirestoreException(
            "Quota limit exceeded",
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
        )
        assertTrue(isQuotaExceededError(codeErr))
        assertTrue(isQuotaExceededError(RuntimeException("RESOURCE_EXHAUSTED: Free daily read units")))
        assertFalse(isQuotaExceededError(RuntimeException("PERMISSION_DENIED: missing auth")))
    }

    @Test
    fun viewModel_fallsBackToCachedAnimalsInsteadOfBlockingErrorScreenOnQuotaExceeded() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val cachedPet = AnimalRecord(
            id = "pet_cached_1",
            name = "Malyi",
            species = AnimalSpecies.DOG.name,
            status = AnimalStatus.ON_STREET.name,
            latitude = 48.9009,
            longitude = 24.7508
        )
        val repo = FakePawGuardRepository(
            actorUid = "admin_1",
            actorName = "Admin",
            initialAnimals = listOf(cachedPet),
            initialProfile = UserProfile(
                id = "admin_1",
                uid = "admin_1",
                displayName = "Admin",
                email = "punkfranuk@gmail.com",
                role = UserRole.ADMIN.wireValue,
                status = UserStatus.APPROVED.wireValue
            )
        )
        val vm = PawGuardViewModel(
            repository = repo,
            aiService = FakeMedicalCardAiService(),
            connectivityMonitor = FakeConnectivitySource(true),
            languagePreferences = FakeLanguagePreferences(),
            currentUserId = "admin_1",
            appContext = context,
            authIdentityProvider = FakeAuthIdentityProvider(
                AuthUserIdentity(
                    uid = "admin_1",
                    email = "punkfranuk@gmail.com",
                    displayName = "Admin",
                    isEmailVerified = true
                )
            )
        )

        val collectJob = launch { vm.animalsState.collect {} }
        advanceUntilIdle()

        val initialSuccess = vm.animalsState.first { it is UiState.Success } as UiState.Success
        assertEquals(1, initialSuccess.data.size)
        assertFalse(vm.quotaExceeded.value)

        // Simulate Firestore hitting daily free read quota on retry
        repo.animalsLoadError = FirebaseFirestoreException(
            "RESOURCE_EXHAUSTED: Quota limit exceeded",
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
        )
        vm.retryLoadAnimals()
        advanceUntilIdle()

        // App stays open with cached animals and raises non-blocking quota banner instead of UiState.Error
        assertTrue(vm.quotaExceeded.value)
        val afterQuota = vm.animalsState.value
        assertTrue("Expected UiState.Success with cached animals, got $afterQuota", afterQuota is UiState.Success)
        assertEquals(listOf("pet_cached_1"), (afterQuota as UiState.Success).data.map { it.id })

        // Once quota resets and user taps Retry, banner clears cleanly
        repo.animalsLoadError = null
        vm.retryLoadAnimals()
        advanceUntilIdle()
        assertFalse(vm.quotaExceeded.value)

        // Activity logs stay unsubscribed until Admin or Alerts tab is opened
        assertEquals(emptyList<Any>(), vm.activityLogs.value)
        vm.selectTab(PawGuardTab.ADMIN)
        advanceUntilIdle()

        collectJob.cancel()
    }
}
