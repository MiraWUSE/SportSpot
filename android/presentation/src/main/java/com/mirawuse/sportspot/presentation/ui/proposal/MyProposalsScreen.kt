package com.mirawuse.sportspot.presentation.ui.proposal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mirawuse.sportspot.domain.model.photo.PhotoTarget
import com.mirawuse.sportspot.domain.model.proposal.ProposalStatus
import com.mirawuse.sportspot.domain.model.proposal.SpotProposal
import com.mirawuse.sportspot.domain.result.DomainResult
import com.mirawuse.sportspot.presentation.R
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButton
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButtonVariant
import com.mirawuse.sportspot.presentation.ui.components.SportSpotStatusBadge
import com.mirawuse.sportspot.presentation.ui.components.SpotSearchLoading
import com.mirawuse.sportspot.presentation.ui.components.StatusTone
import com.mirawuse.sportspot.presentation.ui.components.labelRes
import com.mirawuse.sportspot.presentation.ui.forms.ContentReadError
import com.mirawuse.sportspot.presentation.ui.forms.FormEmptyState
import com.mirawuse.sportspot.presentation.ui.forms.FormScreen
import com.mirawuse.sportspot.presentation.ui.photos.PhotoActionButton
import com.mirawuse.sportspot.presentation.ui.photos.PhotoEditor
import com.mirawuse.sportspot.presentation.ui.photos.PhotoErrorText
import com.mirawuse.sportspot.presentation.ui.photos.PhotoHistory
import com.mirawuse.sportspot.presentation.ui.photos.PhotosViewModel
import com.mirawuse.sportspot.presentation.ui.theme.SportSpotSpacing

@Composable
internal fun MyProposalsScreen(
    owner: String?,
    restoring: Boolean,
    state: DomainResult<List<SpotProposal>>?,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit,
    onRetry: () -> Unit,
    photos: PhotosViewModel,
) {
    var openPhotosFor by rememberSaveable(owner) { mutableStateOf<String?>(null) }
    FormScreen(stringResource(R.string.profile_my_proposals), onBack, maxContentWidth = 680.dp) {
        when {
            restoring -> SpotSearchLoading()
            owner == null -> {
                Text(stringResource(R.string.proposals_sign_in))
                SportSpotButton(stringResource(R.string.content_open_auth), onOpenAuth, Modifier.fillMaxWidth())
            }
            state == null -> SpotSearchLoading()
            state is DomainResult.Failure -> {
                ContentReadError(state.error, onRetry)
            }
            state is DomainResult.Success -> {
                SportSpotButton(
                    text = stringResource(R.string.content_refresh),
                    onClick = onRetry,
                    variant = SportSpotButtonVariant.SECONDARY,
                    icon = R.drawable.ic_action_refresh,
                )
                if (state.value.isEmpty()) {
                    FormEmptyState(R.string.proposals_empty, R.string.proposals_empty_description, R.drawable.ic_tab_map)
                }
                state.value.forEach { proposal ->
                    key(owner, proposal.id) {
                        ProposalListCard(proposal) {
                            if (openPhotosFor == proposal.id) {
                                val draft = photos.draftFor(owner)
                                val closeLabel = if (draft.attachments.isEmpty()) R.string.photos_hide_proposal else R.string.content_cancel
                                PhotoActionButton(closeLabel, enabled = !draft.busy) {
                                    photos.clearDraft(owner)
                                    openPhotosFor = null
                                }
                                val target = PhotoTarget.proposal(proposal.id)
                                if (proposal.status == ProposalStatus.REJECTED) {
                                    PhotoHistory(owner, target, photos)
                                    draft.error?.let { PhotoErrorText(it, draft.detail) }
                                } else {
                                    PhotoEditor(owner, target.type.limit, photos, target)
                                }
                            } else {
                                PhotoActionButton(
                                    R.string.photos_manage_proposal,
                                    enabled = openPhotosFor == null,
                                    icon = R.drawable.ic_photo_image,
                                ) { openPhotosFor = proposal.id }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProposalListCard(
    proposal: SpotProposal,
    photoHistory: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sport = stringResource(proposal.sportType.labelRes())
    val date = proposal.createdAt?.take(10)?.takeIf { it.isNotBlank() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier.padding(SportSpotSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.sm),
        ) {
            Text(proposal.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(
                if (date == null) sport else stringResource(R.string.proposals_sport_date, sport, date),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            ProposalStatusBadge(proposal.status)
            proposal.rejectReason?.takeIf { proposal.status == ProposalStatus.REJECTED && it.isNotBlank() }?.let {
                Text(stringResource(R.string.proposals_reason, it), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(color = colors.outline.copy(alpha = 0.3f))
            photoHistory()
        }
    }
}

@Composable
internal fun ProposalStatusBadge(status: ProposalStatus) {
    val (label, tone) =
        when (status) {
            ProposalStatus.PENDING -> R.string.proposals_pending to StatusTone.PENDING
            ProposalStatus.APPROVED -> R.string.proposals_approved to StatusTone.APPROVED
            ProposalStatus.REJECTED -> R.string.proposals_rejected to StatusTone.REJECTED
        }
    SportSpotStatusBadge(stringResource(label), tone)
}
