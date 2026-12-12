<p align="center"><img src="docs/assets/mark.svg" width="56" alt=""></p>

<h1 align="center">ZENTRA</h1>
<p align="center">Give every device a new purpose.</p>
<p align="center">
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/android.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/android.yml/badge.svg" alt="Android build"></a>
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/windows-desktop.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/windows-desktop.yml/badge.svg" alt="Windows build"></a>
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/interop.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/interop.yml/badge.svg" alt="Interop tests"></a>
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/rust-core.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/rust-core.yml/badge.svg" alt="Rust core"></a>
</p>

**ZENTRA V1 turns an old Android phone into a wireless control panel for your Windows PC.** You get live system stats, volume and media controls, one-tap app shortcuts, macros and your own custom buttons, over an encrypted connection on your own Wi-Fi. There's no account, no cloud and nothing to subscribe to.

> **Status: V1 beta.** The Android APK and the Windows installer build automatically, and the connection and security code is tested end to end in CI. Testing on a real phone and PC is still in progress. See [what has and hasn't been verified](#what-is-verified).

## What it does
| On your phone | On your PC |
|---|---|
| Live **CPU, memory, storage and network** widgets | Real stats from the system, refreshed every second while a phone is connected |
| **Volume** slider, step buttons and mute | Controls the default Windows audio output |
| **Media** play/pause, next, previous and stop | Works with any app that responds to media keys (Spotify, YouTube in a browser, VLC…) |
| **App shortcuts** | Only programs you approve on the PC. The phone can't send paths or commands |
| **Macros** | Created on the PC: steps like *set volume, open app, press Ctrl+Shift+Esc, wait* |
| **Custom buttons** with your own labels and colours | — |
| **Customisable dashboard**: reorder or hide widgets, portrait and landscape | Phone management: see who's connected, remove a phone instantly |
| Connection status with automatic reconnection | Runs in the system tray. Closing the window keeps phones connected |
| Light and dark themes | Light and dark themes |

## Install
1. **PC (Windows 10/11):** download `ZENTRA-…-windows-setup.exe` from [Releases](https://github.com/Nithin-yelamati/ZENTRA/releases) and run it. No admin rights are needed. Allow ZENTRA on **private** networks when Windows asks.
2. **Phone (Android 8.0+):** download `ZENTRA-…-android.apk` from the same page and install it. Android asks you to allow installs from your browser or file manager.
3. **Pair:** on the PC, choose **Pair a phone**. On the phone, tap your PC (or type the address the PC shows). Check that **both screens show the same 6-digit code**, then confirm on both.

Full guide: [docs/installation](docs/installation/README.md). Problems: [troubleshooting](docs/troubleshooting/README.md).

## How it works
```
Android phone (Kotlin, Compose)  ── mutual TLS + WebSocket, pinned certificates ──►  Windows PC (Tauri 2, Rust, React)
  Keystore identity, NSD discovery        LAN only · port 47800 · mDNS _zentra._tcp        zentra-link server, DPAPI-protected identity
```
* **Pairing** works like Bluetooth numeric comparison. Each side commits to a random value, both screens show a code derived from both device certificates, and you confirm the codes match. Someone sitting between the two devices produces different codes. ([protocol](communication/protocol/PROTOCOL.md), [threat model](docs/security/THREAT_MODEL.md))
* **After pairing**, each device accepts only the other's exact certificate.
* **Commands are allowlisted** on the PC by `zentra-core`. Apps and macros run only if the PC owner approved them, and nothing is ever passed to a shell.

## What is verified
| | How |
|---|---|
| ✅ Pairing crypto identical in TypeScript, Rust and Kotlin | Shared test vectors in all three |
| ✅ Phone client ↔ PC server over real TLS | CI runs the Kotlin client and the TypeScript reference against the real Rust server: pairing, metrics, config, commands, allowlist refusal, pinned reconnect, wrong-pin rejection |
| ✅ MITM detection, rejection, rate limiting, revocation, path and command validation | Unit and integration tests (TypeScript, Rust, Kotlin) |
| ✅ APK and Windows installer build | `android.yml`, `windows-desktop.yml` (installer is about 1.9 MB) |
| ⏳ Real phone ↔ real PC: Keystore TLS, discovery, audio, media keys, app launch, tray | Needs physical testing. See [the test plan](docs/testing/PHYSICAL_TEST_PLAN.md) |

## Repository
```
android/            Android app (app/) and the pure-Kotlin protocol client (protocol/)
desktop/            Windows companion: React UI (src/) + Tauri/Rust (src-tauri/)
crates/zentra-link  PC-side TLS server, pairing responder, control sessions
crates/zentra-core  Command allowlist, macro validation, rate limiting, path guard (std only)
communication/      Protocol spec, message catalogue, test vectors, TypeScript reference
docs/               Architecture, decisions, security, installation, testing
```
Develop in the browser with **GitHub Codespaces** ([guide](docs/development/CLOUD_DEVELOPMENT.md)). Android and Windows builds run in GitHub Actions.

## Scope
V1 is the PC Control Panel only. Security Camera, Personal Cloud and Wireless Webcam stay on the roadmap and aren't in this release.

## Credits and licence
Functionality was inspired by [PhoneBox](https://github.com/ersinkoc/phonebox) (MIT). No PhoneBox code or design was copied. ZENTRA is [MIT licensed](LICENSE). Report security issues privately, as described in [SECURITY.md](SECURITY.md).
