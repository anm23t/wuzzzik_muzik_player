package org.muzzzlo.player.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.muzzzlo.player.core.designsystem.R

/**
 * The fonts of the interface (task 2.8.5): a heading font and a body font chosen together. The settings value
 * `FontPair` of `core:model` maps one to one onto it, as `InterfaceTheme` onto [FrameStyle]; the design system does
 * not know `core:model`. The fonts and the reasons are in `docs/decisions/017-font-pairs.md`.
 */
enum class TypefacePair {
    /** Playfair Display and Literata, the fonts of the mockup; the default. */
    CLASSIC,

    /** Manrope for both. */
    MODERN,

    /** Unbounded and Golos Text. */
    GROTESK,

    /** JetBrains Mono for both. */
    MONO,

    /** Monocraft for both, a pixel font. */
    MONOCRAFT,

    /** Onest for both, a plain grotesque. */
    NEO,

    /** Cormorant Garamond and Literata, a book serif. */
    ELEGANT,

    /** Oswald and Onest, condensed headings as on a poster. */
    POSTER,

    /** Dela Gothic One and Golos Text, heavy headings. */
    HEAVY,

    /** Comfortaa for both, a rounded font. */
    SOFT,

    /** The font of the phone. */
    SYSTEM,
}

/** Variable fonts from google/fonts: one file per family, the weight is set through the `wght` axis. */
@OptIn(ExperimentalTextApi::class)
private fun variableFont(
    resId: Int,
    weight: FontWeight,
) = Font(
    resId = resId,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Headings of [TypefacePair.CLASSIC] (DESIGN.md, section 2, "Типографика"), the summary slides and named covers. */
val PlayfairDisplay =
    FontFamily(
        variableFont(R.font.playfair_display, FontWeight.Normal),
        variableFont(R.font.playfair_display, FontWeight.SemiBold),
        variableFont(R.font.playfair_display, FontWeight.Bold),
    )

/** Body text of [TypefacePair.CLASSIC], replaces Manuale of the mockup. */
val Literata =
    FontFamily(
        variableFont(R.font.literata, FontWeight.Light),
        variableFont(R.font.literata, FontWeight.Normal),
        variableFont(R.font.literata, FontWeight.Medium),
        variableFont(R.font.literata, FontWeight.SemiBold),
        variableFont(R.font.literata, FontWeight.Bold),
    )

/** Headings of [TypefacePair.MODERN] and its body text: one variable file, `wght` 200 to 800. */
private val Manrope =
    FontFamily(
        variableFont(R.font.manrope, FontWeight.Light),
        variableFont(R.font.manrope, FontWeight.Normal),
        variableFont(R.font.manrope, FontWeight.Medium),
        variableFont(R.font.manrope, FontWeight.SemiBold),
        variableFont(R.font.manrope, FontWeight.Bold),
    )

/**
 * Headings of [TypefacePair.GROTESK]: a static Bold cut, the only weight the headings use
 * (`core/designsystem/fonts/README.md`).
 */
private val Unbounded = FontFamily(Font(R.font.unbounded_bold, FontWeight.Bold))

/** Body text of [TypefacePair.GROTESK]. The file starts at `wght` 400, so the light roles are drawn Regular. */
private val GolosText =
    FontFamily(
        variableFont(R.font.golos_text, FontWeight.Normal),
        variableFont(R.font.golos_text, FontWeight.Medium),
        variableFont(R.font.golos_text, FontWeight.SemiBold),
        variableFont(R.font.golos_text, FontWeight.Bold),
    )

/** Headings and body text of [TypefacePair.MONO]: one variable file, `wght` 100 to 800. */
private val JetBrainsMono =
    FontFamily(
        variableFont(R.font.jetbrains_mono, FontWeight.Light),
        variableFont(R.font.jetbrains_mono, FontWeight.Normal),
        variableFont(R.font.jetbrains_mono, FontWeight.Medium),
        variableFont(R.font.jetbrains_mono, FontWeight.SemiBold),
        variableFont(R.font.jetbrains_mono, FontWeight.Bold),
    )

/** Headings and body text of [TypefacePair.MONOCRAFT]: a pixel font in two static cuts, Regular and Bold. */
private val Monocraft =
    FontFamily(
        Font(R.font.monocraft, FontWeight.Normal),
        Font(R.font.monocraft_bold, FontWeight.Bold),
    )

/** Headings and body text of [TypefacePair.NEO], body text of [TypefacePair.POSTER]: `wght` 100 to 900. */
private val Onest =
    FontFamily(
        variableFont(R.font.onest, FontWeight.Light),
        variableFont(R.font.onest, FontWeight.Normal),
        variableFont(R.font.onest, FontWeight.Medium),
        variableFont(R.font.onest, FontWeight.SemiBold),
        variableFont(R.font.onest, FontWeight.Bold),
    )

/** Headings of [TypefacePair.ELEGANT]: a static Bold cut subset to Latin and Cyrillic, as Unbounded. */
private val CormorantGaramond = FontFamily(Font(R.font.cormorant_garamond_bold, FontWeight.Bold))

/** Headings of [TypefacePair.POSTER]: `wght` 200 to 700, the headings take Bold. */
private val Oswald = FontFamily(variableFont(R.font.oswald, FontWeight.Bold))

/**
 * Headings of [TypefacePair.HEAVY]. The font has one very heavy cut; it is declared Bold, the weight of the
 * headings, so it is not made bolder still.
 */
private val DelaGothicOne = FontFamily(Font(R.font.dela_gothic_one, FontWeight.Bold))

/** Headings and body text of [TypefacePair.SOFT]: `wght` 300 to 700. */
private val Comfortaa =
    FontFamily(
        variableFont(R.font.comfortaa, FontWeight.Light),
        variableFont(R.font.comfortaa, FontWeight.Normal),
        variableFont(R.font.comfortaa, FontWeight.Medium),
        variableFont(R.font.comfortaa, FontWeight.SemiBold),
        variableFont(R.font.comfortaa, FontWeight.Bold),
    )

/** The heading font of the pair: the roles from `displaySmall` to `titleLarge`. */
val TypefacePair.headingFamily: FontFamily
    get() =
        when (this) {
            TypefacePair.CLASSIC -> PlayfairDisplay
            TypefacePair.MODERN -> Manrope
            TypefacePair.GROTESK -> Unbounded
            TypefacePair.MONO -> JetBrainsMono
            TypefacePair.MONOCRAFT -> Monocraft
            TypefacePair.NEO -> Onest
            TypefacePair.ELEGANT -> CormorantGaramond
            TypefacePair.POSTER -> Oswald
            TypefacePair.HEAVY -> DelaGothicOne
            TypefacePair.SOFT -> Comfortaa
            TypefacePair.SYSTEM -> FontFamily.Default
        }

/** The body font of the pair: every role from `titleMedium` down. */
val TypefacePair.bodyFamily: FontFamily
    get() =
        when (this) {
            TypefacePair.CLASSIC -> Literata
            TypefacePair.MODERN -> Manrope
            TypefacePair.GROTESK -> GolosText
            TypefacePair.MONO -> JetBrainsMono
            TypefacePair.MONOCRAFT -> Monocraft
            TypefacePair.NEO -> Onest
            TypefacePair.ELEGANT -> Literata
            TypefacePair.POSTER -> Onest
            TypefacePair.HEAVY -> GolosText
            TypefacePair.SOFT -> Comfortaa
            TypefacePair.SYSTEM -> FontFamily.Default
        }

private fun style(
    family: FontFamily,
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
) = TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)

