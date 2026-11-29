package com.mirawuse.sportspot.presentation.ui.photos

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mirawuse.sportspot.domain.model.photo.PhotoError
import com.mirawuse.sportspot.domain.model.photo.PhotoException
import com.mirawuse.sportspot.domain.model.photo.PhotoStatus
import com.mirawuse.sportspot.domain.model.photo.PhotoSubmission
import com.mirawuse.sportspot.domain.model.photo.PhotoTarget
import com.mirawuse.sportspot.domain.model.photo.PhotoTargetType
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.presentation.R
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButton
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButtonVariant
import com.mirawuse.sportspot.presentation.ui.components.SportSpotStatusBadge
import com.mirawuse.sportspot.presentation.ui.components.StatusTone
import com.mirawuse.sportspot.presentation.ui.forms.FormCard
import com.mirawuse.sportspot.presentation.ui.forms.networkRetryReady
import com.mirawuse.sportspot.presentation.ui.forms.userMessage
import com.mirawuse.sportspot.presentation.ui.theme.SportSpotSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PhotoEditor(
    owner: String,
    limit: Int,
    model: PhotosViewModel,
    target: PhotoTarget? = null,
    allowUpload: Boolean = true,
    enabled: Boolean = true,
    insideSpotDetails: Boolean = false,
) {
    val state = model.draftFor(owner)
    val editable = enabled && model.readyFor(owner)
    val proposal = target?.takeIf { it.type == PhotoTargetType.PROPOSAL }
    val contract = remember(limit) { ActivityResultContracts.PickMultipleVisualMedia(limit) }
    val attachmentsUsed =
        target?.let { current ->
            model.historyFor(owner, current).items.count { photo ->
                photo.status != PhotoStatus.REJECTED && state.attachments.none { it.id == photo.id }
            }
        } ?: 0
    val picker = rememberLauncherForActivityResult(contract) { images -> model.select(owner, images, limit - attachmentsUsed) }
    val canChoose = editable && !state.busy && state.attachments.size + attachmentsUsed < limit
    val choose: @Composable () -> Unit = {
        PhotoActionButton(
            label = R.string.photos_choose,
            enabled = canChoose,
            modifier = if (insideSpotDetails) Modifier.fillMaxWidth() else Modifier,
            icon = if (insideSpotDetails || proposal != null) R.drawable.ic_photo_add else null,
        ) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.sm)) {
        if (proposal != null) {
            PhotoHistory(owner, proposal, model)
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        }
        if (insideSpotDetails) {
            SpotPhotoUploadHeading(limit)
            choose()
        } else {
            Text(
                stringResource(R.string.photos_add),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.photos_limits, limit), style = MaterialTheme.typography.bodySmall)
        }
        for (attachment in state.attachments) {
            key(attachment.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PhotoBitmap(attachment.jpeg, Modifier.size(64.dp))
                    PhotoActionButton(R.string.photos_discard, enabled = !state.busy && editable) { model.discard(owner, attachment.id) }
                }
            }
        }
        if (state.preparing) Text(stringResource(R.string.photos_preparing))
        if (state.sending && state.total > 0) {
            LinearProgressIndicator(progress = { state.completed.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.photos_progress, state.completed, state.total))
        }
        if (state.busy && state.total != 0 || state.preparing) {
            PhotoActionButton(R.string.content_cancel) { model.cancel(owner) }
        }
        state.error?.let { PhotoErrorText(it, state.detail) }
        if (!insideSpotDetails) choose()
        if (target != null && allowUpload && state.attachments.isNotEmpty()) {
            SportSpotButton(
                text = stringResource(if (state.error == null) R.string.photos_send else R.string.home_retry),
                onClick = { model.send(owner, target) },
                enabled = editable && !state.busy,
            )
        }
        if (target != null && !insideSpotDetails && proposal == null) PhotoHistory(owner, target, model)
    }
}

