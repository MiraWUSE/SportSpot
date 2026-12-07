package com.mirawuse.sportspot.presentation.ui.account

import com.mirawuse.sportspot.domain.model.auth.AuthException
import com.mirawuse.sportspot.domain.model.auth.AuthFailure
import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.presentation.testsupport.FakeAuthRepository
import com.mirawuse.sportspot.presentation.testsupport.ViewModelTestRule
import com.mirawuse.sportspot.presentation.testsupport.account
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    @Test
    fun restoresSessionAfterAnOfflineFailure() =
        runTest {
            val user = account("owner")
            val auth = FakeAuthRepository().apply { restoreFailure = AuthException(AuthFailure.OFFLINE) }
            val model = main.track(AuthViewModel(auth))
            model.restore()
            assertTrue(model.restoring)
            runCurrent()

            assertEquals(1, auth.readCount)
            assertFalse(model.restoring)
            assertTrue(model.restoreFailed)
            assertEquals(AuthFailure.OFFLINE, model.error?.failure)

            auth.restoreFailure = null
            auth.authState.value = user
            model.restore()
            runCurrent()

            assertEquals(user, model.authState.value)
            assertFalse(model.restoreFailed)
            assertNull(model.error)
        }

    @Test
    fun reportsInvalidInputAndCredentialsThenPublishesLoginAndLogout() =
        runTest {
            val user = account("owner")
            val auth = FakeAuthRepository()
            val model = main.track(AuthViewModel(auth))
            runCurrent()

            model.submit(null, "", "test-password")
            runCurrent()
            assertTrue(model.error?.detail is DomainError.Validation)

            var attempts = 0
            auth.login = { email, _ ->
                assertEquals(user.profile.email, email)
                if (++attempts == 1) throw AuthException(AuthFailure.INVALID_CREDENTIALS)
                user.profile
            }
            model.submit(null, user.profile.email, "wrong-password")
            model.submit(null, user.profile.email, "wrong-password")
            assertTrue(model.submitting)
            runCurrent()
            assertEquals(1, attempts)
            assertEquals(AuthFailure.INVALID_CREDENTIALS, model.error?.failure)
            assertFalse(model.submitting)

            model.submit(null, " ${user.profile.email} ", "test-password")
            runCurrent()
            assertEquals(user, model.authState.value)
            assertNull(model.error)

            model.logout()
            runCurrent()
            assertEquals(AuthState.Guest, model.authState.value)
        }

    @Test
    fun requestsEmailConfirmationAfterRegistrationWithoutSession() =
        runTest {
            val auth = FakeAuthRepository()
            val model = main.track(AuthViewModel(auth))
            runCurrent()
            model.submit("  Alice ", " alice@example.test ", "test-password")
            runCurrent()

            assertEquals(listOf(Triple("Alice", "alice@example.test", "test-password")), auth.registrations)
            assertTrue(model.confirmationPending)
            assertEquals(AuthState.Guest, model.authState.value)

            model.clearNotice()
            assertFalse(model.confirmationPending)
        }
}
