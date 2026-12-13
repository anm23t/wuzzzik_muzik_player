package org.muzzzlo.player.feature.tageditor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.ChoiceChip
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.StepperRow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.LyricSide
import org.muzzzlo.player.core.model.LyricsTarget
import org.muzzzlo.player.core.model.SyncDraft
import org.muzzzlo.player.core.model.SyncLine
import org.muzzzlo.player.core.model.lineAt
import org.muzzzlo.player.core.model.lyricSides
import org.muzzzlo.player.core.designsystem.R as DesignR

/** Lines not being marked are dimmed this much, as in the player. */
private const val DIMMED_ALPHA = 0.45f

/**
 * Manual sync of the lyrics of a track (task 2.7.7, no mockup, DESIGN.md, section 7): the lines with their times,
 * the selected line in the accent; under them the moves of the selected line and of all lines, the time with
 * rewind, play and undo, and the big "Tap" that marks the selected line. "Preview" shows the lyrics lit line by line
 * as the player plays them. "Save" writes after a confirmation; leaving with unsaved marks asks first.
 */
@Composable
fun LyricsSyncScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LyricsSyncViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }
    BackHandler(onBack = viewModel::onBack)
    PermissionPrompt(state.permissionRequest, viewModel::onPermissionResult)
    ScreenFrame(modifier, spacing = MuzzzloDimens.ContentGap) {
        SyncHeader(state, viewModel)
        val draft = state.draft
        when {
            state.noLyrics -> Note(stringResource(R.string.sync_no_lyrics))
            draft == null -> Spacer(Modifier.weight(1f))
            state.preview -> PreviewLines(draft, state, viewModel::onSeek, Modifier.weight(1f))
            else -> SyncLines(draft, viewModel::onSelect, Modifier.weight(1f))
        }
        if (draft != null) SyncControls(draft, state, viewModel)
    }
    SyncDialogs(state, viewModel)
}

@Composable
private fun SyncHeader(
    state: LyricsSyncState,
    viewModel: LyricsSyncViewModel,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = DesignR.drawable.ic_chevron_left,
            contentDescription = stringResource(R.string.sync_back),
            onClick = viewModel::onBack,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.sync_title),
                style = MaterialTheme.typography.titleLarge,
                color = MuzzzloColors.TextPrimary,
                maxLines = 1,
            )
            Text(
                text = state.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PillButton(stringResource(R.string.sync_save), onClick = viewModel::onSave, enabled = state.canSave)
    }
}

@Composable
private fun ColumnScope.Note(text: String) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MuzzzloColors.TextSecondary)
    }
}

/** The lines with their times; a tap selects a line for marking it again or moving it. */
@Composable
private fun SyncLines(
    draft: SyncDraft,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(draft.selected) { listState.animateScrollToItem((draft.selected - 1).coerceAtLeast(0)) }
    val wrong = draft.outOfOrder
    LazyColumn(modifier.fillMaxWidth(), state = listState) {
        itemsIndexed(draft.lines) { index, line ->
            SyncLineRow(line, selected = index == draft.selected, outOfOrder = index in wrong) { onSelect(index) }
        }
    }
}

@Composable
private fun SyncLineRow(
    line: SyncLine,
    selected: Boolean,
    outOfOrder: Boolean,
    onClick: () -> Unit,
) {
    val accent = MuzzzloTheme.accent.accent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MuzzzloDimens.RowShape)
            .background(if (selected) MuzzzloColors.SurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = MuzzzloDimens.RowPadding, vertical = MuzzzloDimens.SmallGap),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
    ) {
        Text(
            text = line.timeMs?.let(::syncTime) ?: stringResource(R.string.sync_no_time),
            style = MaterialTheme.typography.labelLarge,
            color = if (outOfOrder || selected) accent else MuzzzloColors.TextSecondary,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = line.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) accent else MuzzzloColors.TextPrimary,
            )
            if (outOfOrder) {
                Text(
                    stringResource(R.string.sync_out_of_order),
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                )
            }
        }
    }
}

/** The marked lines lit as the player reaches them, on the side of their voice; a tap plays from a line. */
@Composable
private fun PreviewLines(
    draft: SyncDraft,
    state: LyricsSyncState,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
) {
    val all = draft.toLyrics(null)
    val lyrics = all.copy(lines = all.lines.filterIndexed { index, _ -> draft.lines[index].timeMs != null })
    if (lyrics.lines.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.sync_preview_empty), color = MuzzzloColors.TextSecondary)
        }
        return
    }
    val current = lyrics.lineAt(state.playback.positionMs)
    val sides = lyricSides(lyrics.lines)
    val listState = rememberLazyListState()
    LaunchedEffect(current) { listState.animateScrollToItem((current - 1).coerceAtLeast(0)) }
    LazyColumn(modifier.fillMaxWidth(), state = listState) {
        itemsIndexed(lyrics.lines) { index, line ->
            val align =
                when (sides[index]) {
                    LyricSide.START -> TextAlign.Start
                    LyricSide.CENTER -> TextAlign.Center
                    LyricSide.END -> TextAlign.End
                }
            Text(
                text = line.text,
                modifier =
                    Modifier.fillMaxWidth().clickable {
                        onSeek(
                            line.timeMs,
                        )
                    }.padding(vertical = MuzzzloDimens.SmallGap),
                style = MaterialTheme.typography.titleLarge,
                color =
                    if (index == current) {
                        MuzzzloColors.TextPrimary
                    } else {
                        MuzzzloColors.TextSecondary.copy(
                            DIMMED_ALPHA,
                        )
                    },
                textAlign = align,
            )
        }
    }
}

