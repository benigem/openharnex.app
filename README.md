# OpenHarnex — Native Android Architecture & Security Guide

OpenHarnex for Android is a native Kotlin + Jetpack Compose rebuild of [tomasrakpos/OpenHarnex](https://github.com/tomasrakpos/OpenHarnex), preserving the OpenHarnex layout, dual accent palette (Violet / Ember), Corner Sidebar, Liquid Top Bar, Plasma lobby backdrop, Pixel Mascot composer, multi-provider BYOK engine, branching conversation trees, and local encrypted credential vault.

---

## 1. Architecture Overview

- **UI Layer (`app/src/main/java/com/example/ui/`)**:
  - 100% Jetpack Compose + customized Material 3 (`OpenHarnexTheme`) with Dark/Light/System, Violet/Ember accent presets, English (LTR) & Persian (RTL), and bundled `Inter`, `JetBrains Mono`, `Vazirmatn`, and `Pixelify Sans` fonts.
  - Adaptive layout via `BoxWithConstraints`: `ModalNavigationDrawer` on phones, persistent side navigation rail/sidebar on tablets (`>= 840dp`), type-safe `@Serializable` Navigation Compose routes (`ChatRoute`, `ProvidersRoute`, `CatalogRoute`).
- **State Management (`ui/viewmodel/`)**:
  - `MainViewModel`, `ChatViewModel`, `ProvidersViewModel`, `SettingsViewModel` backed by Hilt DI (`@HiltViewModel`) and `StateFlow` / `collectAsStateWithLifecycle()`.
- **Domain & Data Layer (`domain/`, `data/`, `core/`)**:
  - **Networking (`data/network/`)**: OkHttp direct HTTPS client (`usesCleartextTraffic="false"`), `ProviderAdapters` (`OpenAiProviderAdapter`, `AnthropicProviderAdapter`, `GeminiProviderAdapter`, `CustomProviderAdapter`), `SseStreamParser` (SSE, NDJSON, JSON, reasoning/thinking blocks, usage tokens), `ProviderDetector` (auto-probing endpoints + latency ping).
  - **Local Persistence (`data/local/`)**: Room Database (`OpenHarnexDatabase`) storing providers, models, encrypted secrets, chats, branching message trees (`parentId` / `currentLeafId`), latency pings, token usage records, and local free failover routers.
  - **Preferences (`core/datastore/`)**: Jetpack DataStore (`SettingsDataStore`) for theme, accent, language, default generation parameters, system prompt presets, vault metadata, and optional remote catalog endpoint URL.
  - **Encryption Vault (`core/crypto/CryptoVault.kt`)**: AES-256-GCM encryption for API keys via **Android Keystore** (`Device` mode) or **PBKDF2WithHmacSHA256 (120,000 iterations) + Passphrase** (`Passphrase` mode).

---

## 2. Direct API Connection & Security Model

OpenHarnex connects **directly** from the user's Android device to the user's configured AI provider endpoints over HTTPS (plus explicit loopback `localhost` / `127.0.0.1` / `::1` for local Ollama instances):

```
Android App (OkHttp + TLS) ──▶ User's Configured Provider Endpoint ──▶ AI Model
```

- **No mandatory server or account:** Users supply their own API keys (OpenAI, Anthropic, Google Gemini, OpenRouter, DeepSeek, Groq, Mistral, xAI, Together AI, Pollinations, Ollama, or custom JSON/SSE/NDJSON endpoints).
- **Zero hardcoded secrets:** No developer API keys, admin tokens, or credentials exist anywhere in source code or APK resources.
- **Secret isolation:**
  - `android:allowBackup="false"` prevents cloud/ADB backup extraction of encrypted secrets.
  - OkHttp `HttpLoggingInterceptor` explicitly redacts `Authorization`, `x-api-key`, and `x-goog-api-key` headers.
  - `ProviderUrlValidator.redactSecret(...)` masks key prefixes (`sk-`, `AIza`, `Bearer `) in error messages before UI display or persistence.
- **Client-side limitation:** Like any local BYOK client, decrypted keys exist in app process memory while active in requests (or while unlocked in Passphrase mode); on rooted devices, process memory inspection is outside any client app's control. Passphrase mode allows locking the in-memory key immediately (`Lock Vault Now`).

---

## 3. Offline / Client-Side vs. Server-Dependent Capabilities

| Feature | Runs 100% On-Device / Offline? | Notes |
| --- | --- | --- |
| Chat history, branching threads, search, Markdown export | Yes | Room SQLite on device |
| Encrypted API key vault & multi-key rotation | Yes | Android Keystore / PBKDF2 AES-256-GCM |
| Direct BYOK inference (streaming, attachments, slash commands) | Direct device ↔ provider HTTPS | Requires internet only to reach chosen provider (or local LAN/loopback for Ollama) |
| Local Free Failover Routers | Yes | Client-side sequential failover across free models |
| Bundled Provider & Model Catalog | Yes | Offline `LocalBundledCatalogSource` included in app |
| Remote public catalog JSON sync | Optional HTTPS endpoint | `RemoteCatalogSource` fetches read-only public JSON when user supplies an HTTPS URL |
| Centralized admin catalog publishing / multi-device cloud sync / Stripe billing | Requires dedicated backend | Intentionally NOT embedded in APK to prevent exposing admin secrets |

---

## 4. Building Debug & Signed Release APKs

> **Note:** Never create `local.properties` or commit keystores/API keys.

### Debug APK
```bash
gradle :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### Signed Release APK / AAB
Provide signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) for the `release` signingConfig in `app/build.gradle.kts`:
```bash
gradle :app:assembleRelease
# or Android App Bundle:
gradle :app:bundleRelease
```

---

## 5. Automated GitHub Release Downloads

A GitHub Actions workflow at `.github/workflows/android-release.yml` builds and signs the Android release APK, verifies its signature, and publishes it as `OpenHarnex.apk` when a version tag such as `v1.0.0` is pushed.

### One-time signing setup

In **Settings → Secrets and variables → Actions**, add these repository secrets:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded contents of your private Android upload keystore.
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password.
- `ANDROID_KEY_PASSWORD`: Key password.

Never commit the keystore or passwords to the repository or share them in chat.

### Download

After the first successful signed release, the latest APK can be downloaded directly here:

https://github.com/benigem/openharnex.app/releases/latest/download/OpenHarnex.apk
