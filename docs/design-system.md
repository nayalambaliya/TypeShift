# TypeShift Design System v2 — "Lens"

Single source of truth for values: [`shared/tokens.json`](../shared/tokens.json) → `python3 scripts/gen_shared.py` →
`macos/TypeShift/Generated/Tokens.swift` and `android/.../generated/Tokens.kt`.
This document explains *how* to use those values. Components never hard-code colors, spacing, radii, shadows or timings.

---

## 1. Principles (from Apple's Liquid Glass research)

| What makes Liquid Glass different | What we do |
|---|---|
| **Lensing, not scattering.** Glass bends and concentrates light from behind; older "frosted" materials only blur it. | Lensing roles refract the backdrop near their edges (macOS: system `glassEffect`; Android 13+: our AGSL shader). Blur alone is the *fallback*, not the effect. |
| **Glass is a layer, not a style.** It belongs to the navigation/control layer floating above content. No glass on content, no glass on glass. | Only `navigation`, `floating`, `modal`, `elevated`, `primary` lens. Content uses `subtle` (opaque-ish surface) or nothing. Never nest lensing roles. |
| **Adaptive.** Tint and contrast shift with what's behind. | Each role has separate light/dark tint opacity; the macOS system material adapts automatically. Android uses fixed per-theme tints (backdrop-luminance adaptation is not implemented yet). |
| **Thickness scales with size.** Bigger glass reads thicker. | Larger roles (`modal`, `navigation`) have more blur + tint, less refraction; small `floating` controls refract most. |
| **Specular light + motion.** Highlights respond to interaction; elements "light up" when touched. | Rim highlight from a fixed top-leading light. macOS: system glass reacts to interaction. Android: pressed state scales to 0.97 and tints; highlight/refraction changes on press are specified (§4) but not implemented yet. |
| **Materialize, don't fade.** | Appear/disappear animates refraction + scale from 0.96 with a short opacity ramp (§7). |

## 2. Layer model

```
Background        Tokens.Palette.backgroundBase + atmosphere (3 slow radial blobs, very low contrast)
   ↓
Content           text, lists, cards (role: subtle or none) — always fully legible
   ↓
Glass layer       sidebar / toolbar / bottom bar / sheets / HUD (lensing roles)
   ↓
Floating          HUD pill, FAB-like quick actions, popovers (role: floating)
   ↓
Highlight         rim + specular sheen (part of the material, not a border)
   ↓
Feedback          press light-up, selection tint, focus ring
```

Depth is conveyed by **elevation shadow + refraction + rim light**, not by outlines. Separators are hairlines (`separator`, 1 physical px) and used only inside lists.

## 3. Materials (glass roles)

| Role | Lensing | Use | Never use for |
|---|---|---|---|
| `subtle` | no | Grouped content (settings groups, command cards) | navigation |
| `secondary` | no (blur only) | Inline toolbars over content, search field container | full-screen surfaces |
| `primary` | yes | Primary floating controls (segmented control, composer bar) | long-form text |
| `elevated` | yes | Popovers, menus expanded from a control | stacking on another glass |
| `navigation` | yes | Sidebar (macOS), bottom bar / rail (Android) | content |
| `floating` | yes, clear variant | Transform HUD pill, small circular buttons | anything with dense text |
| `modal` | yes | Sheets, dialogs, onboarding panels | — |

Clear-variant glass over bright content gets a 35% dim layer behind its label (Apple guidance) — handled inside `GlassSurface`.

### Interaction states (deltas from `interaction` tokens)
`hover` +0.15 highlight, +0.04 tint · `pressed` scale 0.97, +0.30 highlight, +0.10 refraction ("lights up") ·
`selected` accent tint 18% · `focused` 2pt ring in `focusRing`, 2pt offset · `disabled` 42% opacity, no refraction ·
`dragging` scale 1.03, +1 elevation level.

## 4. Lighting model