/**
 * The single type scale of the app, drawn in the fonts of [pair] (task 2.8.5). Sizes, line heights, weights and
 * roles are the same for every pair; the table with the roles is in DESIGN.md, section 2.
 * A highlighted row (current track, selected option) uses the same style with [FontWeight.SemiBold].
 */
fun muzzzloTypography(pair: TypefacePair): Typography {
    val heading = pair.headingFamily
    val body = pair.bodyFamily
    return Typography(
        displaySmall = style(heading, FontWeight.Bold, size = 40, lineHeight = 48),
        headlineLarge = style(heading, FontWeight.Bold, size = 32, lineHeight = 40),
        headlineMedium = style(heading, FontWeight.Bold, size = 28, lineHeight = 36),
        headlineSmall = style(heading, FontWeight.Bold, size = 26, lineHeight = 32),
        titleLarge = style(heading, FontWeight.Bold, size = 22, lineHeight = 28),
        titleMedium = style(body, FontWeight.Bold, size = 20, lineHeight = 26),
        titleSmall = style(body, FontWeight.Normal, size = 18, lineHeight = 24),
        bodyLarge = style(body, FontWeight.Normal, size = 17, lineHeight = 24),
        bodyMedium = style(body, FontWeight.Light, size = 14, lineHeight = 20),
        bodySmall = style(body, FontWeight.Light, size = 13, lineHeight = 18),
        labelLarge = style(body, FontWeight.SemiBold, size = 14, lineHeight = 20),
        labelMedium = style(body, FontWeight.Light, size = 14, lineHeight = 20),
        labelSmall = style(body, FontWeight.Light, size = 13, lineHeight = 18),
    )
}

/**
 * The large sizes of the summary slides only (task 2.6.11, the owner's mockups). They stay in Playfair Display and
 * Literata whatever the font pair is (task 2.8.5): the slides are drawn by the owner's mockups.
 */
object SummaryType {
    /** The name of the period on the cover; lining figures, so the digits of a year are all one height. */
    val Hero = style(PlayfairDisplay, FontWeight.Bold, size = 120, lineHeight = 136).copy(fontFeatureSettings = "lnum")

    /** The heading of a year slide that says something about the listener, and the name of the loudest month. */
    val Title = style(PlayfairDisplay, FontWeight.Bold, size = 52, lineHeight = 62)

    /** A big number of a slide: the figures of the cover, the days of a streak. */
    val Figure = style(PlayfairDisplay, FontWeight.Bold, size = 64, lineHeight = 76)

    /** The words under such a number. */
    val Caption = style(Literata, FontWeight.Normal, size = 26, lineHeight = 34)

    /** The words of the streak slide, which has room for larger ones. */
    val Lead = style(Literata, FontWeight.Normal, size = 32, lineHeight = 40)
}
