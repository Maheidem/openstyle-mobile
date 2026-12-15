---
name: openstyle-design-system
description: Mandatory cross-agent workflow for consulting, evolving, and enforcing the shared Openstyle Design System across ideation, Pulse Specs, UI implementation, tests, and commits. Use before ANY UI design, Pulse Spec authoring, screen/component edit, or visual review in Openstyle Mobile.
---

# Openstyle Design System Workflow (Cross-Agent Enforcement)

Every UI change in **Openstyle Mobile** MUST follow the canonical **Openstyle Design System** (`Maheidem/openstyle-design-system`, local sibling `../openstyle-design-system`, live UI Kit at `https://maheidem.github.io/openstyle-design-system/`).

This workflow is tool-agnostic and applies identically across **Antigravity (Gemini)**, **Claude Code**, **Pi**, and **Codex**.

---

## Step 1 — Ideation & Pulse Spec Gate (Before proposing or writing UI)

Before drafting a feature proposal or a Pulse Spec/Task that touches any screen or component:

1. Read `DESIGN.md` (repo root) and the canonical contracts in `../openstyle-design-system/`:
   - `tokens/tokens.json` (W3C DTCG `2025.10` — Light & Dark colors, typography, spacing, radii, touch targets)
   - `components/mobile.json` (component variants, mandatory state matrices, and `Navbar: Top` / `Navbar: Bottom` slot anatomy)
   - `icons/mobile.json` (approved Material Outlined icons & sizes)
2. Include an explicit **Design System Compliance** criterion in every UI Spec/Task in Pulse:
   - List which canonical tokens and components will be used.
   - Confirm zero forbidden patterns (see Anti-Patterns below).
   - Confirm every new or modified interactive control handles all required states (`Default`, `Pressed`, `Focused`, `Loading`/`Disabled`, `Success`/`Error` where applicable).

## Step 2 — "Design System First" Rule (Adding or Changing Tokens / Components)

Never invent one-off colors, text styles, spacing, or ad-hoc components directly inside a screen file (`ui/screens/`).

If a feature genuinely needs a new token, icon, variant, or component state:
1. Update `../openstyle-design-system/tokens/tokens.json`, `components/mobile.json`, or `icons/mobile.json` **first** (with rich `$description` fences).
2. Run validation & UI Kit rebuild in `../openstyle-design-system`:
   ```bash
   node scripts/validate.mjs && node scripts/build.mjs
   ```
3. Sync the pinned token snapshot into `openstyle-mobile`:
   ```bash
   ./scripts/sync-design-system.sh
   ```
4. Only then implement the corresponding Compose code in `ui/theme/` and `ui/components/`.

## Step 3 — Implementation Guardrails (While Editing Compose Code)

- **Colors**: Always reference `OpenstyleTheme.colors.*` — never hardcode `Color(0x...)` inside `ui/screens/`.
- **Coral Fence (`--live`)**: Strictly for live recording signals (pulsing `●`, 5-bar equalizer, live waveform tip, `■` stop icon inside dark-ink `PRIMARY` button, compact `● AO VIVO` badge). **Never** use `EditorialButtonStyle.LIVE` (full-width red button) or red card borders.
- **Blue Fence (`--accent-passive`) — Single Focus Rule**: Never show two competing blue focuses simultaneously (e.g., during inline segment editing, playback wash recedes to `0` and non-edited rows dim to `0.40`).
- **Surfaces**: Preserve **Cards** (`EditorialCard`, `10 dp`, `16 dp` padding, `12 dp` gap) on collection/index views (*Biblioteca*, *Modelos*) and **open editorial flow** (`16.5 sp` Urbanist prose) on document/stream views (*Detalhe*, *Gravação ao Vivo*).
- **Global Navigation**: Use standardized `OpenstyleTopNavBar` (`minHeight >= 56 dp`, `1 dp` hairline divider, `48 dp` Back button with `22 dp` arrow, never `"BIBLIOTECA"` label).
- **Motion safety**: Never animate colors toward `Color.Transparent` (`#00000000`) — animate alpha on the target RGB (`color.copy(alpha = a)`). Honor `LocalAnimationsEnabled`.
- **Accessibility**: Minimum `48 dp` interactive touch targets, `52 dp` bottom dock CTAs, proportional `sp` lineHeights, `heightIn(min = ...)` verified up to `font_scale = 2.0`.

## Step 4 — Mandatory Verification Before Claiming Done

Run BOTH deterministic gates before committing or reporting completion:

```bash
./scripts/check-design-system.sh
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest
```

`DesignSystemConformanceTest` runs automatically as part of `testDebugUnitTest`, and `.githooks/pre-commit` enforces `check-design-system.sh` on every commit.

## Step 5 — Ratchet Principle

Whenever a human reviewer or user catches a visual/UX defect, fix it **and** tighten `design-system.baseline.json` (lowering counts toward `0`) or add a permanent check in `scripts/check-design-system.sh` + `DesignSystemConformanceTest.kt` so no agent on any harness can ever reintroduce it.
