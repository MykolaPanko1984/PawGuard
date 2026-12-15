package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuthIdentityProvider
import com.example.data.AuthUserIdentity
import com.example.data.HttpWelcomeEmailGateway
import com.example.data.PawGuardRepositoryContract
import com.example.data.UserProfileBootstrapResult
import com.example.data.WelcomeEmailDispatchStatus
import com.example.data.WelcomeEmailGateway
import com.example.fakes.FakeConnectivitySource
import com.example.fakes.FakeLanguagePreferences
import com.example.fakes.FakeMedicalCardAiService
import com.example.fakes.FakePawGuardRepository
import com.example.localization.AppLanguage
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.viewmodel.PawGuardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
@Config(sdk = [34])
class WelcomeVerificationEmailTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var appContext: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appContext = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun parseWebhookResponseStatus_mapsAllAppsScriptStatusesSafely() {
        assertEquals(
            WelcomeEmailDispatchStatus.SENT,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("""{"ok":true,"status":"sent"}""")
        )
        assertEquals(
            WelcomeEmailDispatchStatus.SENT,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("""{"ok":true,"status":"already_sent"}""")
        )
        assertEquals(
            WelcomeEmailDispatchStatus.SENT,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("""{"ok":true,"status":"not_pending"}""")
        )
        assertEquals(
            WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus(
                """{"ok":true,"status":"awaiting_email_verification"}"""
            )
        )
        assertEquals(
            WelcomeEmailDispatchStatus.FALLBACK,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("""{"ok":false,"status":"rate_limited"}""")
        )
        assertEquals(
            WelcomeEmailDispatchStatus.FALLBACK,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("not-json")
        )
        assertEquals(
            WelcomeEmailDispatchStatus.FALLBACK,
            HttpWelcomeEmailGateway.parseWebhookResponseStatus("")
        )
    }

    @Test
    fun httpGatewayIsConfigured_requiresHttpsAndNonEmulator() {
        val valid = HttpWelcomeEmailGateway(
            appContext = appContext,
            webhookUrl = "https://script.google.com/macros/s/test/exec",
            isEmulator = false
        )
        assertTrue(valid.isConfigured())

        val emulator = HttpWelcomeEmailGateway(
            appContext = appContext,
            webhookUrl = "https://script.google.com/macros/s/test/exec",
            isEmulator = true
        )
        assertFalse(emulator.isConfigured())

        val insecure = HttpWelcomeEmailGateway(
            appContext = appContext,
            webhookUrl = "http://script.google.com/macros/s/test/exec",
            isEmulator = false
        )
        assertFalse(insecure.isConfigured())

        val blank = HttpWelcomeEmailGateway(
            appContext = appContext,
            webhookUrl = "",
            isEmulator = false
        )
        assertFalse(blank.isConfigured())
    }

    @Test
    fun newVerifiedPendingVolunteer_opensModalAndSendsLocalizedEmailOnce() = runTest {
        val pendingProfile = UserProfile(
            id = "new_vol_1",
            uid = "new_vol_1",
            displayName = "Olena",
            email = "olena@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue,
            preferredLanguage = "uk"
        )
        val repo = BootstrapMetaRepository(
            delegate = FakePawGuardRepository(actorUid = "new_vol_1", initialProfile = pendingProfile),
            bootstrapResult = UserProfileBootstrapResult(profile = pendingProfile, isNewUser = true)
        )
        val gateway = FakeWelcomeEmailGateway(configured = true, nextStatus = WelcomeEmailDispatchStatus.SENT)
        val auth = TokenAuthIdentityProvider(
            identity = AuthUserIdentity(
                uid = "new_vol_1",
                displayName = "Olena",
                email = "olena@example.com",
                isEmailVerified = true
            ),
            token = "valid-firebase-id-token-1234567890"
        )

        val vm = PawGuardViewModel(
            repository = repo,
            aiService = FakeMedicalCardAiService(),
            connectivityMonitor = FakeConnectivitySource(true),
            languagePreferences = FakeLanguagePreferences(AppLanguage.UK),
            currentUserId = "new_vol_1",
            appContext = appContext,
            authIdentityProvider = auth,
            welcomeEmailGateway = gateway
        )
        advanceUntilIdle()

        val modal = vm.welcomeModalState.value
        assertTrue(modal.visible)
        assertFalse(modal.requiresEmailConfirmation)
        assertEquals("olena@example.com", modal.recipientEmail)
        assertEquals(WelcomeEmailDispatchStatus.SENT, modal.dispatchStatus)
        assertEquals(1, gateway.sentCalls.size)
        assertEquals("uk", gateway.sentCalls.first().second)
        assertTrue(gateway.hasCompletedRequest("new_vol_1"))

        vm.dismissWelcomeVerificationModal()
        assertFalse(vm.welcomeModalState.value.visible)
    }

    @Test
    fun newUnverifiedEmailSignup_opensAwaitingConfirmationModalWithoutCallingWebhook() = runTest {
        val pendingProfile = UserProfile(
            id = "email_vol_1",
            uid = "email_vol_1",
            displayName = "Taras",
            email = "taras@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue,
            preferredLanguage = "en"
        )
        val repo = BootstrapMetaRepository(
            delegate = FakePawGuardRepository(actorUid = "email_vol_1", initialProfile = pendingProfile),
            bootstrapResult = UserProfileBootstrapResult(profile = pendingProfile, isNewUser = true)
        )
        val gateway = FakeWelcomeEmailGateway(configured = true, nextStatus = WelcomeEmailDispatchStatus.SENT)
        val auth = TokenAuthIdentityProvider(
            identity = AuthUserIdentity(
                uid = "email_vol_1",
                displayName = "Taras",
                email = "taras@example.com",
                isEmailVerified = false
            ),
            token = "token-unverified-user"
        )

        val vm = PawGuardViewModel(
            repository = repo,
            aiService = FakeMedicalCardAiService(),
            connectivityMonitor = FakeConnectivitySource(true),
            languagePreferences = FakeLanguagePreferences(AppLanguage.EN),
            currentUserId = "email_vol_1",
            appContext = appContext,
            authIdentityProvider = auth,
            welcomeEmailGateway = gateway
        )
        advanceUntilIdle()

        val modal = vm.welcomeModalState.value
        assertTrue(modal.visible)
        assertTrue(modal.requiresEmailConfirmation)
        assertEquals(WelcomeEmailDispatchStatus.AWAITING_EMAIL_CONFIRMATION, modal.dispatchStatus)
        assertEquals(0, gateway.sentCalls.size)
    }

    @Test
    fun returningPendingVolunteerAfterEmailConfirmation_dispatchesSilentlyOnceWithoutModal() = runTest {
        val pendingProfile = UserProfile(
            id = "email_vol_2",
            uid = "email_vol_2",
            displayName = "Iryna",
            email = "iryna@example.com",
            role = UserRole.VOLUNTEER.wireValue,
            status = UserStatus.PENDING.wireValue,
            preferredLanguage = "uk"
        )
        val repo = BootstrapMetaRepository(
            delegate = FakePawGuardRepository(actorUid = "email_vol_2", initialProfile = pendingProfile),
            bootstrapResult = UserProfileBootstrapResult(profile = pendingProfile, isNewUser = false)
        )
        val gateway = FakeWelcomeEmailGateway(configured = true, nextStatus = WelcomeEmailDispatchStatus.SENT)
        val auth = TokenAuthIdentityProvider(
            identity = AuthUserIdentity(
                uid = "email_vol_2",
                displayName = "Iryna",
                email = "iryna@example.com",
                isEmailVerified = true
            ),
            token = "verified-after-link-token"
        )

        val vm = PawGuardViewModel(
            repository = repo,
            aiService = FakeMedicalCardAiService(),
            connectivityMonitor = FakeConnectivitySource(true),
            languagePreferences = FakeLanguagePreferences(AppLanguage.UK),
            currentUserId = "email_vol_2",
            appContext = appContext,
            authIdentityProvider = auth,
            welcomeEmailGateway = gateway
        )
        advanceUntilIdle()

        assertFalse(vm.welcomeModalState.value.visible)
        assertEquals(1, gateway.sentCalls.size)
        assertTrue(gateway.hasCompletedRequest("email_vol_2"))
    }

    @Test
    fun approvedAdmin_neverShowsVerificationModalOrCallsWebhook() = runTest {
        val adminProfile = UserProfile(
            id = "admin_1",
            uid = "admin_1",
            displayName = "Mykola",
            email = "punkfranuk@gmail.com",
            role = UserRole.ADMIN.wireValue,
            status = UserStatus.APPROVED.wireValue,
            preferredLanguage = "uk"
        )
        val repo = BootstrapMetaRepository(
            delegate = FakePawGuardRepository(actorUid = "admin_1", initialProfile = adminProfile),
            bootstrapResult = UserProfileBootstrapResult(profile = adminProfile, isNewUser = true)
        )
        val gateway = FakeWelcomeEmailGateway(configured = true, nextStatus = WelcomeEmailDispatchStatus.SENT)
        val auth = TokenAuthIdentityProvider(
            identity = AuthUserIdentity(
                uid = "admin_1",
                displayName = "Mykola",
                email = "punkfranuk@gmail.com",
                isEmailVerified = true
            ),
            token = "admin-token"
        )

        val vm = PawGuardViewModel(
            repository = repo,
            aiService = FakeMedicalCardAiService(),
            connectivityMonitor = FakeConnectivitySource(true),
            languagePreferences = FakeLanguagePreferences(AppLanguage.UK),
            currentUserId = "admin_1",
            appContext = appContext,
            authIdentityProvider = auth,
            welcomeEmailGateway = gateway
        )
        advanceUntilIdle()

        assertFalse(vm.welcomeModalState.value.visible)
        assertEquals(0, gateway.sentCalls.size)
    }

    private class BootstrapMetaRepository(
        private val delegate: FakePawGuardRepository,
        private val bootstrapResult: UserProfileBootstrapResult
    ) : PawGuardRepositoryContract by delegate {
        override suspend fun ensureUserProfileWithMeta(
            preferredLanguage: String
        ): Result<UserProfileBootstrapResult> = Result.success(bootstrapResult)
    }

    private class TokenAuthIdentityProvider(
        private val identity: AuthUserIdentity?,
        private val token: String?
    ) : AuthIdentityProvider {
        override fun currentUser(): AuthUserIdentity? = identity
        override suspend fun fetchIdToken(): String? = token
    }

    private class FakeWelcomeEmailGateway(
        private val configured: Boolean,
        private val nextStatus: WelcomeEmailDispatchStatus
    ) : WelcomeEmailGateway {
        val sentCalls = mutableListOf<Pair<String, String>>()
        private val completedUids = mutableSetOf<String>()

        override fun isConfigured(): Boolean = configured

        override suspend fun sendVerificationEmail(
            idToken: String,
            languageCode: String
        ): WelcomeEmailDispatchStatus {
            sentCalls.add(idToken to languageCode)
            return nextStatus
        }

        override fun hasCompletedRequest(uid: String): Boolean = completedUids.contains(uid)

        override fun markRequestCompleted(uid: String) {
            completedUids.add(uid)
        }
    }
}
