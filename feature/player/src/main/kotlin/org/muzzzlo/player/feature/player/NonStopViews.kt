package org.muzzzlo.player.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The badges under the cover: the running sleep timer and the cross of a track non-stop added; an empty gap of the
 * same rhythm when there is neither.
 */
@Composable
internal fun ColumnScope.CoverBadges(
    sleepTimer: SleepTimerUi?,
    isNonStop: Boolean,
    onSleepTimer: () -> Unit,
    onDontSuggest: () -> Unit,
) {
    if (sleepTimer == null && !isNonStop) {
        Spacer(Modifier.height(MuzzzloDimens.RowGap))
        return
    }
    Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (sleepTimer != null) SleepTimerBadge(sleepTimer, onClick = onSleepTimer)
        if (isNonStop) NonStopBadge(onDontSuggest)
    }
}

/**
 * The sign of a track non-stop added, under the cover next to the sleep timer badge (task 2.9.6, no mockup, the
 * same look as [SleepTimerBadge]): "Non-stop" and a cross in the accent. A tap keeps the track out of non-stop and
 * moves on.
 */
@Composable
internal fun NonStopBadge(
    onDontSuggest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MuzzzloTheme.accent.accent
    val label = stringResource(R.string.non_stop_dont_suggest)
    Row(
        modifier
            .clip(MuzzzloDimens.RowShape)
            .clickable(onClickLabel = label, onClick = onDontSuggest)
            .padding(horizontal = MuzzzloDimens.RowPadding, vertical = MuzzzloDimens.TinyGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap),
    ) {
        Text(text = stringResource(R.string.queue_non_stop), style = MaterialTheme.typography.bodySmall, color = accent)
        Icon(
            painter = painterResource(DesignR.drawable.ic_close),
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(MuzzzloDimens.SmallIcon),
        )
    }
}
