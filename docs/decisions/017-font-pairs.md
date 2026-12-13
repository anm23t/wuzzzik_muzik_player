# 017. Font pairs: ready pairs of a heading font and a body font

Status: accepted (owner, 2026-12-11), task 2.8.5. Extends key decision 13 of `CLAUDE.md`.

## Problem

The owner asked for a choice of fonts. The app has one type scale (`DESIGN.md`, section 2): headings in Playfair
Display, everything else in Literata. A free choice of the heading font and the body font apart gives many
combinations, and most of them do not go together.

## Options

| | Two separate choices | Ready pairs |
|---|---|---|
| Combinations to check on the screens | every heading font × every body font | one per pair |
| Settings | two rows | one row |
| A bad combination | possible | impossible |

## Decision

Ready pairs (the owner's decision). `FontPair` in `core:model` is the setting, `TypefacePair` in
`core:designsystem` is its one-to-one copy for the theme (the design system does not know `core:model`, as with
`InterfaceTheme` and `FrameStyle`); `FontPair.typefaces()` in `feature:settings` maps one onto the other.
`muzzzloTypography(pair)` builds the scale: sizes, line heights, weights and roles are the same for every pair, only
the families change.

| Pair | Headings | Body text | Files | In the APK, compressed |
|---|---|---|---|---|
| Classic (default) | Playfair Display | Literata | as before | as before |
| Modern | Manrope | Manrope | `manrope.ttf`, variable, 165 KB | 68 KB |
| Grotesk | Unbounded | Golos Text | `unbounded_bold.ttf` 293 KB, `golos_text.ttf` variable 180 KB | 138 + 94 KB |
| Mono | JetBrains Mono | JetBrains Mono | `jetbrains_mono.ttf`, variable, 187 KB | 91 KB |
| Monocraft | Monocraft | Monocraft | `monocraft.ttf` 108 KB, `monocraft_bold.ttf` 198 KB | 21 + 48 KB |
| Neo | Onest | Onest | `onest.ttf`, variable, 189 KB | 106 KB |
| Elegant | Cormorant Garamond | Literata | `cormorant_garamond_bold.ttf` 259 KB | 77 KB |
| Poster | Oswald | Onest | `oswald.ttf`, variable, 168 KB | 89 KB |
| Heavy | Dela Gothic One | Golos Text | `dela_gothic_one.ttf` 73 KB | 37 KB |
| Soft | Comfortaa | Comfortaa | `comfortaa.ttf`, variable, 197 KB | 97 KB |
| System | font of the phone | font of the phone | none | 0 |

Monocraft was added by the owner in the plan of the task. All fonts are under the SIL Open Font License 1.1 and have
Cyrillic; the licenses and the sources are in `core/designsystem/fonts`. The pairs add about 0.46 MB to the APK.

- Unbounded is 778 KB as a variable file, more than all the others together, mostly kerning with variations. The
  headings use only Bold, so the file is a static Bold instance subset to Latin and Cyrillic (293 KB).
- Monocraft has no variable file; Regular and Bold are kept, subset to Latin and Cyrillic. Light, Medium and
  SemiBold roles take the nearest of the two.
- Golos Text starts at weight 400, so the light roles (`bodyMedium`, `bodySmall`, `labelMedium`, `labelSmall`) are
  Regular in the Grotesk pair.
- The subset fonts keep their names: none of them has a Reserved Font Name. A glyph outside the subset (Greek,
  Japanese and so on in a track title) is drawn by the system font, as with the other fonts.
- The summary slides (`SummaryType`) and the names on generated covers (`NamedCover`) stay in Playfair Display and
  Literata whatever the pair: the slides follow the owner's mockups, and a cover is a picture, not the interface
  (assistant's decision).
- Neo, Elegant, Poster, Heavy and Soft were added on 2026-12-14 (owner's request, five more free fonts, about
  0.4 MB more in the APK). Cormorant Garamond is used only for headings, so it is a static Bold instance subset to
  Latin and Cyrillic (1.2 MB → 259 KB), as Unbounded. Dela Gothic One has a single very heavy cut, declared Bold so
  it is not made bolder; its Japanese glyphs are dropped (2.5 MB → 73 KB). Comfortaa has a Reserved Font Name and is
  kept unchanged. The new pairs reuse Literata, Golos Text and Onest as body fonts.
- The setting is in DataStore (`font_pair`) and in the backup (`fontPair`); an unknown value reads as Classic.
- The row "Fonts" is in the "Interface" group under "Theme"; in its dialog each pair is written in its own fonts:
  the name in the heading font, the names of the fonts under it in the body font (without a mockup, agent's version).
