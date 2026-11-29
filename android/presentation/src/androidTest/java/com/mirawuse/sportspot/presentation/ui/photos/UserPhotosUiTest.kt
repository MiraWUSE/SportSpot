package com.mirawuse.sportspot.presentation.ui.photos

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.GeneralClickAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Tap
import androidx.test.espresso.action.ViewActions.swipeUp
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.platform.app.InstrumentationRegistry
import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.location.GeoPoint
import com.mirawuse.sportspot.domain.model.photo.MAX_USER_PHOTO_BYTES
import com.mirawuse.sportspot.domain.model.photo.PhotoAttachment
import com.mirawuse.sportspot.domain.model.photo.PhotoError
import com.mirawuse.sportspot.domain.model.photo.PhotoException
import com.mirawuse.sportspot.domain.model.photo.PhotoStatus
import com.mirawuse.sportspot.domain.model.photo.PhotoSubmission
import com.mirawuse.sportspot.domain.model.photo.PhotoTarget
import com.mirawuse.sportspot.domain.model.photo.PhotoTargetType
import com.mirawuse.sportspot.domain.model.proposal.ProposalStatus
import com.mirawuse.sportspot.domain.model.proposal.SpotProposal
import com.mirawuse.sportspot.domain.model.spot.SportType
import com.mirawuse.sportspot.domain.model.spot.Spot
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.model.user.UserProfile
import com.mirawuse.sportspot.domain.model.user.UserRole
import com.mirawuse.sportspot.domain.repository.AuthRepository
import com.mirawuse.sportspot.domain.repository.UserPhotoRepository
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainResult
import com.mirawuse.sportspot.domain.result.NetworkIssue
import com.mirawuse.sportspot.presentation.R
import com.mirawuse.sportspot.presentation.ui.components.labelRes
import com.mirawuse.sportspot.presentation.ui.details.SpotDetailsScreen
import com.mirawuse.sportspot.presentation.ui.home.HomeUiState
import com.mirawuse.sportspot.presentation.ui.map.OsmMapTiles
import com.mirawuse.sportspot.presentation.ui.moderation.ModerationScreen
import com.mirawuse.sportspot.presentation.ui.proposal.MyProposalsScreen
import com.mirawuse.sportspot.presentation.ui.proposal.ProposalCoordinates
import com.mirawuse.sportspot.presentation.ui.proposal.ProposalScreen
import com.mirawuse.sportspot.presentation.ui.theme.SportSpotTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

class UserPhotosUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val alice = "11111111-1111-4111-8111-111111111111"
    private val bob = "22222222-2222-4222-8222-222222222222"
    private val id = "33333333-3333-4333-8333-333333333333"
    private val target = PhotoTarget(PhotoTargetType.SPOT, "osm:way:7")

    @Test
    fun ownPendingStatusDisappearsWhenTheAccountChanges() {
        val auth = FakeAuth(profile(alice))
        val photos = FakePhotos(PhotoSubmission(id, alice, target, PhotoStatus.PENDING, null))
        val model = PhotosViewModel(compose.activity.applicationContext, auth, photos)
        compose.setContent {
            SportSpotTheme(darkTheme = true) {
                val state by auth.authState.collectAsState()
                val owner = state as? AuthState.Authenticated
                owner?.let { PhotoEditor(it.profile.id, target.type.limit, model, target) }
            }
        }
        compose.onNodeWithText(label(R.string.photos_choose)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.photos_pending)).assertIsDisplayed()
        compose.runOnIdle { auth.authState.value = profile(bob) }
        compose.onNodeWithText(label(R.string.photos_pending)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.photos_choose)).assertIsDisplayed()
    }

    @Test
    fun publicGalleryRefreshesAfterApprovalAndUsesPublicImageAccess() {
        val auth = FakeAuth(AuthState.Guest)
        val photos = FakePhotos(PhotoSubmission(id, alice, target, PhotoStatus.PENDING, null))
        val model = PhotosViewModel(compose.activity.applicationContext, auth, photos)
        compose.setContent {
            SportSpotTheme(darkTheme = false) { PhotoGallery(target, model) }
        }
        compose.onNodeWithText(label(R.string.photos_empty_gallery)).assertIsDisplayed()
        compose.onNodeWithContentDescription(label(R.string.photos_preview)).assertDoesNotExist()
        compose.runOnIdle { photos.approved = true }
        compose.onNodeWithText(label(R.string.photos_refresh)).performClick()
        val previewLabel = label(R.string.photos_preview)
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(previewLabel).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(previewLabel).assertIsDisplayed()
        assertNull(photos.lastPreviewOwner)
    }

    @Test
    fun proposalEvidenceOnlyLoadsImagesWhenRequestedAndCanRecoverFromAnError() {
        val item = PhotoSubmission(id, alice, PhotoTarget.proposal(bob), PhotoStatus.PENDING, null)
        val second = item.copy(id = alice, status = PhotoStatus.APPROVED)
        val images = CompletableDeferred<List<PhotoSubmission>>()
        val photos = FakePhotos(item)
        var failed = false
        photos.readQueue = { proposalId ->
            when {
                proposalId == bob -> images.await()
                !failed -> {
                    failed = true
                    throw PhotoException(PhotoError.OFFLINE)
                }
                else -> emptyList()
            }
        }
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(profile(alice, UserRole.MODERATOR)), photos)
        compose.setContent {
            SportSpotTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                    Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
                        Box(Modifier.testTag("with-photos")) { ProposalPhotoEvidence(alice, bob, model) }
                        Box(Modifier.testTag("without-photos")) { ProposalPhotoEvidence(alice, alice, model) }
                    }
                }
            }
        }
        val first = hasAnyAncestor(hasTestTag("with-photos"))
        val other = hasAnyAncestor(hasTestTag("without-photos"))
        val check = hasText(label(R.string.moderation_check_attachments))
        val hide = hasText(label(R.string.moderation_hide_attachments))
        val show = hasText(label(R.string.photos_show_preview))
        compose.runOnIdle { assertEquals(emptyList<String?>(), photos.queueRequests) }
        compose.onNode(first and check).performScrollTo().performClick()
        val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        compose.onNode(first and progress).assertIsDisplayed()
        compose.runOnIdle { images.complete(listOf(item, second)) }
        compose.onAllNodes(first and hide).assertCountEquals(1)
        compose.onNode(first and hasText(label(R.string.photos_pending))).assertHasNoClickAction()
        compose
            .onNode(
                first and hasText(compose.activity.getString(R.string.moderation_photo_number, 2)),
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onAllNodes(first and show).assertCountEquals(2)
        compose.runOnIdle { assertEquals("No image requested", photos.lastPreviewOwner) }
        compose.onAllNodes(first and show)[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { photos.lastPreviewOwner == alice }
        compose.onNode(first and hide).performScrollTo().performClick()
        compose.onNode(first and check).assertIsDisplayed()
        compose.onNode(first and hasText(label(R.string.photos_pending))).assertDoesNotExist()
        compose.onNode(other and check).performScrollTo().performClick()
        compose.onNode(other and hasText(label(R.string.photos_offline))).performScrollTo().assertIsDisplayed()
        compose.onNode(other and hasText(label(R.string.home_retry))).performScrollTo().performClick()
        compose.onNode(other and hasText(label(R.string.moderation_no_attachments))).performScrollTo().assertIsDisplayed()
        compose.onNode(other and show).assertDoesNotExist()
        compose.onNode(other and hide).assertIsDisplayed()
    }

    @Test
    fun photoQueueRefreshAndDecisionsUseTheExistingPhotoIds() {
        val first = PhotoSubmission(id, alice, target, PhotoStatus.PENDING, null)
        val second = first.copy(id = bob)
        val photos = FakePhotos(first)
        photos.readQueue = { listOf(first, second).filterNot { photo -> photos.decisions.any { it.second == photo.id } } }
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(profile(alice, UserRole.MODERATOR)), photos)
        compose.setContent {
            SportSpotTheme(darkTheme = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) { PhotoModeration(alice, model) }
            }
        }
        val approve = label(R.string.moderation_approve)
        val reject = label(R.string.moderation_reject)
        compose.onNodeWithText(label(R.string.content_refresh)).performClick()
        compose.runOnIdle { assertEquals(listOf(null, null), photos.queueRequests) }
        compose.onAllNodes(hasText(approve))[0].performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(Triple(alice, id, null)), photos.decisions) }
        compose.onNodeWithText(reject).performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.moderation_reason)).performTextInput("Фото не относится к площадке")
        compose.onNodeWithText(label(R.string.moderation_confirm_rejection)).performClick()
        compose.runOnIdle { assertEquals(Triple(alice, bob, "Фото не относится к площадке"), photos.decisions.last()) }
        compose.onNodeWithText(label(R.string.photos_queue_empty)).assertIsDisplayed()
    }

    @Test
    fun moderationRetainsItsTabAndDistinguishesLoadingErrorAndEmpty() {
        val moderator = profile(alice, UserRole.MODERATOR)
        val restoring = mutableStateOf(false)
        val response = CompletableDeferred<Unit>()
        val photos = FakePhotos(null)
        photos.readQueue = {
            if (photos.queueRequests.size == 1) {
                response.await()
                throw PhotoException(PhotoError.OFFLINE)
            }
            emptyList()
        }
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(moderator), photos)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            SportSpotTheme(darkTheme = true) {
                val queue = model.moderationFor(alice)
                ModerationScreen(
                    auth = moderator,
                    restoring = restoring.value,
                    pending = DomainResult.Success(emptyList()),
                    busy = false,
                    actionError = null,
                    onBack = {},
                    onRetry = {},
                    onApprove = {},
                    onReject = { _, _ -> },
                    photoCount = queue.takeIf { it.loaded && !it.loading && it.error == null }?.items?.size,
                    photoQueue = { PhotoModeration(alice, model) },
                )
            }
        }
        val spotsTab = compose.onNodeWithText(label(R.string.moderation_tab_spots))
        val photosTab = compose.onNodeWithText(label(R.string.moderation_tab_photos))
        val emptySpots = compose.onNodeWithText(label(R.string.moderation_queue_empty))
        val emptyPhotos = compose.onNodeWithText(label(R.string.photos_queue_empty))
        val count = compose.activity.getString(R.string.moderation_pending_count, 0)
        spotsTab.assertIsSelected()
        emptySpots.assertIsDisplayed()
        compose.onAllNodesWithText(count).assertCountEquals(1)
        compose.runOnIdle { assertTrue(photos.queueRequests.isEmpty()) }

        photosTab.performClick().assertIsSelected()
        emptySpots.assertDoesNotExist()
        emptyPhotos.assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
        compose.onAllNodesWithText(count).assertCountEquals(1)
        compose.runOnIdle { response.complete(Unit) }
        compose.onNodeWithText(label(R.string.photos_offline)).assertIsDisplayed()
        emptyPhotos.assertDoesNotExist()
        compose.onNodeWithText(label(R.string.home_retry)).performClick()
        emptyPhotos.assertIsDisplayed()
        compose.onAllNodesWithText(count).assertCountEquals(2)

        compose.runOnIdle { restoring.value = true }
        photosTab.assertDoesNotExist()
        compose.runOnIdle { restoring.value = false }
        photosTab.assertIsSelected()
        emptyPhotos.assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()
        photosTab.assertIsSelected()
        emptyPhotos.assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(null, null), photos.queueRequests) }
    }

    @Test
    fun proposalListKeepsLongReasonAndLoadsOnlyTheExpandedPhotoHistory() {
        val proposal =
            SpotProposal(
                id,
                alice,
                "Теннисная площадка у городского парка",
                SportType.TENNIS,
                GeoPoint(56.3, 44.0),
                status = ProposalStatus.REJECTED,
                rejectReason = "Требуется уточнить расположение входа со стороны парка и приложить фотографию участка рядом с кортом.",
                createdAt = "2026-11-29T08:00:00Z",
            )
        val photos = FakePhotos(PhotoSubmission(bob, alice, PhotoTarget.proposal(id), PhotoStatus.REJECTED, null))
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(profile(alice)), photos)
        val state = mutableStateOf<DomainResult<List<SpotProposal>>?>(null)
        compose.setContent {
            SportSpotTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                    Box(Modifier.width(300.dp)) {
                        MyProposalsScreen(
                            alice,
                            false,
                            state.value,
                            {},
                            {},
                            { state.value = DomainResult.Success(listOf(proposal)) },
                            model,
                        )
                    }
                }
            }
        }
        val empty = compose.onNodeWithText(label(R.string.proposals_empty))
        val reason = compose.activity.getString(R.string.proposals_reason, proposal.rejectReason)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
        empty.assertDoesNotExist()
        compose.runOnIdle { state.value = DomainResult.Failure(DomainError.Network(NetworkIssue.SERVER)) }
        compose.onNodeWithText(label(R.string.network_server)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.home_retry)).assertIsDisplayed()
        empty.assertDoesNotExist()
        compose.runOnIdle { state.value = DomainResult.Success(emptyList()) }
        empty.assertIsDisplayed()
        compose.onNodeWithText(label(R.string.content_refresh)).performClick()
        compose.onNodeWithText(proposal.name).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2026-11-29", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(label(R.string.proposals_rejected)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(reason).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, photos.historyReads) }
        compose.onNodeWithText(label(R.string.photos_manage_proposal)).performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.photos_mine)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(label(R.string.photos_choose)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.photos_show_proposal_thumbnail)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.photos_remove_proposal)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, photos.historyReads) }
        compose.onNodeWithText(label(R.string.photos_hide_proposal)).performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.photos_mine)).assertDoesNotExist()
    }

    @Test
    fun savedProposalKeepsPendingPhotoControlsAndReusesThePreviewAsThumbnail() {
        val target = PhotoTarget.proposal(id)
        val sent = SpotProposal(id, alice, "Корт у парка", SportType.TENNIS, GeoPoint(56.3, 44.0))
        val photos = FakePhotos(PhotoSubmission(bob, alice, target, PhotoStatus.PENDING, null))
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(profile(alice)), photos)
        var opened = false
        compose.setContent {
            SportSpotTheme(darkTheme = true) {
                ProposalScreen(
                    owner = alice,
                    restoring = false,
                    busy = model.draftFor(alice).busy,
                    submission = DomainResult.Success(sent),
                    onBack = {},
                    onOpenAuth = {},
                    onViewProposals = { opened = true },
                    onSubmit = { _, _, _, _ -> error("Already submitted") },
                    photoAttachments = { proposal ->
                        PhotoEditor(alice, target.type.limit, model, PhotoTarget.proposal(checkNotNull(proposal).id))
                    },
                )
            }
        }
        compose.onNodeWithText(label(R.string.proposal_sent)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.proposal_number, id)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.profile_my_proposals)).performClick()
        compose.runOnIdle { assertTrue(opened) }
        compose.onNodeWithText(label(R.string.photos_choose)).performScrollTo().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(compose.activity.getString(R.string.photos_limits, 3)).performScrollTo().assertIsDisplayed()
        val show = compose.onNodeWithText(label(R.string.photos_show_proposal_thumbnail))
        show.performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals("No image requested", photos.lastPreviewOwner) }
        show.performClick()
        compose.waitUntil(5_000) { compose.runOnIdle { model.proposalThumbnail(alice, bob) != null } }
        compose.onNodeWithText(label(R.string.photos_hide_proposal_thumbnail)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(label(R.string.photos_preview)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(label(R.string.photos_remove_proposal)).performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.photos_no_proposal_uploads)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(bob), photos.removals)
            assertNull(model.proposalThumbnail(alice, bob))
        }
    }

    @Test
    fun spotPhotoSectionKeepsOneRefreshAndSendsThePickedImage() {
        val context = compose.activity.applicationContext
        val source = File.createTempFile("photo-picker-test", ".jpg", context.cacheDir)
        try {
            source.writeBytes(image(128, 64))
            val photos = FakePhotos(null)
            val model = PhotosViewModel(context, FakeAuth(profile(alice)), photos)
            val narrow = mutableStateOf(false)
            val picker = TestPhotoPicker(Uri.fromFile(source))
            val spot = Spot(SpotId("osm", "way:7"), "Площадка у набережной", SportType.TENNIS, GeoPoint(56.3, 44.0))
            compose.setContent {
                SportSpotTheme(darkTheme = !narrow.value) {
                    val density = Density(LocalDensity.current.density, if (narrow.value) 1.6f else 1f)
                    CompositionLocalProvider(
                        LocalDensity provides density,
                        LocalActivityResultRegistryOwner provides picker,
                    ) {
                        Surface(
                            modifier = Modifier.size(if (narrow.value) 300.dp else 400.dp, 670.dp).testTag("spot-photo-details"),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            SpotDetailsScreen(
                                spotId = spot.id,
                                state = HomeUiState.Content(listOf(spot)),
                                onRetry = {},
                                onBack = {},
                                onOpenReviews = {},
                                onShowMap = {},
                                userPhotos = { SpotUserPhotos(alice, PhotoTarget.spot(it.id), model, onOpenAuth = {}) },
                            )
                        }
                    }
                }
            }
            val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
            val choose = compose.onNodeWithText(label(R.string.photos_choose))
            val refresh = compose.onNodeWithText(label(R.string.photos_refresh))
            for (small in listOf(false, true)) {
                compose.runOnIdle { narrow.value = small }
                compose.onNode(hasText(label(R.string.photos_gallery)) and heading).performScrollTo().assertIsDisplayed()
                compose.onNodeWithText(label(R.string.photos_empty_gallery)).performScrollTo().assertIsDisplayed()
                compose.onNode(hasText(label(R.string.photos_add)) and heading).assertHasNoClickAction()
                compose.onAllNodesWithText(label(R.string.photos_refresh)).assertCountEquals(1)
                refresh.performScrollTo().assertHeightIsAtLeast(48.dp).assertIsEnabled()
                val mine = compose.onNodeWithText(label(R.string.photos_my_uploads)).fetchSemanticsNode().boundsInRoot
                val refreshTop = refresh.fetchSemanticsNode().boundsInRoot.top
                assertEquals(small, refreshTop >= mine.bottom)
                choose
                    .performScrollTo()
                    .assertHeightIsAtLeast(48.dp)
                    .assertWidthIsAtLeast(200.dp)
                    .assertIsEnabled()
                captureSpotPhotoDetails(if (small) "spot-photo-light-narrow.png" else "spot-photo-dark.png")
            }
            compose.runOnIdle {
                assertEquals(1, photos.historyReads)
                assertEquals(1, photos.galleryReads)
            }
            refresh.performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(2, photos.historyReads)
                assertEquals(2, photos.galleryReads)
            }
            choose.performScrollTo().performClick()
            val send = label(R.string.photos_send)
            compose.waitUntil(5_000) { compose.onAllNodesWithText(send).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(send).performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.photos_pending)).performScrollTo().assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(1, picker.launches)
                assertEquals(alice, photos.uploads.single().ownerId)
                assertEquals(target, photos.uploads.single().target)
            }
        } finally {
            source.delete()
        }
    }

    @Test
    fun guestSeesTheUploadHeadingAndUsesTheExistingSignInAction() {
        val model = PhotosViewModel(compose.activity.applicationContext, FakeAuth(AuthState.Guest), FakePhotos(null))
        var signIns = 0
        compose.setContent {
            SportSpotTheme {
                SpotUserPhotos(null, target, model) { signIns++ }
            }
        }
        compose.onNodeWithText(label(R.string.photos_add)).assertHasNoClickAction()
        compose.onNodeWithText(label(R.string.photos_choose)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.photos_refresh_gallery)).assertIsEnabled()
        compose.onNodeWithText(label(R.string.content_open_auth)).performClick()
        compose.runOnIdle { assertEquals(1, signIns) }
    }

    @Test
    fun proposalMapPreservesTheFormAndPhotosThroughConfirmCancelAndRestore() {
        val context = compose.activity.applicationContext
        val source = File.createTempFile("proposal-photo", ".jpg", context.cacheDir)
        val showing = mutableStateOf(true)
        compose.activityRule.scenario.onActivity {
            OsmMapTiles.initialize(it)
            MapLibre.setConnected(false)
        }
        try {
            source.writeBytes(image(128, 64))
            val picker = TestPhotoPicker(Uri.fromFile(source))
            val auth = FakeAuth(profile(alice))
            val photos = FakePhotos(null)
            val model = PhotosViewModel(context, auth, photos)
            val busy = mutableStateOf(false)
            val center = GeoPoint(56.3269, 44.0059)
            val manual = ProposalCoordinates("56,4500001", "44,2000002")
            val restoration = StateRestorationTester(compose)
            var submitted: SpotProposal? = null
            restoration.setContent {
                SportSpotTheme(darkTheme = true) {
                    val authState by auth.authState.collectAsState()
                    val owner = (authState as? AuthState.Authenticated)?.profile?.id
                    CompositionLocalProvider(
                        LocalDensity provides Density(LocalDensity.current.density * 1.35f, 1.5f),
                        LocalActivityResultRegistryOwner provides picker,
                    ) {
                        if (showing.value) {
                            ProposalScreen(
                                owner = owner,
                                restoring = false,
                                busy = busy.value,
                                submission = null,
                                onBack = {},
                                onOpenAuth = {},
                                onViewProposals = {},
                                onSubmit = { name, sport, point, address ->
                                    submitted = SpotProposal("test-proposal", alice, name, sport, point, address = address)
                                },
                                mapCenter = center,
                            ) {
                                if (owner != null) PhotoEditor(owner, PhotoTargetType.PROPOSAL.limit, model)
                            }
                        }
                    }
                }
            }
            val name = compose.onNodeWithContentDescription(label(R.string.proposal_name))
            val address = compose.onNodeWithContentDescription(label(R.string.proposal_address))
            val latitude = compose.onNodeWithContentDescription(label(R.string.proposal_latitude))
            val longitude = compose.onNodeWithContentDescription(label(R.string.proposal_longitude))
            val open = compose.onNodeWithText(label(R.string.proposal_map_open))
            val confirm = compose.onNodeWithText(label(R.string.proposal_map_confirm))
            val discard = compose.onNodeWithText(label(R.string.photos_discard))
            name.performScrollTo().performTextInput("Корт у парка")
            address.performScrollTo().performTextInput("Южный вход")
            compose.onNodeWithText(label(R.string.proposal_sport_hint)).performScrollTo().performClick()
            compose.onNodeWithText(label(SportType.TENNIS.labelRes())).performClick()
            compose.activityRule.scenario.onActivity { activity ->
                WindowCompat.getInsetsController(activity.window, activity.window.decorView).hide(WindowInsetsCompat.Type.ime())
            }
            compose.waitUntil(5_000) { compose.runOnIdle { model.readyFor(alice) } }
            val choosePhoto = compose.onNodeWithText(label(R.string.photos_choose))
            choosePhoto.performScrollTo()
            choosePhoto.assertIsEnabled().performClick()
            compose.runOnIdle { assertEquals("Photo picker launches", 1, picker.launches) }
            compose.waitUntil(5_000) { compose.runOnIdle { !model.draftFor(alice).preparing } }
            compose.runOnIdle {
                assertNull(model.draftFor(alice).error)
                assertEquals("Prepared attachments", 1, model.draftFor(alice).attachments.size)
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText(label(R.string.photos_discard)).fetchSemanticsNodes().isNotEmpty() }
            discard.performScrollTo().assertIsDisplayed()
            val attachmentId =
                compose.runOnIdle {
                    model
                        .draftFor(alice)
                        .attachments
                        .single()
                        .id
                }

            open.performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.proposal_map_title)).assertIsDisplayed()
            compose.onNodeWithText(label(R.string.map_attribution)).performScrollTo().assertIsDisplayed()
            confirm.performScrollTo().assertIsNotEnabled()
            awaitMapAt(center)
            tapProposalMap()
            val chosen = displayedProposalPoint()
            val map = awaitMapAt(center)
            onView(isAssignableFrom(MapView::class.java)).perform(swipeUp())
            compose.waitUntil(5_000) {
                compose.runOnIdle {
                    abs(checkNotNull(map.cameraPosition.target).latitude - center.latitude) > 0.0001
                }
            }
            assertEquals(chosen, displayedProposalPoint())
            restoration.emulateSavedInstanceStateRestore()
            assertEquals(chosen, displayedProposalPoint())
            compose.runOnIdle { busy.value = true }
            confirm.performScrollTo().assertIsNotEnabled()
            compose.runOnIdle { busy.value = false }
            confirm.performScrollTo().performClick()
            latitude.performScrollTo().assertTextContains(chosen.latitude)
            longitude.performScrollTo().assertTextContains(chosen.longitude)

            open.performScrollTo().performClick()
            awaitMapAt(checkNotNull(chosen.pointOrNull()))
            assertEquals(chosen, displayedProposalPoint())
            tapProposalMap()
            assertTrue(displayedProposalPoint() != chosen)
            compose.onNodeWithText(label(R.string.content_cancel)).performScrollTo().performClick()
            longitude.performScrollTo().assertTextContains(chosen.longitude)
            latitude.performScrollTo().assertTextContains(chosen.latitude)

            latitude.performScrollTo().performTextReplacement(manual.latitude)
            longitude.performScrollTo().performTextReplacement(manual.longitude)
            open.performScrollTo().performClick()
            awaitMapAt(checkNotNull(manual.pointOrNull()))
            assertEquals(ProposalCoordinates.fromPoint(checkNotNull(manual.pointOrNull())), displayedProposalPoint())
            tapProposalMap()
            pressBack()
            latitude.performScrollTo().assertTextContains(manual.latitude)
            longitude.performScrollTo().assertTextContains(manual.longitude)
            discard.performScrollTo().assertIsDisplayed()
            compose.runOnIdle {
                assertNull(submitted)
                assertTrue(photos.uploads.isEmpty())
                assertEquals(
                    attachmentId,
                    model
                        .draftFor(alice)
                        .attachments
                        .single()
                        .id,
                )
            }
            open.performScrollTo().performClick()
            awaitMapAt(checkNotNull(manual.pointOrNull()))
            tapProposalMap()
            val finalPoint = displayedProposalPoint()
            confirm.performScrollTo().performClick()
            compose.onNodeWithText(label(R.string.proposal_submit)).performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(
                    SpotProposal(
                        "test-proposal",
                        alice,
                        "Корт у парка",
                        SportType.TENNIS,
                        checkNotNull(finalPoint.pointOrNull()),
                        address = "Южный вход",
                    ),
                    submitted,
                )
                auth.authState.value = profile(bob)
            }
            compose.onNodeWithText("Корт у парка").assertDoesNotExist()
            discard.assertDoesNotExist()
        } finally {
            compose.runOnIdle { showing.value = false }
            compose.activityRule.scenario.onActivity { MapLibre.setConnected(null) }
            source.delete()
        }
    }

    @Test
    fun preparationResizesJpegStripsGpsAndRejectsNonImages() =
        runBlocking {
            val context = compose.activity.applicationContext
            val source = File.createTempFile("fixture-photo", ".jpg", context.cacheDir)
            try {
                source.writeBytes(image(2400, 1200))
                ExifInterface(source.path).apply {
                    setAttribute(ExifInterface.TAG_GPS_LATITUDE, "56/1,1/1,0/1")
                    setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                    setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                    saveAttributes()
                }
                assertTrue(ExifInterface(source.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null)
                val bytes = preparePhoto(context, Uri.fromFile(source)).jpeg
                assertTrue(bytes.size <= MAX_USER_PHOTO_BYTES)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                assertEquals("image/jpeg", options.outMimeType)
                assertEquals(800, options.outWidth)
                assertEquals(1600, options.outHeight)
                source.writeBytes(bytes)
                assertNull(ExifInterface(source.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
                source.writeText("<svg />")
                val failure = runCatching { preparePhoto(context, Uri.fromFile(source)) }.exceptionOrNull() as? PhotoException
                assertEquals(PhotoError.INVALID, failure?.error)
            } finally {
                source.delete()
            }
            Unit
        }

    private fun awaitMapAt(center: GeoPoint): MapLibreMap {
        val map = AtomicReference<MapLibreMap>()
        onView(isAssignableFrom(MapView::class.java)).check { view, _ -> (view as MapView).getMapAsync { map.set(it) } }
        compose.waitUntil(10_000) {
            compose.runOnIdle {
                val target = map.get()?.cameraPosition?.target
                target != null && abs(target.latitude - center.latitude) < 0.0001 && abs(target.longitude - center.longitude) < 0.0001
            }
        }
        return checkNotNull(map.get())
    }

    private fun tapProposalMap() {
        val previous = displayedProposalPointOrNull()
        onView(isAssignableFrom(MapView::class.java)).perform(
            GeneralClickAction(
                Tap.SINGLE,
                { view ->
                    val origin = IntArray(2)
                    view.getLocationOnScreen(origin)
                    floatArrayOf(origin[0] + view.width * 0.63f, origin[1] + view.height * 0.55f)
                },
                Press.FINGER,
                InputDevice.SOURCE_TOUCHSCREEN,
                MotionEvent.BUTTON_PRIMARY,
            ),
        )
        // MapLibre posts map clicks after Espresso's touch action has returned.
        compose.waitUntil(5_000) { displayedProposalPointOrNull()?.let { it != previous } == true }
    }

    private fun displayedProposalPoint(): ProposalCoordinates = checkNotNull(displayedProposalPointOrNull())

    private fun displayedProposalPointOrNull(): ProposalCoordinates? {
        val text =
            compose
                .onAllNodesWithText("Широта:", substring = true)
                .fetchSemanticsNodes()
                .singleOrNull()
                ?.config
                ?.get(SemanticsProperties.Text)
                ?.single()
                ?.text ?: return null
        val (latitude, longitude) = text.lines().map { it.substringAfter(": ") }
        return ProposalCoordinates(latitude, longitude)
    }

    private fun label(res: Int) = compose.activity.getString(res)

    private fun captureSpotPhotoDetails(fileName: String) {
        if (InstrumentationRegistry.getArguments().getString("spotPhotoScreenshots") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = compose.onNodeWithTag("spot-photo-details").captureToImage().asAndroidBitmap()
        context.filesDir
            .resolve(fileName)
            .outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class TestPhotoPicker(
        private val chosen: Uri,
    ) : ActivityResultRegistryOwner {
        var launches = 0
            private set

        override val activityResultRegistry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    assertTrue(contract is ActivityResultContracts.PickMultipleVisualMedia)
                    launches++
                    dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(chosen))
                }
            }
    }

    private fun profile(
        id: String,
        role: UserRole = UserRole.USER,
    ) = AuthState.Authenticated(UserProfile(id, "Tester", "tester@example.invalid", role))

    private class FakeAuth(
        initialState: AuthState,
    ) : AuthRepository {
        override val authState = MutableStateFlow(initialState)

        override suspend fun getAuthState() = authState.value

        override suspend fun signIn(
            email: String,
            password: String,
        ): UserProfile = error("Unexpected login")

        override suspend fun signUp(
            name: String,
            email: String,
            password: String,
        ) = Unit

        override suspend fun signOut() {
            authState.value = AuthState.Guest
        }
    }

    private class FakePhotos(
        private val item: PhotoSubmission?,
    ) : UserPhotoRepository {
        var approved = false
        var lastPreviewOwner: String? = "No image requested"
        var readQueue: suspend (String?) -> List<PhotoSubmission> = { emptyList() }
        val queueRequests = mutableListOf<String?>()
        val decisions = mutableListOf<Triple<String, String, String?>>()
        val uploads = mutableListOf<PhotoSubmission>()
        val removals = mutableListOf<String>()
        var galleryReads = 0
        var historyReads = 0

        override suspend fun upload(
            ownerId: String,
            target: PhotoTarget,
            attachment: PhotoAttachment,
        ): PhotoSubmission = PhotoSubmission(attachment.id, ownerId, target, PhotoStatus.PENDING, null).also { uploads.add(it) }

        override suspend fun mine(
            ownerId: String,
            target: PhotoTarget,
        ): List<PhotoSubmission> {
            historyReads++
            return (listOfNotNull(item) + uploads).filter { it.ownerId == ownerId && it.target == target && it.id !in removals }
        }

        override suspend fun remove(
            ownerId: String,
            photoId: String,
        ) {
            removals.add(photoId)
        }

        override suspend fun gallery(target: PhotoTarget): List<String> {
            galleryReads++
            return if (approved && item?.target == target) listOf(item.id) else emptyList()
        }

        override suspend fun image(
            photoId: String,
            previewOwnerId: String?,
        ): ByteArray {
            lastPreviewOwner = previewOwnerId
            return image(128, 64)
        }

        override suspend fun queue(
            moderatorId: String,
            proposalId: String?,
        ): List<PhotoSubmission> {
            queueRequests.add(proposalId)
            return readQueue(proposalId)
        }

        override suspend fun decide(
            moderatorId: String,
            photoId: String,
            rejectionReason: String?,
        ) {
            decisions.add(Triple(moderatorId, photoId, rejectionReason))
        }
    }
}

private fun image(
    width: Int,
    height: Int,
): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        bitmap.eraseColor(Color.GREEN)
        return ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output))
            output.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
}
