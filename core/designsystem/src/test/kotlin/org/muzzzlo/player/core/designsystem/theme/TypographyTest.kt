package org.muzzzlo.player.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class TypographyTest {
    private fun Typography.headingRoles() =
        listOf(
            displaySmall,
            headlineLarge,
            headlineMedium,
            headlineSmall,
            titleLarge,
        )

    private fun Typography.bodyRoles() =
        listOf(titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall)

    private fun Typography.allRoles() = headingRoles() + bodyRoles()

    private fun TextStyle.withoutFamily() = copy(fontFamily = null)

    @ParameterizedTest
    @EnumSource(TypefacePair::class)
    fun `the heading roles take the heading font and the rest the body font`(pair: TypefacePair) {
        val typography = muzzzloTypography(pair)

        typography.headingRoles().forEach { assertEquals(pair.headingFamily, it.fontFamily) }
        typography.bodyRoles().forEach { assertEquals(pair.bodyFamily, it.fontFamily) }
    }

    @ParameterizedTest
    @EnumSource(TypefacePair::class)
    fun `sizes, line heights and weights are those of the classic pair`(pair: TypefacePair) {
        val classic = muzzzloTypography(TypefacePair.CLASSIC).allRoles().map { it.withoutFamily() }

        assertEquals(classic, muzzzloTypography(pair).allRoles().map { it.withoutFamily() })
    }

    @Test
    fun `the classic pair is the font pair of the mockup`() {
        assertEquals(PlayfairDisplay, TypefacePair.CLASSIC.headingFamily)
        assertEquals(Literata, TypefacePair.CLASSIC.bodyFamily)
    }

    @Test
    fun `the system pair uses the font of the phone for both`() {
        assertEquals(FontFamily.Default, TypefacePair.SYSTEM.headingFamily)
        assertEquals(FontFamily.Default, TypefacePair.SYSTEM.bodyFamily)
    }

    @Test
    fun `every pair looks different`() {
        val looks = TypefacePair.entries.map { it.headingFamily to it.bodyFamily }

        assertEquals(looks.size, looks.toSet().size)
    }

    @Test
    fun `the pairs of version 2_10 reuse the body fonts already in the app`() {
        assertEquals(Literata, TypefacePair.ELEGANT.bodyFamily)
        assertEquals(TypefacePair.GROTESK.bodyFamily, TypefacePair.HEAVY.bodyFamily)
        assertEquals(TypefacePair.NEO.bodyFamily, TypefacePair.POSTER.bodyFamily)
    }

    @Test
    fun `the summary slides stay in Playfair Display and Literata`() {
        listOf(SummaryType.Hero, SummaryType.Title, SummaryType.Figure).forEach {
            assertEquals(PlayfairDisplay, it.fontFamily)
        }
        listOf(SummaryType.Caption, SummaryType.Lead).forEach { assertEquals(Literata, it.fontFamily) }
        assertNotEquals(TypefacePair.GROTESK.headingFamily, SummaryType.Title.fontFamily)
    }
}
