package com.mirawuse.sportspot.presentation.ui.moderation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mirawuse.sportspot.domain.model.auth.AuthState
import com.mirawuse.sportspot.domain.model.proposal.SpotProposal
import com.mirawuse.sportspot.domain.policy.AuthorizationPolicy
import com.mirawuse.sportspot.domain.result.DomainError
import com.mirawuse.sportspot.domain.result.DomainResult
import com.mirawuse.sportspot.domain.validation.FormValidation
import com.mirawuse.sportspot.presentation.R
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButton
import com.mirawuse.sportspot.presentation.ui.components.SportSpotButtonVariant
import com.mirawuse.sportspot.presentation.ui.components.SpotSearchLoading
import com.mirawuse.sportspot.presentation.ui.components.labelRes
import com.mirawuse.sportspot.presentation.ui.details.lightingLabelRes
import com.mirawuse.sportspot.presentation.ui.forms.ContentMutationError
import com.mirawuse.sportspot.presentation.ui.forms.ContentReadError
import com.mirawuse.sportspot.presentation.ui.forms.FormCard
import com.mirawuse.sportspot.presentation.ui.forms.FormEmptyState
import com.mirawuse.sportspot.presentation.ui.forms.FormField
import com.mirawuse.sportspot.presentation.ui.forms.FormScreen
import com.mirawuse.sportspot.presentation.ui.forms.networkRetryReady
import com.mirawuse.sportspot.presentation.ui.proposal.ProposalStatusBadge
import com.mirawuse.sportspot.presentation.ui.theme.SportSpotSpacing

@Composable
internal fun ModerationScreen(
    auth: AuthState,
    restoring: Boolean,
    pending: DomainResult<List<SpotProposal>>?,
    busy: Boolean,
    actionError: DomainError?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String, String) -> Unit,
    photoCount: Int? = null,
    photoQueue: @Composable () -> Unit,
    proposalPhotos: @Composable (SpotProposal) -> Unit = {},
) {
    val canModerate = AuthorizationPolicy.moderatorError(auth) == null
    val account = (auth as? AuthState.Authenticated)?.profile?.id?.takeIf { canModerate }
    var photosSelected by key(account) { rememberSaveable { mutableStateOf(false) } }
    val tabs = key(account) { rememberSaveableStateHolder() }
    FormScreen(stringResource(R.string.moderation_title), onBack, scrollable = false) {
        val contentWidth = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 680.dp).fillMaxWidth()
        if (restoring || !canModerate) {
            Column(contentWidth.verticalScroll(rememberScrollState()).padding(SportSpotSpacing.lg)) {
                if (restoring) {
                    SpotSearchLoading()
                } else {
                    FormCard(stringResource(R.string.moderation_access)) { Text(stringResource(R.string.moderation_role_required)) }
                }
            }
        } else {
            key(account) {
                PrimaryTabRow(
                    selectedTabIndex = if (photosSelected) 1 else 0,
                    modifier = contentWidth.padding(horizontal = SportSpotSpacing.md),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    val proposalCount = (pending as? DomainResult.Success)?.value?.size
                    ModerationTab(R.string.moderation_tab_spots, proposalCount, !photosSelected) { photosSelected = false }
                    ModerationTab(R.string.moderation_tab_photos, photoCount, photosSelected) { photosSelected = true }
                }
                tabs.SaveableStateProvider(photosSelected) {
                    Column(
                        contentWidth.verticalScroll(rememberScrollState()).padding(SportSpotSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.md),
                    ) {
                        if (photosSelected) {
                            photoQueue()
                        } else {
                            ModerationHeading(title = stringResource(R.string.moderation_queue)) {
                                if (pending !is DomainResult.Failure) {
                                    SportSpotButton(
                                        text = stringResource(R.string.content_refresh),
                                        onClick = onRetry,
                                        variant = SportSpotButtonVariant.SECONDARY,
                                        icon = R.drawable.ic_action_refresh,
                                        enabled = !busy && pending is DomainResult.Success && networkRetryReady(actionError),
                                    )
                                }
                            }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            actionError?.let { ContentMutationError(it) }
                            when (pending) {
                                null -> SpotSearchLoading()
                                is DomainResult.Failure -> ContentReadError(pending.error, onRetry)
                                is DomainResult.Success -> {
                                    if (pending.value.isEmpty() && !busy && actionError == null) {
                                        FormEmptyState(
                                            R.string.moderation_queue_empty,
                                            R.string.moderation_queue_empty_description,
                                            R.drawable.ic_tab_map,
                                        )
                                    }
                                    val enabled = !busy && networkRetryReady(actionError)
                                    pending.value.forEach { proposal ->
                                        key(proposal.id) { ModerationProposal(proposal, enabled, onApprove, onReject, proposalPhotos) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModerationTab(
    label: Int,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        selectedContentColor = MaterialTheme.colorScheme.onSurface,
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(vertical = SportSpotSpacing.xs, horizontal = SportSpotSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            count?.let { Text(stringResource(R.string.moderation_pending_count, it), style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
private fun ModerationProposal(
    proposal: SpotProposal,
    enabled: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String, String) -> Unit,
    photoAttachments: @Composable (SpotProposal) -> Unit,
) {
    var rejectionOpen by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val reasonError = FormValidation.required(reason)
    val reasonTooLong = reason.trim().length > 1000

    FormCard(proposal.name) {
        ProposalStatusBadge(proposal.status)
        Column(verticalArrangement = Arrangement.spacedBy(SportSpotSpacing.sm)) {
            ModerationField(stringResource(R.string.moderation_sport_label), stringResource(proposal.sportType.labelRes()))
            ModerationField(
                stringResource(R.string.moderation_coordinates_label),
                stringResource(R.string.moderation_coordinate_values, proposal.location.latitude, proposal.location.longitude),
            )
            ModerationField(
                stringResource(R.string.moderation_address_label),
                proposal.address?.takeIf { it.isNotBlank() } ?: stringResource(R.string.spot_unknown_address),
            )
            proposal.description?.let { ModerationField(stringResource(R.string.moderation_description_label), it) }
            proposal.surface?.let { ModerationField(stringResource(R.string.moderation_surface_label), it) }
            proposal.equipment?.let { ModerationField(stringResource(R.string.moderation_equipment_label), it) }
            proposal.lighting?.let {
                ModerationField(stringResource(R.string.moderation_lighting_label), stringResource(lightingLabelRes(it)))
            }
        }
        photoAttachments(proposal)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        ModerationDecisionButtons(
            enabled = enabled,
            onApprove = { onApprove(proposal.id) },
            onReject = { rejectionOpen = !rejectionOpen },
        )
        if (rejectionOpen) {
            FormField(
                label = stringResource(R.string.moderation_reason),
                value = reason,
                onValueChange = { reason = it },
                error = if (attempted) reasonError else null,
                singleLine = false,
                enabled = enabled,
            )
            if (attempted && reasonTooLong) {
                Text(stringResource(R.string.moderation_reason_length), color = MaterialTheme.colorScheme.error)
            }
            SportSpotButton(
                text = stringResource(R.string.moderation_confirm_rejection),
                onClick = {
                    attempted = true
                    if (reasonError == null && !reasonTooLong) onReject(proposal.id, reason)
                },
                modifier = Modifier.fillMaxWidth(),
                variant = SportSpotButtonVariant.DANGER,
                enabled = enabled,
            )
        }
    }
}
