# ZENTRA Architecture

> **V1 note (PC Control Panel):** in V1 the Windows PC runs the server (`crates/zentra-link`) and the phone connects to it (ADR-010). Everything below about pairing, pinning and validation still applies; only the direction is reversed. V1 ships only the PC Control Panel module.

> Status: Phase 1 design. Sections marked **[verified]** are backed by code and tests in this repository. Everything else is design that has not yet been built or run.

## 1. System overview

```
┌─────────────────────────── Windows PC ───────────────────────────┐
│  ZENTRA Desktop (Tauri 2)                                        │
│  ┌───────────────┐   invoke()/events   ┌───────────────────────┐ │
│  │ React UI      │ ◄─────────────────► │ Rust backend          │ │
│  │ (WebView2)    │                     │  zentra-core [verified]│ │
│  │  - dashboard  │                     │  - device manager     │ │
│  │  - modules    │                     │  - pairing/TLS client │ │
│  │  - WebCodecs  │                     │  - platform::windows  │ │
│  │    H.264 dec. │                     │  - SQLite (rusqlite)  │ │
│  └───────────────┘                     └──────────┬────────────┘ │
│                         optional, isolated:       │              │
│                         zentra-vcam (MF virtual   │              │
│                         camera, Windows 11 only)  │              │
└───────────────────────────────────────────────────┼──────────────┘
                     mutual TLS 1.3 + WebSocket      │  Wi-Fi LAN, or
                     (pinned certificates)           │  USB via adb forward
┌───────────────────────────────────────────────────┼──────────────┐
│  ZENTRA Android (Kotlin, Compose)                 ▼              │
│  ┌─────────────┐  ┌──────────────────────────────────────────┐   │
│  │ Compose UI  │  │ ZentraService (foreground, only while a  │   │
│  └─────────────┘  │ module is active)                        │   │
│                   │  - TLS server (Ktor CIO)                 │   │
│                   │  - NSD advertiser (_zentra._tcp)         │   │
│                   │  - module registry                       │   │
│                   │     pc-control | camera | cloud | webcam │   │
│                   │  - Room (config, trusted peers)          │   │
│                   │  - Android Keystore (identity key)       │   │
│                   └──────────────────────────────────────────┘   │
└──────────────────────────────────────────────────────────────────┘
```

### Roles

* **The Android device is the server.** It advertises itself with mDNS and accepts connections. Most modules (camera, cloud, webcam) expose Android hardware, so serving from the phone is the natural fit.
* **The desktop is always the client.** It opens one persistent connection per device. This means the PC never listens on an inbound port, so there is no Windows Firewall prompt and nothing is exposed on the PC side.
* **PC Control runs in reverse over the same socket.** The desktop pushes metric events to the phone, and the phone sends commands back up the same connection, where the desktop validates them.

## 2. Components

### A. Android app (`android/`)
| Gradle module | Responsibility |
|---|---|
| `app` | Compose UI, navigation, theme, permission flows |
| `core` | TLS server, NSD, pairing state machine, envelope codec, module registry, Room DB, Keystore identity |
| `modules/pc-control` | Widgets and layouts that render desktop metrics; sends validated commands |
| `modules/security-camera` | CameraX preview, motion analysis, recording, H.264 stream |
| `modules/personal-cloud` | SAF tree access, chunked upload/download, previews |
| `modules/wireless-webcam` | Low-latency H.264 stream and optional AAC/Opus microphone audio |

Each module implements a `ZentraModule` interface (`id`, `requiredPermissions`, `capabilities()`, `onActivate()`, `onDeactivate()`, `handle(message)`). The core only routes messages to modules that are both **enabled** and report themselves **available**. A crash or missing permission in one module returns `module_unavailable` for that module and leaves the others running.