@Composable
internal fun PhotoHistory(
    owner: String,
    target: PhotoTarget,
    model: PhotosViewModel,
    insideSpotDetails: Boolean = false,
) {
    val ready = model.readyFor(owner)
    LaunchedEffect(owner, target, ready) { if (ready) model.load(owner, target) }
    val history = model.historyFor(owner, target)
    val busy = model.draftFor(owner).busy
    if (target.type == PhotoTargetType.PROPOSAL) {
        Text(
            stringResource(R.string.photos_mine),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (!ready || history.loading || (!history.loaded && history.error == null)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        history.error?.let { PhotoErrorText(it, history.detail) }
        if (history.loaded && !history.loading && history.error == null && history.items.isEmpty()) {
            Text(stringResource(R.string.photos_no_proposal_uploads), style = MaterialTheme.typography.bodyMedium)
        }
        history.items.forEachIndexed { index, item ->
            key(owner, item.id) {
                ProposalPhotoRow(index + 1, owner, target, item, model, busy)
            }
        }
        val error = history.error
        if (error == null || error.canRetryPhotoRead()) {
            PhotoActionButton(
                label = if (error == null) R.string.photos_refresh else R.string.home_retry,
                enabled = ready && !history.loading && !busy && networkRetryReady(history.detail),
                icon = R.drawable.ic_action_refresh,
            ) { model.load(owner, target) }
        }
        return
    }
    if (history.items.isNotEmpty() || history.loading || history.error != null) {
        if (!insideSpotDetails) Text(stringResource(R.string.photos_mine), style = MaterialTheme.typography.titleMedium)
        if (history.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        history.error?.let { PhotoErrorText(it, history.detail) }
        for ((index, item) in history.items.withIndex()) {
            key(owner, item.id) {
                var preview by remember { mutableStateOf(false) }
                val title = stringResource(R.string.moderation_photo_number, index + 1)
                val actions: @Composable () -> Unit = {
                    PhotoStatusBadge(item.status)
                    item.rejectionReason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (item.status == PhotoStatus.PENDING || item.status == PhotoStatus.APPROVED) {
                        PhotoVisibilityButton(preview) { preview = !preview }
                        if (preview) RemotePhoto(item.id, model, owner)
                    }
                    PhotoActionButton(R.string.photos_remove, enabled = !busy, danger = true) { model.remove(owner, target, item) }
                }
                if (insideSpotDetails) {
                    if (index > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.xs)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        actions()
                    }
                } else {
                    FormCard(title) { actions() }
                }
            }
        }
        if (!insideSpotDetails) {
            PhotoActionButton(R.string.photos_refresh, enabled = !history.loading) { model.load(owner, target) }
        }
    }
}

@Composable
private fun ProposalPhotoRow(
    number: Int,
    owner: String,
    target: PhotoTarget,
    item: PhotoSubmission,
    model: PhotosViewModel,
    busy: Boolean,
) {
    var preview by rememberSaveable { mutableStateOf(false) }
    val thumbnail = model.proposalThumbnail(owner, item.id)
    val canPreview = item.status == PhotoStatus.PENDING || item.status == PhotoStatus.APPROVED
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceVariant,
        contentColor = colors.onSurface,
    ) {
        Column(Modifier.padding(SportSpotSpacing.sm), verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.xs)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SportSpotSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                    if (thumbnail == null || !canPreview) {
                        Icon(painterResource(R.drawable.ic_photo_image), contentDescription = null, modifier = Modifier.size(28.dp))
                    } else {
                        Image(
                            thumbnail.asImageBitmap(),
                            stringResource(R.string.photos_preview),
                            Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.xs)) {
                    Text(stringResource(R.string.moderation_photo_number, number), style = MaterialTheme.typography.titleSmall)
                    PhotoStatusBadge(item.status)
                }
            }
            item.rejectionReason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SportSpotSpacing.sm)) {
                if (canPreview) {
                    PhotoActionButton(
                        label = if (preview) R.string.photos_hide_proposal_thumbnail else R.string.photos_show_proposal_thumbnail,
                        icon = if (preview) R.drawable.ic_photo_hidden else R.drawable.ic_photo_visibility,
                    ) { preview = !preview }
                }
                PhotoActionButton(R.string.photos_remove_proposal, enabled = !busy, danger = true) { model.remove(owner, target, item) }
            }
            if (canPreview && preview) RemotePhoto(item.id, model, owner, rememberProposalThumbnail = true)
        }
    }
}

