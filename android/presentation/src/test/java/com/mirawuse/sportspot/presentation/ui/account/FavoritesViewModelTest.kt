package com.mirawuse.sportspot.presentation.ui.account

import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.favorite.Favorite
import com.mirawuse.sportspot.domain.model.favorite.FavoriteException
import com.mirawuse.sportspot.domain.model.favorite.FavoriteFailure
import com.mirawuse.sportspot.domain.model.favorite.FavoriteList
import com.mirawuse.sportspot.domain.model.location.GeoPoint
import com.mirawuse.sportspot.domain.model.spot.SportType
import com.mirawuse.sportspot.domain.model.spot.Spot
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.repository.FavoriteRepository
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.NetworkIssue
import com.mirawuse.sportspot.presentation.testsupport.FakeAuthRepository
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
class FavoritesViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    private val spot = Spot(SpotId("osm", "node:7"), "Court", SportType.TENNIS, GeoPoint(56.3, 44.0))

    @Test
    fun retriesAnOfflineListAndTogglesWithoutDuplicateWrites() =
        runTest {
            val auth = FakeAuthRepository(account("alice"))
            val repository = TestFavorites().apply { offline = true }
            val model = main.track(FavoritesViewModel(auth, repository))
            runCurrent()
            assertEquals(DomainError.Network(NetworkIssue.OFFLINE), (model.state as FavoritesUiState.Error).error)

            repository.offline = false
            model.retry()
            assertEquals(FavoritesUiState.Loading("alice"), model.state)
            runCurrent()
            model.toggle(spot)
            model.toggle(spot)
            assertEquals(spot.id, model.busySpot)
            runCurrent()

            assertEquals(listOf("alice" to spot.id), repository.added)
            assertEquals(
                spot,
                (model.state as FavoritesUiState.Content)
                    .list.items
                    .single()
                    .spot,
            )
            assertNull(model.busySpot)

            repository.offline = true
            model.toggle(spot)
            runCurrent()
            assertEquals(DomainError.Network(NetworkIssue.OFFLINE), model.actionError)
            assertEquals(
                spot.id,
                (model.state as FavoritesUiState.Content)
                    .list.items
                    .single()
                    .spotId,
            )
            model.clearActionError()
            assertNull(model.actionError)

            repository.offline = false
            model.toggle(spot)
            runCurrent()
            assertEquals(listOf("alice" to spot.id), repository.removed)
            assertTrue((model.state as FavoritesUiState.Content).list.items.isEmpty())
        }

    @Test
    fun switchingAccountsDiscardsTheOldPendingList() =
        runTest {
            val auth = FakeAuthRepository(account("alice"))
            val oldList = CompletableDeferred<FavoriteList>()
            val repository =
                TestFavorites().apply {
                    read = { owner -> if (owner == "alice") oldList.await() else FavoriteList(emptyList(), fromCache = true) }
                }
            val model = main.track(FavoritesViewModel(auth, repository))
            runCurrent()
            assertEquals(FavoritesUiState.Loading("alice"), model.state)
            assertEquals(FavoritesUiState.Loading("bob"), model.state.visibleFor(account("bob")))

            auth.authState.value = account("bob")
            runCurrent()
            oldList.complete(FavoriteList(listOf(Favorite("alice", spot.id, "2026-01-01", spot))))
            runCurrent()
            assertEquals(FavoritesUiState.Content("bob", FavoriteList(emptyList(), fromCache = true)), model.state)

            auth.authState.value = AuthState.Guest
            runCurrent()
            assertEquals(FavoritesUiState.Guest, model.state)
        }

    private class TestFavorites : FavoriteRepository {
        var offline = false
        var read: suspend (String) -> FavoriteList = { FavoriteList(emptyList()) }
        val added = mutableListOf<Pair<String, SpotId>>()
        val removed = mutableListOf<Pair<String, SpotId>>()

        override suspend fun getFavorites(userId: String): FavoriteList {
            if (offline) throw FavoriteException(FavoriteFailure.OFFLINE)
            return read(userId)
        }

        override suspend fun addFavorite(
            userId: String,
            spot: Spot,
        ): Favorite {
            added.add(userId to spot.id)
            return Favorite(userId, spot.id, "2026-01-01")
        }

        override suspend fun removeFavorite(
            userId: String,
            spotId: SpotId,
        ) {
            if (offline) throw FavoriteException(FavoriteFailure.OFFLINE)
            removed.add(userId to spotId)
        }

        override suspend fun isFavorite(
            userId: String,
            spotId: SpotId,
        ): Boolean = error("Unexpected lookup")
    }
}
