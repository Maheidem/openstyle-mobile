#!/usr/bin/env node
/**
 * Cross-agent, harness-agnostic Design System conformance sensor for Openstyle Mobile.
 * Fast (< 0.5s), zero external dependencies, remediation-oriented errors.
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, "..");

const errors = [];
const ratchetHints = [];

function fail(code, message, fix, ref = "DESIGN.md") {
  errors.push(`[${code}] ${message}\n  Fix: ${fix}\n  Ref: ${ref}`);
}

const tokensFile = path.join(repoRoot, "design-system.tokens.json");
const baselineFile = path.join(repoRoot, "design-system.baseline.json");
const siblingTokensFile = path.resolve(repoRoot, "../openstyle-design-system/tokens/tokens.json");
const colorKtFile = path.join(repoRoot, "app/src/main/java/com/openstyle/mobile/ui/theme/Color.kt");
const uiRoot = path.join(repoRoot, "app/src/main/java/com/openstyle/mobile/ui");
const screensRoot = path.join(uiRoot, "screens");

if (!fs.existsSync(tokensFile)) {
  fail("DS-SYNC-000", "Missing design-system.tokens.json in repository root.", "Run ./scripts/sync-design-system.sh.");
  reportAndExit();
}

const tokensRaw = fs.readFileSync(tokensFile, "utf8");
const tokens = JSON.parse(tokensRaw);
const baseline = JSON.parse(fs.readFileSync(baselineFile, "utf8"));

// 1. Sibling canonical repo sync check (when present locally)
if (fs.existsSync(siblingTokensFile)) {
  const siblingRaw = fs.readFileSync(siblingTokensFile, "utf8");
  if (tokensRaw.trim() !== siblingRaw.trim()) {
    fail(
      "DS-SYNC-001",
      "design-system.tokens.json is out of sync with ../openstyle-design-system/tokens/tokens.json.",
      "Run ./scripts/sync-design-system.sh and update Color.kt if tokens changed.",
      "../openstyle-design-system/tokens/tokens.json",
    );
  }
}

// 2. Color.kt 1:1 parity against design-system.tokens.json (Light & Dark)
const colorKt = fs.readFileSync(colorKtFile, "utf8");
function extractPaletteBlock(name) {
  const re = new RegExp(`val\\s+${name}\\s*=\\s*OpenstyleColors\\(([\\s\\S]*?)\\n\\)`, "m");
  const m = re.exec(colorKt);
  if (!m) return null;
  const map = {};
  const fieldRe = /^\s*(\w+)\s*=\s*Color\((0x[0-9A-Fa-f]{8})\)/gm;
  let fm;
  while ((fm = fieldRe.exec(m[1])) !== null) {
    map[fm[1]] = fm[2].toUpperCase();
  }
  return map;
}

function tokenToComposeHex(val) {
  const hexMatch = /^#([0-9A-Fa-f]{6})$/.exec(val);
  if (hexMatch) return `0XFF${hexMatch[1].toUpperCase()}`;
  const rgbaMatch = /^rgba\(\s*(\d+),\s*(\d+),\s*(\d+),\s*(0?\.\d+|1(?:\.0+)?)\s*\)$/.exec(val);
  if (rgbaMatch) {
    const r = Number(rgbaMatch[1]).toString(16).padStart(2, "0").toUpperCase();
    const g = Number(rgbaMatch[2]).toString(16).padStart(2, "0").toUpperCase();
    const b = Number(rgbaMatch[3]).toString(16).padStart(2, "0").toUpperCase();
    const a = Math.round(Number(rgbaMatch[4]) * 255).toString(16).padStart(2, "0").toUpperCase();
    return `0X${a}${r}${g}${b}`;
  }
  return null;
}

const lightMap = extractPaletteBlock("MacLightColors");
const darkMap = extractPaletteBlock("MacDarkColors");

const colorBindings = [
  ["background", tokens.color.neutral.background],
  ["foreground", tokens.color.neutral.foreground],
  ["card", tokens.color.neutral.surface],
  ["primary", tokens.color.neutral.foreground],
  ["primaryForeground", tokens.color.neutral.primaryForeground],
  ["secondary", tokens.color.neutral.secondary],
  ["muted", tokens.color.neutral.secondary],
  ["mutedForeground", tokens.color.neutral.mutedForeground],
  ["border", tokens.color.neutral.border],
  ["input", tokens.color.neutral.border],
  ["ring", tokens.color.focus.ring],
  ["accentPassiveBg", tokens.color.focus.wash],
  ["accentPassiveInk", tokens.color.focus.ink],
  ["accentPassiveBorder", tokens.color.focus.border],
  ["brandCoral", tokens.color.live.brandCoral],
  ["live", tokens.color.live.signal],
  ["liveTint", tokens.color.live.tint],
  ["liveBorder", tokens.color.live.border],
  ["destructive", tokens.color.feedback.destructive],
  ["starAccent", tokens.color.feedback.starAccent],
  ["darkCapsuleBg", tokens.color.neutral.darkCapsuleBg],
  ["darkCapsuleInk", tokens.color.neutral.darkCapsuleInk],
  ["speaker1", tokens.color.speaker.speaker1],
  ["speaker2", tokens.color.speaker.speaker2],
  ["speaker3", tokens.color.speaker.speaker3],
  ["speaker4", tokens.color.speaker.speaker4],
];

for (const [field, tok] of colorBindings) {
  const expectedLight = tokenToComposeHex(tok.$value);
  const expectedDark = tokenToComposeHex(tok.$extensions.openstyle.dark);
  if (!lightMap || lightMap[field] !== expectedLight) {
    fail(
      "DS-TOKEN-001",
      `MacLightColors.${field} is ${lightMap?.[field] ?? "missing"}, expected ${expectedLight} from tokens.json.`,
      `Update MacLightColors.${field} in app/src/main/java/com/openstyle/mobile/ui/theme/Color.kt to match design-system.tokens.json.`,
      "design-system.tokens.json",
    );
  }
  if (!darkMap || darkMap[field] !== expectedDark) {
    fail(
      "DS-TOKEN-002",
      `MacDarkColors.${field} is ${darkMap?.[field] ?? "missing"}, expected ${expectedDark} from tokens.json.`,
      `Update MacDarkColors.${field} in app/src/main/java/com/openstyle/mobile/ui/theme/Color.kt to match design-system.tokens.json.`,
      "design-system.tokens.json",
    );
  }
}

// 3. WCAG AA/AAA Contrast verification
function hexToRgb(hex) {
  const m = /^#([0-9A-Fa-f]{6})$/.exec(hex);
  if (!m) return null;
  const n = parseInt(m[1], 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}
function relLum([r, g, b]) {
  const f = (c) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  };
  return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b);
}
function contrast(h1, h2) {
  const l1 = relLum(hexToRgb(h1));
  const l2 = relLum(hexToRgb(h2));
  return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
}
const c = tokens.color;
const getMode = (tok, m) => (m === "light" ? tok.$value : tok.$extensions.openstyle.dark);
const pairs = [
  ["foreground on background", c.neutral.foreground, c.neutral.background, 7.0],
  ["foreground on surface", c.neutral.foreground, c.neutral.surface, 7.0],
  ["mutedForeground on background", c.neutral.mutedForeground, c.neutral.background, 4.5],
  ["mutedForeground on surface", c.neutral.mutedForeground, c.neutral.surface, 4.5],
  ["primaryForeground on primary", c.neutral.primaryForeground, c.neutral.foreground, 7.0],
  ["focus.ink on surface", c.focus.ink, c.neutral.surface, 4.5],
  ["live.signal on surface", c.live.signal, c.neutral.surface, 4.5],
  ["destructive on surface", c.feedback.destructive, c.neutral.surface, 4.5],
  ["speaker1 on surface", c.speaker.speaker1, c.neutral.surface, 4.5],
  ["speaker2 on surface", c.speaker.speaker2, c.neutral.surface, 4.5],
  ["speaker3 on surface", c.speaker.speaker3, c.neutral.surface, 4.5],
  ["speaker4 on surface", c.speaker.speaker4, c.neutral.surface, 4.5],
];
for (const mode of ["light", "dark"]) {
  for (const [label, fg, bg, min] of pairs) {
    const ratio = contrast(getMode(fg, mode), getMode(bg, mode));
    if (ratio < min) {
      fail("DS-WCAG-001", `Contrast failure for '${label}' (${mode}): ${ratio.toFixed(2)}:1 < ${min}:1.`, "Fix contrast in openstyle-design-system/tokens/tokens.json and re-sync.");
    }
  }
}

// 4. Walk Kotlin UI files and enforce Ratchet rules
function walkKt(dir) {
  const out = [];
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) out.push(...walkKt(full));
    else if (entry.name.endsWith(".kt")) out.push(full);
  }
  return out;
}

const screenFiles = walkKt(screensRoot);
const allUiFiles = walkKt(uiRoot);

function checkRatchetRule({ ruleKey, code, files, matcher, fix, ref }) {
  const cfg = baseline.rules[ruleKey];
  const countsByFile = {};
  let total = 0;

  for (const full of files) {
    const rel = path.relative(repoRoot, full).replaceAll(path.sep, "/");
    const lines = fs.readFileSync(full, "utf8").split("\n");
    const hits = [];
    lines.forEach((line, idx) => {
      if (matcher(line, lines, idx)) hits.push({ lineNo: idx + 1, text: line.trim() });
    });
    if (hits.length > 0) {
      countsByFile[rel] = hits;
      total += hits.length;
    }
    const allowed = cfg.allowedByFile[rel] ?? 0;
    if (hits.length > allowed) {
      const sample = hits.map((h) => `${rel}:${h.lineNo}`).join(", ");
      fail(
        code,
        `Rule '${ruleKey}' exceeded ratchet ceiling in ${rel} (${hits.length} found, max allowed ${allowed}): ${sample}`,
        fix,
        ref,
      );
    } else if (hits.length < allowed) {
      ratchetHints.push(`Rule '${ruleKey}' improved in ${rel} (${hits.length} < baseline ${allowed}) — lower design-system.baseline.json to lock the win!`);
    }
  }

  if (total > cfg.maxTotal) {
    fail(code, `Rule '${ruleKey}' total violations (${total}) exceeded maxTotal (${cfg.maxTotal}).`, fix, ref);
  }
}

checkRatchetRule({
  ruleKey: "rawColorHexInScreens",
  code: "DS-COLOR-001",
  files: screenFiles,
  matcher: (line) => /\bColor\(0x[0-9A-Fa-f]+/.test(line),
  fix: "Replace raw Color(0x...) with OpenstyleTheme.colors.* (define new tokens in openstyle-design-system first).",
  ref: "DESIGN.md#2-strict-semantic-color-fences",
});

checkRatchetRule({
  ruleKey: "editorialButtonLiveInScreens",
  code: "DS-CORAL-001",
  files: screenFiles,
  matcher: (line) => /\bEditorialButtonStyle\.LIVE\b/.test(line),
  fix: "Coral Fence bans full-width red buttons. Use EditorialButtonStyle.PRIMARY with a Coral dot/square leadingIcon instead.",
  ref: "DESIGN.md#4-explicit-anti-patterns",
});

checkRatchetRule({
  ruleKey: "bibliotecaBackLabel",
  code: "DS-NAV-001",
  files: screenFiles,
  matcher: (line) => /"BIBLIOTECA"/.test(line),
  fix: "Remove visible 'BIBLIOTECA' back-button text (reads like a recording title). Use a clean 48dp Back icon with TalkBack contentDescription.",
  ref: "DESIGN.md#3-global-navigation-contract",
});

checkRatchetRule({
  ruleKey: "starBorderIconMismatch",
  code: "DS-ICON-001",
  files: allUiFiles,
  matcher: (line) => /\bIcons\.Outlined\.StarBorder\b/.test(line),
  fix: "Standardize hollow star icons on Icons.Rounded.StarOutline paired with Icons.Rounded.Star.",
  ref: "../openstyle-design-system/icons/mobile.json",
});

checkRatchetRule({
  ruleKey: "animateColorToTransparent",
  code: "DS-MOTION-001",
  files: allUiFiles,
  matcher: (line, lines, idx) => {
    if (!/animateColorAsState/.test(line)) return false;
    const window = lines.slice(idx, idx + 6).join("\n");
    return /Color\.Transparent/.test(window);
  },
  fix: "Never animate colors toward Color.Transparent (#00000000 — causes black flash frames). Use animateFloatAsState + color.copy(alpha = animatedAlpha).",
  ref: "DESIGN.md#4-explicit-anti-patterns",
});

reportAndExit();

function reportAndExit() {
  if (errors.length > 0) {
    console.error(`\n✗ Design System Conformance FAILED (${errors.length} violation(s)):\n`);
    for (const e of errors) console.error(`${e}\n`);
    process.exit(1);
  }
  console.log(
    `✓ Design System Conformance PASSED (tokens synced, ${colorBindings.length * 2} Color.kt Light/Dark tokens verified, ${pairs.length * 2} WCAG checks passed, all Ratchet rules clean).`,
  );
  if (ratchetHints.length > 0) {
    console.log("\nRatchet tightening opportunities:");
    for (const h of ratchetHints) console.log(`  ↓ ${h}`);
  }
}
