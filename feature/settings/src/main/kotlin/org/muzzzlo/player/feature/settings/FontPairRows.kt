package org.muzzzlo.player.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.RadioOptionRow
import org.muzzzlo.player.core.designsystem.component.ValueRow
import org.muzzzlo.player.core.designsystem.theme.TypefacePair
import org.muzzzlo.player.core.designsystem.theme.bodyFamily
import org.muzzzlo.player.core.designsystem.theme.headingFamily
import org.muzzzlo.player.core.model.FontPair

/** The fonts of the design system for a [FontPair] of the settings; one to one (task 2.8.5). */
fun FontPair.typefaces(): TypefacePair =
    when (this) {
        FontPair.CLASSIC -> TypefacePair.CLASSIC
        FontPair.MODERN -> TypefacePair.MODERN
        FontPair.GROTESK -> TypefacePair.GROTESK
        FontPair.MONO -> TypefacePair.MONO
        FontPair.MONOCRAFT -> TypefacePair.MONOCRAFT
        FontPair.NEO -> TypefacePair.NEO
        FontPair.ELEGANT -> TypefacePair.ELEGANT
        FontPair.POSTER -> TypefacePair.POSTER
        FontPair.HEAVY -> TypefacePair.HEAVY
        FontPair.SOFT -> TypefacePair.SOFT
        FontPair.SYSTEM -> TypefacePair.SYSTEM
    }

/** "Fonts" of the "Interface" group (task 2.8.5): the row with the chosen font pair. */
@Composable
internal fun FontPairRow(
    pair: FontPair,
    onClick: () -> Unit,
) {
    ValueRow(
        text = stringResource(R.string.settings_fonts),
        onClick = onClick,
        value = stringResource(fontPairName(pair)),
    )
}

/** The choice of the font pair; each option is written in its own fonts (without a mockup, agent's version). */
@Composable
internal fun FontPairDialog(
    pair: FontPair,
    onChosen: (FontPair) -> Unit,
    onDismiss: () -> Unit,
) {
    MuzzzloDialog(stringResource(R.string.settings_fonts), onDismiss) {
        FontPair.entries.forEach { option ->
            FontPairOption(option, selected = option == pair, onClick = { onChosen(option) })
        }
    }
}

/** One option: the name of the pair in its heading font, the names of its fonts under it in its body font. */
@Composable
private fun FontPairOption(
    pair: FontPair,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val typefaces = pair.typefaces()
    RadioOptionRow(
        text = stringResource(fontPairName(pair)),
        selected = selected,
        onClick = onClick,
        secondary = stringResource(fontPairHint(pair)),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = typefaces.headingFamily),
        secondaryStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = typefaces.bodyFamily),
    )
}

private fun fontPairName(pair: FontPair): Int =
    when (pair) {
        FontPair.CLASSIC -> R.string.settings_fonts_classic
        FontPair.MODERN -> R.string.settings_fonts_modern
        FontPair.GROTESK -> R.string.settings_fonts_grotesk
        FontPair.MONO -> R.string.settings_fonts_mono
        FontPair.MONOCRAFT -> R.string.settings_fonts_monocraft
        FontPair.NEO -> R.string.settings_fonts_neo
        FontPair.ELEGANT -> R.string.settings_fonts_elegant
        FontPair.POSTER -> R.string.settings_fonts_poster
        FontPair.HEAVY -> R.string.settings_fonts_heavy
        FontPair.SOFT -> R.string.settings_fonts_soft
        FontPair.SYSTEM -> R.string.settings_fonts_system
    }

private fun fontPairHint(pair: FontPair): Int =
    when (pair) {
        FontPair.CLASSIC -> R.string.settings_fonts_classic_hint
        FontPair.MODERN -> R.string.settings_fonts_modern_hint
        FontPair.GROTESK -> R.string.settings_fonts_grotesk_hint
        FontPair.MONO -> R.string.settings_fonts_mono_hint
        FontPair.MONOCRAFT -> R.string.settings_fonts_monocraft_hint
        FontPair.NEO -> R.string.settings_fonts_neo_hint
        FontPair.ELEGANT -> R.string.settings_fonts_elegant_hint
        FontPair.POSTER -> R.string.settings_fonts_poster_hint
        FontPair.HEAVY -> R.string.settings_fonts_heavy_hint
        FontPair.SOFT -> R.string.settings_fonts_soft_hint
        FontPair.SYSTEM -> R.string.settings_fonts_system_hint
    }
