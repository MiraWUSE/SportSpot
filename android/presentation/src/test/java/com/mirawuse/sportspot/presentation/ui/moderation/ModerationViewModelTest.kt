package com.mirawuse.sportspot.presentation.ui.moderation

import com.mirawuse.sportspot.domain.model.location.GeoPoint
import com.mirawuse.sportspot.domain.model.proposal.SpotProposal
import com.mirawuse.sportspot.domain.model.spot.SportType
import com.mirawuse.sportspot.domain.model.user.UserRole
import com.mirawuse.sportspot.domain.repository.SpotProposalRepository
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainOperationException
import com.mirawuse.sportspot.domain.result.DomainResult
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
class ModerationViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    private val proposal = SpotProposal("first", "author", "Court", SportType.TENNIS, GeoPoint(56.3, 44.0))

    @Test
    fun onlyModeratorLoadsTheQueueAndApprovalPublishesOnce() =
        runTest {
            val auth = FakeAuthRepository(account("alice"))
            val other = proposal.copy(id = "second")
            val repository = TestProposals(proposal, other)
            val model = main.track(ModerationViewModel(auth, repository))
            model.load("alice")
            runCurrent()
            assertEquals(DomainResult.Failure(DomainError.Forbidden), model.pendingFor("alice"))
            assertEquals(0, repository.readCount)

            auth.authState.value = account("moderator", UserRole.MODERATOR)
            model.load("moderator")
            runCurrent()
            assertNull(model.pendingFor("alice"))
            assertEquals(DomainResult.Success(listOf(proposal, other)), model.pendingFor("moderator"))

            var published = 0
            model.decide("moderator", proposal.id) { published++ }
            model.decide("moderator", proposal.id) { published++ }
            assertTrue(model.busy)
            runCurrent()
            assertEquals(1, published)
            assertEquals(listOf(proposal.id to null), repository.decisions)
            assertEquals(DomainResult.Success(listOf(other)), model.pendingFor("moderator"))
            assertFalse(model.busy)

            model.decide("moderator", other.id, "  Duplicate ") { published++ }
            runCurrent()
            assertEquals(1, published)
            assertEquals(other.id to "Duplicate", repository.decisions.last())
            assertEquals(DomainResult.Success(emptyList<SpotProposal>()), model.pendingFor("moderator"))
        }

    @Test
    fun reloadsAfterAConflictAndKeepsTheErrorForTheCurrentModerator() =
        runTest {
            val replacement = proposal.copy(id = "second")
            val repository = TestProposals(proposal).apply { conflictReplacement = replacement }
            val model = main.track(ModerationViewModel(FakeAuthRepository(account("moderator", UserRole.MODERATOR)), repository))
            model.load("moderator")
            runCurrent()
            model.decide("moderator", proposal.id) { error("Conflicting write reported success") }
            runCurrent()

            assertEquals(2, repository.readCount)
            assertEquals(DomainResult.Success(listOf(replacement)), model.pendingFor("moderator"))
            assertEquals(DomainError.Conflict, model.errorFor("moderator"))
            assertNull(model.errorFor("another-moderator"))
            assertFalse(model.busy)
            model.load(null)
            assertNull(model.pendingFor("moderator"))
        }

    private class TestProposals(
        vararg initial: SpotProposal,
    ) : SpotProposalRepository {
        private var items = initial.toList()
        var conflictReplacement: SpotProposal? = null
        var readCount = 0
            private set
        val decisions = mutableListOf<Pair<String, String?>>()

        override suspend fun getPendingProposals(userId: String): List<SpotProposal> {
            assertEquals("moderator", userId)
            readCount++
            return items
        }

        override suspend fun approveProposal(
            userId: String,
            proposalId: String,
        ): SpotProposal {
            assertEquals("moderator", userId)
            conflictReplacement?.let {
                items = listOf(it)
                throw DomainOperationException(DomainError.Conflict)
            }
            decisions.add(proposalId to null)
            return items.single { it.id == proposalId }.approve().also { items = items.filterNot { it.id == proposalId } }
        }

        override suspend fun rejectProposal(
            userId: String,
            proposalId: String,
            reason: String,
        ): SpotProposal {
            assertEquals("moderator", userId)
            decisions.add(proposalId to reason)
            return items.single { it.id == proposalId }.reject(reason).also { items = items.filterNot { it.id == proposalId } }
        }

        override suspend fun getMyProposals(userId: String): List<SpotProposal> = error("Unexpected author request")

        override suspend fun createProposal(
            userId: String,
            name: String,
            sportType: SportType,
            location: GeoPoint,
            address: String?,
        ): SpotProposal = error("Unexpected proposal creation")
    }
}
