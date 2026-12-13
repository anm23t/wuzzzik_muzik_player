# Font licenses

The fonts in `../src/main/res/font` are all under the SIL Open Font License 1.1; the license of each is in this folder.
Which font belongs to which font pair is in `docs/decisions/017-font-pairs.md`.

| File | Font | Source | Changes |
|---|---|---|---|
| `playfair_display.ttf` | Playfair Display | google/fonts, `ofl/playfairdisplay` | none (variable, `wght`) |
| `literata.ttf` | Literata | google/fonts, `ofl/literata` | none (variable, `wght`) |
| `manrope.ttf` | Manrope | google/fonts, `ofl/manrope` | none (variable, `wght` 200–800) |
| `golos_text.ttf` | Golos Text | google/fonts, `ofl/golostext` | none (variable, `wght` 400–900) |
| `jetbrains_mono.ttf` | JetBrains Mono | google/fonts, `ofl/jetbrainsmono` | none (variable, `wght` 100–800) |
| `unbounded_bold.ttf` | Unbounded | google/fonts, `ofl/unbounded` | subset to Latin and Cyrillic, static instance `wght=700` |
| `monocraft.ttf` | Monocraft Regular | IdreesInc/Monocraft, release v4.2.1 | subset to Latin and Cyrillic |
| `monocraft_bold.ttf` | Monocraft Bold | IdreesInc/Monocraft, release v4.2.1 | subset to Latin and Cyrillic |
| `onest.ttf` | Onest | google/fonts, `ofl/onest` | none (variable, `wght` 100–900) |
| `cormorant_garamond_bold.ttf` | Cormorant Garamond | google/fonts, `ofl/cormorantgaramond` | static instance `wght=700`, subset to Latin and Cyrillic, default OpenType features plus figure styles |
| `oswald.ttf` | Oswald | google/fonts, `ofl/oswald` | none (variable, `wght` 200–700) |
| `dela_gothic_one.ttf` | Dela Gothic One | google/fonts, `ofl/delagothicone` | subset to Latin and Cyrillic (the Japanese glyphs dropped) |
| `comfortaa.ttf` | Comfortaa | google/fonts, `ofl/comfortaa` | none (variable, `wght` 300–700); it has the Reserved Font Name "Comfortaa", so it is kept unchanged |

None of the changed fonts has a Reserved Font Name, so the changed files keep their names (OFL, condition 3).
The subset was made with fonttools (`pyftsubset`, `fonttools varLib.instancer`) on the ranges
`U+0000-024F, U+0300-036F, U+0400-052F, U+1E00-1EFF, U+2000-206F, U+20A0-20CF, U+2100-218F, U+2190-21FF` and a few
signs (minus, infinity, comparison, bullet, replacement character); a glyph outside them is drawn by the system font.