### B. Desktop companion (`desktop/`)
* `src/` contains the React and TypeScript UI. It talks to the backend only through `services/runtime.ts`, which wraps Tauri `invoke`. Outside Tauri, that service reports `runtime: unavailable` and the UI shows an honest "desktop runtime not running" state instead of sample data.
* `src-tauri/` holds the Tauri shell. All security-relevant logic lives in `crates/zentra-core` so it can be unit-tested without Tauri or Windows.
* `platform::windows` (planned) covers:
  * metrics via `sysinfo`, battery via `GetSystemPowerStatus`
  * volume via Core Audio `IAudioEndpointVolume`
  * media keys via the WinRT `GlobalSystemMediaTransportControlsSessionManager`
  * app launch via `CreateProcessW` with no shell involved
* Linux and macOS support is added by implementing the same `PlatformControl` trait. Nothing else needs to change.

### C. Communication engine (`communication/`)
* `protocol/PROTOCOL.md` is the normative spec: discovery, pairing, envelope and message catalogue.
* `reference/` is an executable reference implementation in TypeScript, using only Node built-ins. It runs pairing over real TLS and is the test oracle that the Kotlin and Rust implementations must match. **[verified]**

## 3. Transports
| Transport | Mechanism | Notes |
|---|---|---|
| Wi-Fi LAN | mDNS `_zentra._tcp` discovery, then TLS to `host:port` | Manual IP entry as a fallback, because some routers block multicast (client isolation) |
| USB | `adb forward tcp:<local> tcp:<device>`, then the same TLS protocol to `127.0.0.1` | Needs USB debugging enabled. adb is **not bundled**: the user installs Android platform-tools, and ZENTRA finds it on PATH. Over USB the security layer is identical; only the route changes |

## 4. Data and storage
* **Desktop:** a SQLite file in `%APPDATA%\ZENTRA\zentra.db` holds trusted devices (fingerprint, name, paired_at), layouts, the app allowlist, the activity log and settings. The private TLS key is encrypted with Windows DPAPI (`CryptProtectData`, user scope).
* **Android:** Room stores config and trusted desktops. The identity key pair lives in the Android Keystore and is non-exportable. The TLS server uses it through a `KeyManagerFactory` over the `AndroidKeyStore` provider.
* **No cloud.** There is no telemetry, no external API and no account.

## 5. Module data paths
| Module | Control | Data |
|---|---|---|
| PC Control | WebSocket JSON (`pc.*`) | Desktop→phone `pc.metrics` events: event-based, 1 Hz default, sent only while the panel is on screen |
| Security Camera | WebSocket JSON (`cam.*`) | Binary frames: H.264 Annex-B NAL units from `MediaCodec`, decoded with WebCodecs in WebView2. Recordings via CameraX `Recorder` to MP4 in the user-chosen SAF folder |
| Personal Cloud | WebSocket JSON (`fs.*`) | Binary chunk frames (1 MiB default) with offset and SHA-256. Resume support. Staged in app-private storage, then committed to SAF |
| Wireless Webcam | WebSocket JSON (`cam.*`) | Same H.264 path, tuned for latency (no B-frames, short GOP). System-wide webcam requires `zentra-vcam` (§6) |

## 6. Virtual camera (isolated component)
A browser or app preview is **not** a webcam. For other apps (Zoom, Teams, OBS) to see ZENTRA as a camera:
* **Windows 11 (build 22000+):** `MFCreateVirtualCamera` with a custom COM media source DLL (`zentra-vcam`). It is registered per user, uses no kernel driver, and only exists while the companion is running. It lives in `desktop/native/zentra-vcam`, is built separately and is opt-in.
* **Windows 10:** this Media Foundation API is not available. The only options are a DirectShow source filter (visible only to DirectShow apps) or a kernel driver. Neither is planned for v1, and the UI will state this rather than show a fake connected state.

## 7. Cross-cutting rules
* Unauthenticated surface on Android: mDNS advertisement plus the `pair.*` messages on a fresh TLS connection. That's all, and pairing is rate-limited.
* Every module message after pairing requires a pinned peer certificate.
* All inputs are validated against the message catalogue (type, size and field constraints) before any module sees them. **[verified in reference + zentra-core]**
* Foreground services run only while a module is active, and each declares its FGS type (`camera`, `microphone`, `dataSync`, `connectedDevice`).

See `DECISIONS.md` for the reasoning, `RISKS.md` for the risk register and `../security/THREAT_MODEL.md` for the security analysis.
