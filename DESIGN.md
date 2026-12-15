---
name: Openstyle Mobile Design Contract
canonicalRepo: https://github.com/Maheidem/openstyle-design-system
localSibling: ../openstyle-design-system
liveUiKit: https://maheidem.github.io/openstyle-design-system/
tokens: ../openstyle-design-system/tokens/tokens.json
components: ../openstyle-design-system/components/mobile.json
icons: ../openstyle-design-system/icons/mobile.json
---

# DESIGN.md — Openstyle Mobile

> The canonical **Openstyle Design System** (shared across Openstyle Desktop, Openstyle Mobile, and future products) lives in [`Maheidem/openstyle-design-system`](https://github.com/Maheidem/openstyle-design-system) (local sibling `../openstyle-design-system`, live interactive UI Kit at **https://maheidem.github.io/openstyle-design-system/**).

Before creating or changing any UI in `app/src/main/java/com/openstyle/mobile/ui/`:
1. Consult `../openstyle-design-system/DESIGN.md`, `tokens/tokens.json` (W3C DTCG `2025.10`), `components/mobile.json`, and `icons/mobile.json`.
2. If a needed component or state does not exist yet, define it in `openstyle-design-system` first, rebuild (`node scripts/build.mjs`), and keep both repos in sync.
3. Follow the strict **Coral Fence** (live signals only — never full-width red buttons or red card borders), **Blue Fence** (Single Focus Rule during inline editing), **Cards on Library** vs **Open Editorial Flow on Detail & Live Recording**, **standardized `56 dp` Level 1 `OpenstyleTopNavBar`** (generous `48 dp` back affordance, no `"BIBLIOTECA"` label), **Sticky Player on Top**, and **no `#tag` UI** until Folders are designed.
