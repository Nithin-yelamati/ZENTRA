# Development Environment

## What was inspected (Phase 1, 2026-12-12, cloud Linux build box)
| Tool | Found | Used for |
|---|---|---|
| Rust / cargo 1.97 | ✅ | `zentra-core` tests and clippy (std only; crates.io unreachable) |
| Node 22, TypeScript 6, tsx | ✅ | Protocol reference and tests |
| esbuild, Tailwind 4.3, React 19, react-icons, Playwright | ✅ (preinstalled) | Offline UI build and screenshots |
| OpenSSL 3.0 | ✅ | Test certificates |
| Java 21, Gradle | ✅ | — |
| Android SDK, Kotlin compiler, adb | ❌ | **Android app cannot be built here** |
| Windows target, WebView2, Tauri crates | ❌ | **Desktop app cannot be built or packaged here** |
| Network (npm, crates.io, Maven) | ❌ | No new dependencies can be installed |

## Required on a developer machine
* Windows 11, Node 20+, Rust stable 1.87+ (MSVC toolchain), and the [Tauri 2 prerequisites](https://v2.tauri.app/start/prerequisites/) (WebView2 and the VS C++ build tools).
* Android Studio (latest stable) with SDK 35, JDK 17+, and a phone on Android 8.0+ with developer options enabled for USB.
* Android platform-tools on PATH, for USB mode.

Exact AGP, Kotlin, Compose BOM, CameraX and Tauri versions must be pinned after checking compatibility on that machine. They weren't pinned here because nothing could be resolved.

## Commands
```bash
./scripts/test-all.sh            # everything runnable without Android/Windows
cd communication/reference && npm i && npm test
cd crates/zentra-core && cargo test && cargo clippy --all-targets -- -D warnings
cd desktop && npm i && npm run tauri dev
```
