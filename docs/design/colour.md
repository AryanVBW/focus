# Colour: why Sage is the default

The goal for Focus is a screen that feels calm and stable and never pulls at the eye.

## What the research supports

- **Saturation and brightness move arousal more reliably than hue.** In
  [Wilms & Oberfeld (2018)](https://link.springer.com/article/10.1007/s00426-017-0880-8),
  62 people viewed colours while rating their mood, with skin and heart measures: saturated and
  bright colours raised arousal, and arousal rose from blue and green to red.
  [Valdez & Mehrabian (1994)](https://pubmed.ncbi.nlm.nih.gov/7996122/) also found saturation
  and brightness had strong, consistent effects.
- **Hue evidence is weaker and mixed.** A review of 132 studies and 42,266 people
  ([Jonauskaite & Mohr, 2025](https://link.springer.com/article/10.3758/s13423-024-02615-z))
  found blue, green and blue-green associated with positive, low-arousal feelings, and purple
  with "empowering" ones. Valdez & Mehrabian, however, rated green among the more arousing hues.
- **Most of this is association, not measured effect.** The review notes it is still unclear
  whether these links change how people actually feel while using something.

So the lever we lean on is **low saturation**, with hue as a gentle second choice.

## The palettes

| Theme | Accent | Neutrals | Why |
|---|---|---|---|
| **Sage** (default) | muted green | warm olive-grey | Low saturation, a low-arousal hue family, and warm neutrals so it does not feel cold. Soft buttons with dark text and a barely visible glow. |
| **K-pop** | the original violet | cool grey | Purple reads as more energetic ("empowering" in the review). Kept for those who like it. |
| **Sand** | warm tan | warm brown-grey | A soft warm option for evenings. No claim about sleep. |
| **Crimson** | matte deep red | charcoal with a trace of red | Added on request. Red is the more arousing end of the scale, so it is never the default; the gloss and the gradient are taken out to keep it calm. |

All four use close lightness steps, so text is equally readable;
`PaletteContrastTest` checks WCAG contrast for each one.