One light source, top-leading, for the whole app.
- **Rim**: 1pt inner stroke, gradient from `glassRim` (top-leading) to transparent (bottom-trailing).
- **Specular sheen**: soft elliptical highlight in the top third, intensity = role `highlight`.
- **Shadow**: elevation level → y/blur/opacity; color `glassShadow` (tinted indigo in light mode so shadows feel like they belong to the palette, black in dark).
- **Accent spill**: selected glass picks up `accentSoft` from inside, not from a border.

## 5. Color

Restrained: neutrals + one accent (indigo "Iris"). Semantic colors (success/warning/error) appear only in status.
Light mode = bright, airy, indigo-tinted shadows. Dark mode = deep neutral base, lifted rims, desaturated atmosphere.
Each mode is tuned separately in tokens — never computed by inversion.
Contrast: `textPrimary`/`textSecondary` meet WCAG AA (≥4.5:1) on `backgroundBase` and on every glass role at its tint.

## 6. Adaptivity & accessibility

- **Reduce Transparency / Increase Contrast** — macOS: automatic via system glass. Android has no system "reduce transparency" switch; the Solid tier (API ≤ 30) is the opaque fallback, and Battery Saver drops to the Reduced tier. A high-contrast-text check is not implemented yet.
- **Reduce Motion** → springs become `reducedMotion` (140 ms) crossfades; no scale/refraction animation.
- **Dynamic Type / font scale** → all text uses token styles mapped to platform text styles; layouts reflow, never truncate primary labels.
- **Targets**: Android ≥48dp, macOS ≥28pt pointer targets.
- **Focus**: every interactive element is keyboard reachable on macOS; focus ring always visible on keyboard focus.
- **Semantics**: icons are decorative unless standalone (then labelled); status changes are announced (HUD → accessibility announcement).

## 7. Motion

| Token | Use |
|---|---|
| `snappy` spring (0.30s, 0.86) | presses, toggles, selection |
| `smooth` spring (0.45s, 0.92) | navigation, sheet presentation, layout changes |
| `lively` spring (0.50s, 0.74) | the HUD materializing, success confirmation (sparingly) |
| `fast`/`base`/`slow` durations | opacity ramps, color crossfades |

Rules: animate *material* (refraction, highlight, tint) and *transform* (scale, offset) — never animate layout of large lists. One "lively" moment per interaction at most.

## 8. Typography

System fonts only (SF Pro on macOS, Roboto Flex/system on Android). Roles: `display`, `title`, `heading`, `body`, `callout`, `label`, `caption`, `mono` (for `?triggers`).
Weights: 400 body, 500 labels, 600 headings — nothing heavier. Triggers always render in `mono` inside a `TriggerChip`.

## 9. Icons

macOS: SF Symbols, `.medium` weight, `.body` scale, hierarchical rendering. Android: Material Symbols **Rounded** only.
The mapping per command lives in `shared/commands.json` (`sfSymbol`, `material`).

## 10. Layout & breakpoints

| Class | Width | macOS | Android |
|---|---|---|---|
| compact | < 600 | sidebar collapses to overlay | bottom navigation bar |
| medium | 600–839 | sidebar + content | navigation rail |
| expanded | 840–1199 | sidebar + content + inspector | rail + list/detail |
| large / xlarge | ≥ 1200 | content max width 760, centered | rail + list/detail, max width |

Spacing scale 2/4/8/12/16/24/32/48. Radii 6/10/14/20/28/pill, **concentric**: inner radius = outer radius − padding.

## 11. Performance tiers

| Tier | macOS | Android |
|---|---|---|
| Full | system Liquid Glass | AGSL lens + blur + specular (API 33+, not low-RAM, not battery saver) |
| Reduced | — (system handles) | RenderEffect blur + rim, no refraction (API 31–32, or battery saver) |
| Solid | Reduce Transparency | tinted translucent fill, no blur (API < 31, low-RAM devices, Reduce Transparency equivalent) |

Rules: glass only on a handful of surfaces per screen (≤3 lensing surfaces visible); lists never contain per-row blur;
the backdrop for Android glass is captured once per frame per surface via a shared graphics layer, not re-rendered per element.
