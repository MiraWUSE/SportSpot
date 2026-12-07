package com.mirawuse.sportspot.presentation.ui.reviews

import com.mirawuse.sportspot.domain.model.review.Review
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainOperationException
import com.mirawuse.sportspot.domain.result.NetworkIssue
import com.mirawuse.sportspot.presentation.testsupport.FakeAuthRepository
import com.mirawuse.sportspot.presentation.testsupport.FakeReviewRepository
import com.mirawuse.sportspot.presentation.testsupport.ViewModelTestRule
import com.mirawuse.sportspot.presentation.testsupport.account
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewsViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    private val id = SpotId("osm", "node:7")
    private val other = SpotId("osm", "way:7")
    private val existing = Review("before", id, "bob", 4, "Quiet court")
    private val offline = DomainError.Network(NetworkIssue.OFFLINE)

    @Test
    fun createsEditsAndDeletesTheOwnedReviewOncePerAction() =
        runTest {
            val repository = FakeReviewRepository().apply { items.add(existing) }
            val model = main.track(ReviewsViewModel(FakeAuthRepository(account("alice")), repository))
            model.load(id)
            runCurrent()
            assertEquals(ReviewsState.Content(listOf(existing)), model.stateFor(id))

            val saved = mutableListOf<Review>()
            model.save(id, "alice", null, 5, "  Great court ", " Good ") { saved.add(it) }
            model.save(id, "alice", null, 3, "Duplicate", "") { saved.add(it) }
            assertTrue(model.busy)
            runCurrent()
            val created = saved.single()
            assertEquals("alice", created.authorId)
            assertEquals("Great court", created.text)
            assertEquals("Good", created.title)
            assertEquals(1, repository.writeCount)
            assertEquals(1, model.revision)

            model.save(id, "alice", created, 2, "New text", "") { saved.add(it) }
            runCurrent()
            val updated = saved.last()
            assertEquals(created.id, updated.id)
            assertEquals(2, updated.rating)
            assertNull(updated.title)
            assertEquals(listOf(existing, updated), (model.stateFor(id) as ReviewsState.Content).items)

            model.delete("alice", updated)
            runCurrent()
            assertEquals(ReviewsState.Content(listOf(existing)), model.stateFor(id))
            assertEquals(3, model.revision)
            assertFalse(model.busy)
        }

    @Test
    fun keepsLoadedReviewsWhenRefreshOrWriteFailsOffline() =
        runTest {
            val repository =
                FakeReviewRepository().apply {
                    readSpot = { throw DomainOperationException(offline) }
                }
            val model = main.track(ReviewsViewModel(FakeAuthRepository(account("alice")), repository))
            model.load(id)
            runCurrent()
            assertEquals(ReviewsState.Error(offline), model.stateFor(id))

            repository.readSpot = { listOf(existing) }
            model.load(id, refresh = true)
            runCurrent()
            repository.readSpot = { throw SocketTimeoutException() }
            model.load(id, refresh = true)
            runCurrent()
            val retained = ReviewsState.Content(listOf(existing), DomainError.Network(NetworkIssue.TIMEOUT))
            assertEquals(retained, model.stateFor(id))

            repository.writeFailure = DomainOperationException(offline)
            model.save(id, "alice", null, 5, "Text", "") { error("Offline write reported success") }
            runCurrent()
            assertEquals(1, repository.writeCount)
            assertEquals(0, model.revision)
            assertEquals(offline, model.errorFor("alice"))
            assertNull(model.errorFor("bob"))
            assertEquals(retained, model.stateFor(id))
            model.clearError()
            assertNull(model.errorFor("alice"))
        }

    @Test
    fun openingAnotherSpotCancelsThePreviousRead() =
        runTest {
            val first = CompletableDeferred<List<Review>>()
            val second = existing.copy(id = "comment", spotId = other)
            val repository = FakeReviewRepository().apply { readSpot = { if (it == id) first.await() else listOf(second) } }
            val model = main.track(ReviewsViewModel(FakeAuthRepository(), repository))
            model.load(id)
            runCurrent()
            model.load(other)
            runCurrent()
            first.complete(listOf(existing))
            runCurrent()

            assertEquals(ReviewsState.Loading, model.stateFor(id))
            assertEquals(ReviewsState.Content(listOf(second)), model.stateFor(other))
        }
}
