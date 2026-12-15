# Local Release Environment Template

Copy this file to `local-env.md` in the same directory (`local-env.md` is gitignored) and fill in your machine-local values.

## Build Toolchain
- `JAVA_HOME`: `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`
- `ANDROID_HOME`: `/Users/<user>/Library/Android/sdk`

## Release Signing (Upload Keystore)
- `keystore.properties` (gitignored at repo root) -> `~/.android/keystores/openstyle-upload.jks`
- `EXPECTED_CERT_SHA256=<64-char-hex-sha256-of-upload-cert>`

## `browser` MCP File Upload Server
- `BROWSER_UPLOAD_BASE_URL=http://<lan-host>:<port>/files`
- Auth env var: `$BROWSER_PESSOAL_TOKEN` (must be set in shell environment; never paste token here)

## Google Play Console URLs
- `PLAY_TRACK_PRODUCTION_URL=https://play.google.com/console/u/0/developers/<dev-id>/app/<app-id>/tracks/production`
- `PLAY_TRACK_ALPHA_URL=https://play.google.com/console/u/0/developers/<dev-id>/app/<app-id>/tracks/<alpha-track-id>`
- `PLAY_TRACK_ALPHA_TESTERS_URL=https://play.google.com/console/u/0/developers/<dev-id>/app/<app-id>/tracks/<alpha-track-id>?tab=testers`
- `PLAY_PUBLISHING_OVERVIEW_URL=https://play.google.com/console/u/0/developers/<dev-id>/app/<app-id>/publishing`

## GitHub Distribution
- `GITHUB_REPO=Maheidem/openstyle-mobile`
- `PRIVACY_SITE_REPO=Maheidem/openstyle-privacy`
