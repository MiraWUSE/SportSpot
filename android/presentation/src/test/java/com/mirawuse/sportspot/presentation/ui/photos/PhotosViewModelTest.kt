package com.mirawuse.sportspot.presentation.ui.photos

import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.photo.PhotoAttachment
import com.mirawuse.sportspot.domain.model.photo.PhotoError
import com.mirawuse.sportspot.domain.model.photo.PhotoException
import com.mirawuse.sportspot.domain.model.photo.PhotoStatus
import com.mirawuse.sportspot.domain.model.photo.PhotoSubmission
import com.mirawuse.sportspot.domain.model.photo.PhotoTarget
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.model.user.UserRole
import com.mirawuse.sportspot.domain.repository.UserPhotoRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class PhotosViewModelTest {
    @get:Rule
    val main = ViewModelTestRule()

    private val alice = "00000000-0000-0000-0000-000000000001"
    private val bob = "00000000-0000-0000-0000-000000000002"
    private val firstId = "00000000-0000-0000-0000-000000000011"
    private val target = PhotoTarget.spot(SpotId("osm", "node:7"))
    private val first = PhotoSubmission(firstId, alice, target, PhotoStatus.PENDING, null)
    private val offline = DomainError.Network(NetworkIssue.OFFLINE)

    @Test
    fun offlineHistoryCanBeRetriedAndIsClearedWhenTheAccountChanges() =
        runTest {
            val auth = FakeAuthRepository(account(alice))
            val repository = TestPhotos(first)
            val model = main.track(PhotosViewModel(RuntimeEnvironment.getApplication(), auth, repository))
            runCurrent()
            assertTrue(model.readyFor(alice))
            model.load(bob, target)
            runCurrent()
            assertEquals(0, repository.readCount)

            repository.read = { throw PhotoException(PhotoError.OFFLINE, offline) }
            model.load(alice, target)
            model.load(alice, target)
            assertTrue(model.historyFor(alice, target).loading)
            runCurrent()
            assertEquals(1, repository.readCount)
            assertEquals(PhotoHistoryState(error = PhotoError.OFFLINE, detail = offline), model.historyFor(alice, target))

            repository.read = { listOf(first) }
            model.load(alice, target)
            runCurrent()
            assertEquals(PhotoHistoryState(listOf(first), loaded = true), model.historyFor(alice, target))
            model.afterParentSaved(alice, target)
            assertEquals(target, model.savedFor(alice))

            val delayed = CompletableDeferred<List<PhotoSubmission>>()
            repository.read = { delayed.await() }
            model.load(alice, target)
            runCurrent()
            auth.authState.value = account(bob)
            runCurrent()
            delayed.complete(listOf(first))
            runCurrent()

            assertEquals(PhotoHistoryState(), model.historyFor(alice, target))
            assertEquals(PhotoHistoryState(), model.historyFor(bob, target))
            assertNull(model.savedFor(bob))
            assertFalse(model.readyFor(alice))
        }

    @Test
    fun deletionGuardsOwnerAndTargetAndRetainsHistoryOnFailure() =
        runTest {
            val repository = TestPhotos(first)
            val model =
                main.track(PhotosViewModel(RuntimeEnvironment.getApplication(), FakeAuthRepository(account(alice)), repository))
            runCurrent()
            model.load(alice, target)
            runCurrent()
            model.remove(alice, target, first.copy(ownerId = bob))
            model.remove(alice, PhotoTarget.spot(SpotId("osm", "node:8")), first)
            assertTrue(repository.removals.isEmpty())

            repository.removeError = PhotoException(PhotoError.OFFLINE, offline)
            model.remove(alice, target, first)
            assertTrue(model.draftFor(alice).busy)
            runCurrent()
            assertEquals(listOf(first), model.historyFor(alice, target).items)
            assertEquals(PhotoError.OFFLINE, model.draftFor(alice).error)
            assertFalse(model.draftFor(alice).busy)

            repository.removeError = null
            model.remove(alice, target, first)
            model.remove(alice, target, first)
            runCurrent()
            assertEquals(listOf(alice to firstId, alice to firstId), repository.removals)
            assertEquals(PhotoHistoryState(loaded = true), model.historyFor(alice, target))
            assertEquals(PhotoDraftState(), model.draftFor(alice))
        }

    @Test
    fun moderatorKeepsTheQueueOnFailureAndRefreshesAfterSuccessfulDecision() =
        runTest {
            val auth = FakeAuthRepository(account(alice, UserRole.MODERATOR))
            val repository = TestPhotos(first)
            val model = main.track(PhotosViewModel(RuntimeEnvironment.getApplication(), auth, repository))
            runCurrent()
            model.loadModeration(alice)
            runCurrent()
            assertEquals(PhotoHistoryState(listOf(first), loaded = true), model.moderationFor(alice))

            repository.decisionError = PhotoException(PhotoError.OFFLINE, offline)
            model.moderate(alice, firstId, "Duplicate")
            runCurrent()
            assertEquals(
                PhotoHistoryState(listOf(first), error = PhotoError.OFFLINE, detail = offline, loaded = true),
                model.moderationFor(alice),
            )

            repository.decisionError = null
            model.moderate(alice, firstId, "Duplicate")
            model.moderate(alice, firstId, "Duplicate")
            assertTrue(model.moderationFor(alice).loading)
            runCurrent()
            assertEquals(listOf(Triple(alice, firstId, "Duplicate"), Triple(alice, firstId, "Duplicate")), repository.decisions)
            assertEquals(PhotoHistoryState(loaded = true), model.moderationFor(alice))
            auth.authState.value = AuthState.Guest
            runCurrent()
            assertEquals(PhotoHistoryState(), model.moderationFor(alice))
        }

    private class TestPhotos(
        first: PhotoSubmission,
    ) : UserPhotoRepository {
        private var items = listOf(first)
        var read: suspend (String) -> List<PhotoSubmission> = { owner -> items.filter { it.ownerId == owner } }
        var readCount = 0
            private set
        var removeError: PhotoException? = null
        var decisionError: PhotoException? = null
        val decisions = mutableListOf<Triple<String, String, String?>>()
        val removals = mutableListOf<Pair<String, String>>()

        override suspend fun mine(
            ownerId: String,
            target: PhotoTarget,
        ): List<PhotoSubmission> {
            readCount++
            return read(ownerId).filter { it.target == target }
        }

        override suspend fun remove(
            ownerId: String,
            photoId: String,
        ) {
            removals.add(ownerId to photoId)
            removeError?.let { throw it }
            items = items.filterNot { it.id == photoId && it.ownerId == ownerId }
        }

        override suspend fun queue(
            moderatorId: String,
            proposalId: String?,
        ): List<PhotoSubmission> = items

        override suspend fun decide(
            moderatorId: String,
            photoId: String,
            rejectionReason: String?,
        ) {
            decisions.add(Triple(moderatorId, photoId, rejectionReason))
            decisionError?.let { throw it }
            items = items.filterNot { it.id == photoId }
        }

        override suspend fun upload(
            ownerId: String,
            target: PhotoTarget,
            attachment: PhotoAttachment,
        ): PhotoSubmission = error("Unexpected upload")

        override suspend fun gallery(target: PhotoTarget): List<String> = error("Unexpected gallery request")

        override suspend fun image(
            photoId: String,
            previewOwnerId: String?,
        ): ByteArray = error("Unexpected download")
    }
}
