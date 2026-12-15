# Google Play Console Release via `browser` MCP

Detailed browser automation runbook for uploading an `.aab` and submitting a release on Google Play Console without manual clicking.

Read [local-env.md](./local-env.md) first to obtain:
- `PLAY_TRACK_PRODUCTION_URL` / `PLAY_TRACK_ALPHA_URL`
- `PLAY_PUBLISHING_OVERVIEW_URL`
- `BROWSER_UPLOAD_BASE_URL` (requires `$BROWSER_PESSOAL_TOKEN` exported in the shell)

---

## 1. Stage the `.aab` on the `browser` MCP File Server

Run in the workspace root (never print `$BROWSER_PESSOAL_TOKEN`):

```bash
curl -fsS -T app/build/outputs/bundle/release/app-release.aab \
  -H "Authorization: Bearer $BROWSER_PESSOAL_TOKEN" \
  "$BROWSER_UPLOAD_BASE_URL/openstyle-mobile-v<X.Y.Z>.aab"
```

Capture the returned JSON `file_id` (e.g. `"file_id": "<hex>"`).

## 2. Open the Target Track

Call `browser` MCP `open`:
- `url`: `PLAY_TRACK_PRODUCTION_URL` (or `PLAY_TRACK_ALPHA_URL`)
- `wait_text`: `"Criar nova versão"`

Keep the returned `session` ID for every subsequent call.

### Optional — First-Time Countries Check
If the track is newly activated (`Inativo`) and has no countries configured:
1. Click tab **Países / regiões** → wait 3 s.
2. Click **Adicionar países / regiões** → check `checkbox "Selecionar todas as linhas"` → click footer **Salvar** → click **Agora não** on the modal so you stay on the track page.

## 3. Create Release & Attach the App Bundle

1. Click **Criar nova versão**.
2. Call `put_file` targeting the `.aab` input explicitly (the page also has an `.obb` file input, so omitting `target` fails with `many_file_inputs`):
   - `session`: `<session>`
   - `file_id`: `<file_id>`
   - `target`: `'input[type="file"][accept=".aab"]'`
3. Wait for Play Console to upload and optimize the bundle:
   - First `wait(text: "<X.Y.Z>", timeout_s: 40)`
   - Then `wait(gone_text: "otimizado para distribuição", timeout_s: 40)`
4. **Duplicate `versionCode` fallback**: if Play Console reports *"O código de versão `<N>` já foi usado"* because the exact bundle is already in the App Bundle Library:
   - Click `Remover openstyle-mobile-v<X.Y.Z>.aab`.
   - Click **Adicionar da biblioteca** → check the row for `versionCode <N>` (`<X.Y.Z>`) → click **Adicionar à versão**.
5. Confirm the **Artefatos** grid shows:
   - `App bundle` + `símbolos de depuração nativos`
   - `<N> (<X.Y.Z>)`
   - `SDK de destino: 36`
   - `arm64-v8a`

## 4. Fill Release Notes & Validate

1. Fill `textbox "Notas da versão"` with `<pt-BR>...</pt-BR>` (strictly **<= 500 characters** inside the tag).
2. Click **Avançar** (`wait_text: "Visualizar e confirmar"`).
3. Inspect **Erros, alertas e mensagens** (expand **Mostrar mais detalhes de validação**):
   - **Errors must be 0.** Stop and report to the owner if any error appears.
   - The single warning *"Não há um arquivo de desofuscação associado a este App Bundle"* is expected while `isMinifyEnabled = false`.
4. Click **Salvar** (`wait_text: "Ir para a visão geral"`).

## 5. Submit for Google Review (`Visão geral da publicação`)

1. Click **Ir para a visão geral** (or navigate directly to `PLAY_PUBLISHING_OVERVIEW_URL`) and wait 3 s.
2. Verify the release appears under **Mudanças que ainda não foram enviadas para revisão** (e.g. `Produção · <N> (<X.Y.Z>) | Iniciar o lançamento completo`).
3. Click **Enviar `<k>` mudança(s) para revisão** → confirm **Enviar mudanças para revisão** in the dialog.
4. Confirm the heading changes to **Alterações em análise** (with managed publishing off, approved releases roll out automatically).

## 6. Always Close the Browser Session

Call `browser` MCP `finish(session: "<session>")` immediately after verification — and also in any failure/abort path — so no orphan tabs stay open.

---

## Guardrails

- **Never bypass CAPTCHAs or 2FA**: if Google requests re-authentication or a human check, stop and hand off to the user.
- **No accidental edits to other tracks**: keep `Teste interno` paused unless explicitly asked; only touch the track the owner approved.
