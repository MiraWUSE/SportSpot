package com.mirawuse.sportspot.presentation.ui.account

import com.mirawuse.sportspot.domain.repository.UserRepository
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainOperationException
import com.mirawuse.sportspot.domain.result.NetworkIssue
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
class EditProfileViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    @Test
    fun retainsFailureAndCompletesOnlyOneSuccessfulSaveAfterRetry() =
        runTest {
            val user = account("owner")
            val calls = mutableListOf<Pair<String, String>>()
            val repository =
                object : UserRepository {
                    override suspend fun getMyProfile() = user.profile

                    override suspend fun updateMyProfile(
                        userId: String,
                        name: String,
                    ) = user.profile.copy(name = name).also {
                        calls.add(userId to name)
                        if (calls.size == 1) throw DomainOperationException(DomainError.Network(NetworkIssue.OFFLINE))
                    }
                }
            val model = main.track(EditProfileViewModel(FakeAuthRepository(user), repository))
            var callbacks = 0

            model.save("another-user", "Alice") { callbacks++ }
            runCurrent()
            assertEquals(DomainError.Unauthorized, model.error)
            assertTrue(calls.isEmpty())

            model.save("owner", " Alice ") { callbacks++ }
            runCurrent()
            assertEquals(DomainError.Network(NetworkIssue.OFFLINE), model.error)
            assertFalse(model.saving)
            assertEquals(0, callbacks)

            model.save("owner", " Alice ") { callbacks++ }
            model.save("owner", "Duplicate") { callbacks++ }
            assertTrue(model.saving)
            runCurrent()

            assertEquals(listOf("owner" to "Alice", "owner" to "Alice"), calls)
            assertEquals(1, callbacks)
            assertFalse(model.saving)
            assertNull(model.error)
        }
}
