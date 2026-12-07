package com.mirawuse.sportspot.presentation.ui.reviews

import com.mirawuse.sportspot.domain.model.location.GeoPoint
import com.mirawuse.sportspot.domain.model.review.Review
import com.mirawuse.sportspot.domain.model.spot.SportType
import com.mirawuse.sportspot.domain.model.spot.Spot
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.repository.SpotRepository
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainOperationException
import com.mirawuse.sportspot.domain.result.DomainResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MyReviewsViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    private val old = Review("old", SpotId("osm", "node:7"), "alice", 5, "Great")
    private val new = Review("new", SpotId("osm", "way:7"), "bob", 4, "Good")

    @Test
    fun switchingAccountsDiscardsOldReviewsAndCachedNames() =
        runTest {
            val auth = FakeAuthRepository(account("alice"))
            val repository = FakeReviewRepository().apply { items.addAll(listOf(old, new)) }
            val oldNames = CompletableDeferred<Map<SpotId, String>>()
            val cache =
                CachedSpots { ids ->
                    if (old.spotId in ids) oldNames.await() else mapOf(new.spotId to "Bob's court")
                }
            val model = main.track(MyReviewsViewModel(auth, repository, cache))
            model.load("alice")
            runCurrent()
            auth.authState.value = account("bob")
            model.load("bob")
            runCurrent()
            oldNames.complete(mapOf(old.spotId to "Alice's court"))
            runCurrent()

            assertNull(model.resultFor("alice"))
            assertEquals(DomainResult.Success(listOf(new)), model.resultFor("bob"))
            assertEquals(mapOf(new.spotId to "Bob's court"), model.cachedSpotNames)
            model.load(null)
            assertNull(model.resultFor("bob"))
            assertTrue(model.cachedSpotNames.isEmpty())
        }

    @Test
    fun cacheFailureDoesNotHideReviewsAndOfflineLoadCanBeRetried() =
        runTest {
            val offline = DomainError.Network(NetworkIssue.OFFLINE)
            val repository = FakeReviewRepository().apply { readOwner = { throw DomainOperationException(offline) } }
            val cache = CachedSpots { error("Cache unavailable") }
            val model = main.track(MyReviewsViewModel(FakeAuthRepository(account("alice")), repository, cache))
            model.load("alice")
            runCurrent()
            assertEquals(DomainResult.Failure(offline), model.resultFor("alice"))

            repository.readOwner = { listOf(old) }
            model.load("alice")
            runCurrent()
            assertEquals(DomainResult.Success(listOf(old)), model.resultFor("alice"))
            assertTrue(model.cachedSpotNames.isEmpty())
        }

    private class CachedSpots(
        private val read: suspend (Set<SpotId>) -> Map<SpotId, String>,
    ) : SpotRepository {
        override suspend fun getCachedSpotNames(ids: Set<SpotId>): Map<SpotId, String> = read(ids)

        override suspend fun getSpots(): List<Spot> = error("Unexpected list request")

        override suspend fun getSpotById(id: SpotId): Spot? = error("Unexpected spot request")

        override suspend fun searchNearby(
            center: GeoPoint,
            radiusMeters: Int,
            sportType: SportType?,
        ): List<Spot> = error("Unexpected network search")
    }
}
