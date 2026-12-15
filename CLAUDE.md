# CLAUDE.md — Openstyle Mobile

Follow all working rules, architecture decisions, and public-repo hygiene rules in [`AGENTS.md`](AGENTS.md).

## Mandatory Design System Enforcement

Before proposing, speccing, or modifying any UI under `app/src/main/java/com/openstyle/mobile/ui/`:

1. Read [`DESIGN.md`](DESIGN.md) and [`.agents/skills/openstyle-design-system/SKILL.md`](.agents/skills/openstyle-design-system/SKILL.md).
2. Consult the canonical shared Design System in `../openstyle-design-system/` (`tokens/tokens.json`, `components/mobile.json`, `icons/mobile.json`). If a needed token, component, or state is missing, define and validate it there first (`node scripts/validate.mjs && node scripts/build.mjs`), then run `./scripts/sync-design-system.sh`.
3. Never hardcode `Color(0x...)`, introduce `EditorialButtonStyle.LIVE`, animate toward `Color.Transparent`, shrink search bars below `48.dp`, or add `#tag` UI pills.
4. Before finishing or committing any UI change, run:
   ```bash
   ./scripts/check-design-system.sh
   JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest
   ```
