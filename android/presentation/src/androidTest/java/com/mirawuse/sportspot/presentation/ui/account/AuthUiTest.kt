package com.mirawuse.sportspot.presentation.ui.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mirawuse.sportspot.domain.model.auth.AuthException
import com.mirawuse.sportspot.domain.model.auth.AuthFailure
import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.user.UserProfile
import com.mirawuse.sportspot.domain.model.user.UserRole
import com.mirawuse.sportspot.domain.repository.AuthRepository
import com.mirawuse.sportspot.presentation.R
import com.mirawuse.sportspot.presentation.ui.theme.SportSpotTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val repository = TestAuthRepository()

    @Test
    fun signInValidatesEmailAndShowsRejectedCredentialsBeforeSuccess() {
        showAuth()
        fill(R.string.auth_email, "wrong-email")
        fill(R.string.auth_password, "wrong-password")
        text(R.string.auth_sign_in).performScrollTo().performClick()
        text(R.string.form_email_format).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<Pair<String, String>>(), repository.signInCalls) }

        fill(R.string.auth_email, repository.profile.email)
        text(R.string.auth_sign_in).performScrollTo().performClick()
        text(R.string.auth_invalid_credentials).performScrollTo().assertIsDisplayed()
        text(R.string.form_email_format).assertDoesNotExist()

        fill(R.string.auth_password, "valid-test-password")
        text(R.string.auth_sign_in).performScrollTo().performClick()
        compose.onNodeWithText(repository.profile.name).assertIsDisplayed()
        text(R.string.auth_invalid_credentials).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(
                listOf(repository.profile.email to "wrong-password", repository.profile.email to "valid-test-password"),
                repository.signInCalls,
            )
        }
    }

    @Test
    fun registrationValidatesPasswordAndReturnsToSignInAfterEmailConfirmationNotice() {
        showAuth(dark = true)
        text(R.string.auth_registration_tab).performClick().assertIsSelected()
        fill(R.string.auth_name, repository.profile.name)
        fill(R.string.auth_email, repository.profile.email)
        fill(R.string.auth_password, "12345")
        text(R.string.auth_sign_up).performScrollTo().performClick()
        text(R.string.auth_weak_password).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<Triple<String, String, String>>(), repository.signUpCalls) }

        fill(R.string.auth_password, "valid-test-password")
        text(R.string.auth_sign_up).performScrollTo().performClick()
        text(R.string.auth_check_email).assertIsDisplayed()
        text(R.string.auth_confirm_in_browser).assertIsDisplayed()
        text(R.string.auth_sign_up).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(
                listOf(Triple(repository.profile.name, repository.profile.email, "valid-test-password")),
                repository.signUpCalls,
            )
            assertEquals(AuthState.Guest, repository.authState.value)
        }

        text(R.string.auth_sign_in).performScrollTo().performClick()
        text(R.string.auth_login_tab).assertIsSelected()
        text(R.string.auth_check_email).assertDoesNotExist()
    }

    private fun showAuth(dark: Boolean = false) {
        val factory = viewModelFactory { initializer { AuthViewModel(repository) } }
        val viewModel = compose.runOnUiThread { ViewModelProvider.create(compose.activity, factory)[AuthViewModel::class] }
        compose.setContent {
            val state by viewModel.authState.collectAsState()
            var showingAuth by remember { mutableStateOf(true) }
            SportSpotTheme(darkTheme = dark) {
                if (showingAuth) {
                    AuthScreen(state, viewModel) { showingAuth = false }
                } else {
                    Text((state as? AuthState.Authenticated)?.profile?.name.orEmpty())
                }
            }
        }
        compose.waitUntil(5_000) { compose.runOnIdle { !viewModel.restoring } }
    }

    private fun text(resource: Int) = compose.onNodeWithText(compose.activity.getString(resource))

    private fun fill(
        label: Int,
        value: String,
    ) {
        compose.onNodeWithContentDescription(compose.activity.getString(label)).performScrollTo().performTextReplacement(value)
    }

    private class TestAuthRepository : AuthRepository {
        val profile = UserProfile("test-user", "Тестовый пользователь", "user@example.test", UserRole.USER)
        override val authState = MutableStateFlow<AuthState>(AuthState.Guest)
        val signInCalls = mutableListOf<Pair<String, String>>()
        val signUpCalls = mutableListOf<Triple<String, String, String>>()

        override suspend fun getAuthState(): AuthState = authState.value

        override suspend fun signIn(
            email: String,
            password: String,
        ): UserProfile {
            signInCalls.add(email to password)
            if (email != profile.email || password != "valid-test-password") throw AuthException(AuthFailure.INVALID_CREDENTIALS)
            authState.value = AuthState.Authenticated(profile)
            return profile
        }

        override suspend fun signUp(
            name: String,
            email: String,
            password: String,
        ) {
            signUpCalls.add(Triple(name, email, password))
        }

        override suspend fun signOut() = error("Unexpected sign-out")
    }
}