@Composable
private fun SyncControls(
    draft: SyncDraft,
    state: LyricsSyncState,
    viewModel: LyricsSyncViewModel,
) {
    val step = SyncDraft.NUDGE_MS
    val selectedTime = draft.lines.getOrNull(draft.selected)?.timeMs
    StepperRow(
        value =
            stringResource(
                R.string.sync_line,
                selectedTime?.let(::syncTime) ?: stringResource(R.string.sync_no_time),
            ),
        onDecrease = { viewModel.onNudge(allLines = false, -step) },
        onIncrease = { viewModel.onNudge(allLines = false, step) },
        decreaseDescription = stringResource(R.string.sync_earlier),
        increaseDescription = stringResource(R.string.sync_later),
        canDecrease = selectedTime != null,
        canIncrease = selectedTime != null,
    )
    StepperRow(
        value = stringResource(R.string.sync_all),
        onDecrease = { viewModel.onNudge(allLines = true, -step) },
        onIncrease = { viewModel.onNudge(allLines = true, step) },
        decreaseDescription = stringResource(R.string.sync_all_earlier),
        increaseDescription = stringResource(R.string.sync_all_later),
    )
    if (!state.playingThisTrack) {
        Text(
            stringResource(R.string.sync_other_track),
            style = MaterialTheme.typography.bodySmall,
            color = MuzzzloColors.TextSecondary,
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = syncTime(state.playback.positionMs),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloColors.TextPrimary,
        )
        ChoiceChip(stringResource(R.string.sync_preview), state.preview, viewModel::onTogglePreview)
        RoundIconButton(
            icon = DesignR.drawable.ic_rotate_ccw,
            contentDescription = stringResource(R.string.sync_undo),
            onClick = viewModel::onUndo,
            enabled = draft.canUndo,
        )
    }
    SyncTransport(state, viewModel)
    PillButton(
        text = stringResource(R.string.sync_tap),
        onClick = viewModel::onTap,
        wide = true,
        enabled = state.playingThisTrack && !state.preview,
    )
}

@Composable
private fun SyncDialogs(
    state: LyricsSyncState,
    viewModel: LyricsSyncViewModel,
) {
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) viewModel.onDismissDialog() else viewModel.onFolderChosen(uri.toString())
        }
    when (val dialog = state.dialog) {
        null -> Unit
        SyncDialog.ConfirmSave ->
            MuzzzloDialog(stringResource(R.string.sync_confirm_title), viewModel::onDismissDialog) {
                DialogNote(targetText(state.target))
                PillButton(stringResource(R.string.sync_save), onClick = viewModel::onConfirmSave, wide = true)
            }
        SyncDialog.Discard -> DiscardDialog(onDiscard = viewModel::onDiscard, onDismiss = viewModel::onDismissDialog)
        SyncDialog.NeedsFolder ->
            MuzzzloDialog(stringResource(R.string.sync_folder_title), viewModel::onDismissDialog) {
                DialogNote(stringResource(R.string.sync_folder_text))
                PillButton(
                    stringResource(R.string.sync_folder_choose),
                    onClick = { folderPicker.launch(null) },
                    wide = true,
                )
            }
        SyncDialog.PermissionDenied -> ProblemDialog(WriteProblem.PermissionDenied, viewModel::onDismissDialog)
        is SyncDialog.Failed -> {
            val result = dialog.tagResult
            if (result != null) {
                ProblemDialog(WriteProblem.Failed(result), viewModel::onDismissDialog)
            } else {
                MuzzzloDialog(stringResource(R.string.tag_editor_problem_title), viewModel::onDismissDialog) {
                    DialogNote(stringResource(R.string.sync_file_failed))
                    PillButton(
                        stringResource(R.string.tag_editor_ok),
                        onClick = viewModel::onDismissDialog,
                        wide = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MuzzzloColors.TextSecondary)
}

@Composable
private fun targetText(target: LyricsTarget?): String =
    when (target) {
        is LyricsTarget.File -> stringResource(R.string.sync_confirm_file, ".${target.type.extension}")
        else -> stringResource(R.string.sync_confirm_tag)
    }
