package com.mirawuse.sportspot.presentation.testsupport

import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.user.UserProfile
import com.mirawuse.sportspot.domain.model.user.UserRole
import com.mirawuse.sportspot.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal fun account(
    id: String,
    role: UserRole = UserRole.USER,
): AuthState.Authenticated = AuthState.Authenticated(UserProfile(id, id, "$id@example.test", role))

internal class FakeAuthRepository(
    initial: AuthState = AuthState.Guest,
) : AuthRepository {
    override val authState = MutableStateFlow(initial)
    var restoreFailure: Exception? = null
    var readCount = 0
        private set
    var login: suspend (String, String) -> UserProfile = { _, _ -> error("Unexpected sign-in") }
    val registrations = mutableListOf<Triple<String, String, String>>()

    override suspend fun getAuthState(): AuthState {
        readCount++
        restoreFailure?.let { throw it }
        return authState.value
    }

    override suspend fun signIn(
        email: String,
        password: String,
    ): UserProfile = login(email, password).also { authState.value = AuthState.Authenticated(it) }

    override suspend fun signUp(
        name: String,
        email: String,
        password: String,
    ) {
        registrations.add(Triple(name, email, password))
    }

    override suspend fun signOut() {
        authState.value = AuthState.Guest
    }
}
