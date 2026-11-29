package com.mirawuse.sportspot.presentation.ui.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.photo.PhotoAttachment
import com.mirawuse.sportspot.domain.model.photo.PhotoError
import com.mirawuse.sportspot.domain.model.photo.PhotoException
import com.mirawuse.sportspot.domain.model.photo.PhotoSubmission
import com.mirawuse.sportspot.domain.model.photo.PhotoTarget
import com.mirawuse.sportspot.domain.model.photo.PhotoTargetType
import com.mirawuse.sportspot.domain.repository.AuthRepository
import com.mirawuse.sportspot.domain.repository.UserPhotoRepository
import com.mirawuse.sportspot.domain.result.DomainError
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal data class PhotoHistoryState(
    val items: List<PhotoSubmission> = emptyList(),
    val loading: Boolean = false,
    val error: PhotoError? = null,
    val detail: DomainError? = null,
    val loaded: Boolean = false,
)

internal data class PhotoDraftState(
    val attachments: List<PhotoAttachment> = emptyList(),
    val preparing: Boolean = false,
    val sending: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val error: PhotoError? = null,
    val detail: DomainError? = null,
) {
    val busy: Boolean get() = preparing || sending
}

@HiltViewModel
internal class PhotosViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val auth: AuthRepository,
        private val repository: UserPhotoRepository,
        val spotCovers: SpotCoverLoader = SpotCoverLoader(repository),
    ) : ViewModel() {
        private var sessionOwner by mutableStateOf<String?>(null)
        private var draft by mutableStateOf(PhotoDraftState())
        private var savedTarget by mutableStateOf<PhotoTarget?>(null)
        private val history = mutableStateMapOf<PhotoTarget, PhotoHistoryState>()
        private val proposalThumbnails = mutableStateMapOf<String, Bitmap>()
        private val reads = mutableMapOf<PhotoTarget, Job>()
        private var work: Job? = null
        private var moderation by mutableStateOf(PhotoHistoryState())
        private var moderationJob: Job? = null

        init {
            viewModelScope.launch {
                auth.authState.collect { state ->
                    val owner = (state as? AuthState.Authenticated)?.profile?.id
                    if (owner != sessionOwner) {
                        sessionOwner = owner
                        work?.cancel()
                        moderationJob?.cancel()
                        moderation = PhotoHistoryState()
                        reads.values.forEach(Job::cancel)
                        reads.clear()
                        draft = PhotoDraftState()
                        savedTarget = null
                        history.clear()
                        proposalThumbnails.clear()
                    }
                }
            }
        }

        fun readyFor(owner: String?): Boolean = owner != null && sessionOwner == owner

        private fun current(owner: String): Boolean = readyFor(owner)

        fun draftFor(owner: String): PhotoDraftState = if (current(owner)) draft else PhotoDraftState()

        fun savedFor(owner: String?): PhotoTarget? = savedTarget.takeIf { owner != null && current(owner) }

        fun historyFor(
            owner: String,
            target: PhotoTarget,
        ): PhotoHistoryState = history[target]?.takeIf { current(owner) } ?: PhotoHistoryState()

        fun load(
            owner: String,
            target: PhotoTarget,
        ) {
            if (!current(owner) || reads[target]?.isActive == true) return
            val previous = historyFor(owner, target)
            history[target] = previous.copy(loading = true, error = null, detail = null)
            reads[target] =
                viewModelScope.launch {
                    try {
                        val items = repository.mine(owner, target)
                        if (current(owner)) history[target] = PhotoHistoryState(items, loaded = true)
                    } catch (error: PhotoException) {
                        if (current(owner)) history[target] = previous.copy(loading = false, error = error.error, detail = error.detail)
                    }
                }
        }

        fun select(
            owner: String,
            uris: List<Uri>,
            limit: Int,
        ) {
            if (!current(owner) || draft.busy || uris.isEmpty()) return
            if (draft.attachments.size + uris.size > limit) {
                draft = draft.copy(error = PhotoError.LIMIT, detail = null)
                return
            }
            draft = draft.copy(preparing = true, error = null, detail = null)
            work =
                viewModelScope.launch {
                    try {
                        for (uri in uris) {
                            val prepared = preparePhoto(context, uri)
                            if (!current(owner)) return@launch
                            draft = draft.copy(attachments = draft.attachments + prepared)
                        }
                    } catch (error: PhotoException) {
                        if (current(owner)) draft = draft.copy(error = error.error, detail = error.detail)
                    } finally {
                        if (current(owner)) draft = draft.copy(preparing = false)
                    }
                }
        }

        fun discard(
            owner: String,
            id: String,
        ) {
            if (current(owner) && !draft.busy) draft = draft.copy(attachments = draft.attachments.filterNot { it.id == id })
        }

        fun cancel(owner: String) {
            if (current(owner)) work?.cancel()
        }

        fun clearDraft(owner: String) {
            if (current(owner) && !draft.busy) draft = PhotoDraftState()
        }

        fun afterParentSaved(
            owner: String,
            target: PhotoTarget,
        ) {
            if (!current(owner) || savedTarget == target) return
            savedTarget = target
            send(owner, target)
        }

        fun send(
            owner: String,
            target: PhotoTarget,
        ) {
            if (!current(owner) || draft.busy || draft.attachments.isEmpty()) return
            val batch = draft.attachments
            draft = draft.copy(sending = true, completed = 0, total = batch.size, error = null, detail = null)
            work =
                viewModelScope.launch {
                    try {
                        for (attachment in batch) {
                            val thumbnail = if (target.type == PhotoTargetType.PROPOSAL) decodeThumbnail(attachment.jpeg) else null
                            val added = repository.upload(owner, target, attachment)
                            if (!current(owner)) return@launch
                            if (thumbnail != null) cacheProposalThumbnail(added.id, thumbnail)
                            val previous = historyFor(owner, target)
                            history[target] = previous.copy(items = (previous.items.filterNot { it.id == added.id }) + added)
                            draft =
                                draft.copy(attachments = draft.attachments.filterNot { it.id == added.id }, completed = draft.completed + 1)
                        }
                    } catch (error: PhotoException) {
                        if (current(owner)) draft = draft.copy(error = error.error, detail = error.detail)
                    } finally {
                        if (current(owner)) {
                            draft = draft.copy(sending = false)
                            reads.remove(target)?.cancel()
                            load(owner, target)
                        }
                    }
                }
        }

        fun remove(
            owner: String,
            target: PhotoTarget,
            photo: PhotoSubmission,
        ) {
            if (!current(owner) || draft.busy || photo.ownerId != owner || photo.target != target) return
            draft = draft.copy(sending = true, error = null, detail = null, total = 0)
            work =
                viewModelScope.launch {
                    try {
                        repository.remove(owner, photo.id)
                        if (target.type == PhotoTargetType.SPOT) spotCovers.invalidate(target)
                        if (current(owner)) {
                            proposalThumbnails.remove(photo.id)
                            val previous = historyFor(owner, target)
                            history[target] = previous.copy(items = previous.items.filterNot { it.id == photo.id })
                            reads.remove(target)?.cancel()
                            load(owner, target)
                        }
                    } catch (error: PhotoException) {
                        if (current(owner)) draft = draft.copy(error = error.error, detail = error.detail)
                    } finally {
                        if (current(owner)) draft = draft.copy(sending = false)
                    }
                }
        }

        suspend fun image(
            id: String,
            owner: String?,
            rememberProposalThumbnail: Boolean = false,
        ): ByteArray {
            val bytes = repository.image(id, owner)
            if (rememberProposalThumbnail && owner != null && current(owner) && id !in proposalThumbnails) {
                val thumbnail = decodeThumbnail(bytes)
                if (thumbnail != null && current(owner)) cacheProposalThumbnail(id, thumbnail)
            }
            return bytes
        }

        fun proposalThumbnail(
            owner: String,
            id: String,
        ): Bitmap? = proposalThumbnails[id]?.takeIf { current(owner) }

        private fun cacheProposalThumbnail(
            id: String,
            bitmap: Bitmap,
        ) {
            if (id !in proposalThumbnails && proposalThumbnails.size >= 12) {
                proposalThumbnails.remove(proposalThumbnails.keys.first())
            }
            proposalThumbnails[id] = bitmap
        }

        suspend fun gallery(target: PhotoTarget): List<String> =
            if (target.type == PhotoTargetType.SPOT) spotCovers.gallery(target) else repository.gallery(target)

        suspend fun queue(
            owner: String,
            proposalId: String?,
        ): List<PhotoSubmission> = repository.queue(owner, proposalId)

        fun moderationFor(owner: String): PhotoHistoryState = if (current(owner)) moderation else PhotoHistoryState()

        fun loadModeration(owner: String) = updateModeration(owner)

        fun moderate(
            owner: String,
            id: String,
            reason: String?,
        ) = updateModeration(owner, id, reason)

        private fun updateModeration(
            owner: String,
            id: String? = null,
            reason: String? = null,
        ) {
            if (!current(owner) || moderationJob?.isActive == true) return
            moderation = moderation.copy(loading = true, error = null, detail = null)
            moderationJob =
                viewModelScope.launch {
                    try {
                        if (id != null) {
                            repository.decide(owner, id, reason)
                            if (!current(owner)) return@launch
                            moderation = moderation.copy(items = moderation.items.filterNot { it.id == id })
                        }
                        val items = repository.queue(owner, null)
                        if (current(owner)) moderation = PhotoHistoryState(items, loaded = true)
                    } catch (error: PhotoException) {
                        if (current(owner)) moderation = moderation.copy(loading = false, error = error.error, detail = error.detail)
                    }
                }
        }
    }

private suspend fun decodeThumbnail(bytes: ByteArray): Bitmap? =
    withContext(Dispatchers.Default) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / sample > 128) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