@Composable
internal fun RemotePhoto(
    id: String,
    model: PhotosViewModel,
    owner: String? = null,
    modifier: Modifier = Modifier.fillMaxWidth().height(200.dp),
    scale: ContentScale = ContentScale.Fit,
    rememberProposalThumbnail: Boolean = false,
) {
    // Scope the state itself to the account. produceState keys alone retain the old value during a reload.
    key(owner, id) {
        var attempt by rememberSaveable { mutableIntStateOf(0) }
        val result by produceState<Result<ByteArray>?>(null, attempt) {
            value = null
            value =
                try {
                    Result.success(model.image(id, owner, rememberProposalThumbnail))
                } catch (error: PhotoException) {
                    Result.failure(error)
                }
        }
        val error = result?.exceptionOrNull() as? PhotoException
        val bytes = result?.getOrNull()
        when {
            bytes != null -> PhotoBitmap(bytes, modifier, scale)
            error != null ->
                Column {
                    PhotoErrorText(error.error, error.detail)
                    if (error.error.canRetryPhotoRead()) {
                        PhotoActionButton(R.string.home_retry, enabled = networkRetryReady(error.detail)) { attempt++ }
                    }
                }
            else -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun PhotoBitmap(
    bytes: ByteArray,
    modifier: Modifier,
    scale: ContentScale = ContentScale.Crop,
) {
    val bitmap by produceState<ImageBitmap?>(null, bytes) {
        value =
            withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            }
    }
    Box(modifier.clip(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
        bitmap?.let { image ->
            Image(image, stringResource(R.string.photos_preview), Modifier.matchParentSize(), contentScale = scale)
        }
    }
}

@Composable
internal fun PhotoActionButton(
    label: Int,
    enabled: Boolean = true,
    danger: Boolean = false,
    icon: Int? = if (label == R.string.photos_refresh) R.drawable.ic_action_refresh else null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SportSpotButton(
        text = stringResource(label),
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        icon = icon,
        variant = if (danger) SportSpotButtonVariant.DANGER else SportSpotButtonVariant.SECONDARY,
    )
}

@Composable
internal fun PhotoVisibilityButton(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    PhotoActionButton(
        label = if (expanded) R.string.photos_hide_preview else R.string.photos_show_preview,
        icon = if (expanded) R.drawable.ic_photo_hidden else R.drawable.ic_photo_visibility,
        onClick = onClick,
    )
}

@Composable
internal fun PhotoErrorText(
    error: PhotoError,
    detail: DomainError? = null,
) {
    Text((detail as? DomainError.Network)?.userMessage() ?: stringResource(error.labelRes()), color = MaterialTheme.colorScheme.error)
}

internal fun PhotoError.canRetryPhotoRead(): Boolean =
    this == PhotoError.OFFLINE || this == PhotoError.UNAVAILABLE || this == PhotoError.RATE_LIMITED

@Composable
internal fun PhotoStatusBadge(status: PhotoStatus) {
    val (label, tone) =
        when (status) {
            PhotoStatus.UPLOADING -> R.string.photos_incomplete to StatusTone.NEUTRAL
            PhotoStatus.PENDING -> R.string.photos_pending to StatusTone.PENDING
            PhotoStatus.APPROVED -> R.string.photos_approved to StatusTone.APPROVED
            PhotoStatus.REJECTED -> R.string.photos_rejected to StatusTone.REJECTED
        }
    SportSpotStatusBadge(stringResource(label), tone)
}

private fun PhotoError.labelRes(): Int =
    when (this) {
        PhotoError.INVALID -> R.string.photos_invalid
        PhotoError.TOO_LARGE -> R.string.photos_too_large
        PhotoError.OFFLINE -> R.string.photos_offline
        PhotoError.UNAUTHORIZED -> R.string.photos_sign_in
        PhotoError.FORBIDDEN -> R.string.photos_forbidden
        PhotoError.NOT_FOUND -> R.string.photos_missing
        PhotoError.CONFLICT -> R.string.photos_conflict
        PhotoError.LIMIT -> R.string.photos_limit_reached
        PhotoError.RATE_LIMITED -> R.string.photos_rate_limited
        PhotoError.UNAVAILABLE -> R.string.photos_unavailable
    }
