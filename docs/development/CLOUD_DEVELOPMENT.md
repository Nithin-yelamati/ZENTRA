# Cloud development (Codespaces and GitHub Actions)

You can work on ZENTRA from a browser with no local setup. Codespaces handles everyday TypeScript, Rust and UI work. GitHub Actions handles the heavy Android and Windows builds.

## Open in Codespaces
On the repo page, click **Code → Codespaces → Create codespace on main**. The first start takes a few minutes while it installs dependencies (`postCreateCommand`). Later starts are fast.

The environment (`.devcontainer/devcontainer.json`):
* Node 22 and TypeScript (Microsoft's `typescript-node` image, Debian bookworm, which includes OpenSSL)
* Rust stable, minimal profile, plus rustfmt and clippy
* The rust-analyzer, Tailwind CSS and TOML extensions
* No Android SDK, Windows toolchain or paid services, so it fits the free 2-core / 4 GB machine

### What you can do in Codespaces
| Task | Command |
|---|---|
| Run every runnable test suite | `./scripts/test-all.sh` |
| Protocol tests only | `cd communication/reference && npm test` |
| Rust core | `cd crates/zentra-core && cargo test && cargo clippy --all-targets -- -D warnings && cargo fmt --check` |
| Desktop UI in the browser | `cd desktop && npm run dev`, then open the forwarded port 1420. It shows the honest "browser preview / service not running" state, because the Tauri runtime can't run in a codespace |
| Desktop typecheck and production build | `cd desktop && npm run build` |

### What you can't do in Codespaces
* **Run the Tauri desktop window.** Tauri needs a desktop OS with a webview, and the Windows build needs Windows. Use the *Windows desktop build* workflow.
* **Build or run the Android app.** See below.
* **Talk to a real phone.** A codespace is a cloud VM, not on your home network, so LAN discovery and USB are impossible there. Real-device testing needs your laptop.

## Android: SDK and JDK requirements
Kept out of the codespace on purpose: the SDK plus emulator images add several GB.

| Requirement | Version | Where it comes from |
|---|---|---|
| JDK | 17 (Temurin) | `actions/setup-java` in CI. Android Studio bundles its own |
| Android SDK platform | 35 (targetSdk), minSdk 26 | Preinstalled on GitHub's `ubuntu-latest` runners (`ANDROID_HOME`) |
| Build tools / Gradle | Via the Gradle wrapper committed with the project | `./gradlew` |
| Test device | Any phone on Android 8.0+ (your Vivo S1 Pro on Android 12 works) | Install the debug APK from the CI artifact |

How to work on Android without Android Studio:
1. Edit Kotlin in Codespaces. You get syntax help, but no Android code completion without the SDK.
2. Push. The **Android build** workflow runs the unit tests and builds a debug APK.
3. Download `zentra-debug-apk` from the workflow run's **Artifacts** section and install it on the phone.

If you later want the SDK inside a codespace anyway, add it as an opt-in second config (`.devcontainer/android/devcontainer.json`) rather than making the default environment heavy.

## CI workflows
| Workflow | Runner | Runs today |
|---|---|---|
| `protocol.yml` | ubuntu | Typecheck, 16 tests, and a check that the test vectors are up to date |
| `rust-core.yml` | ubuntu + windows | `cargo fmt --check`, clippy with `-D warnings`, 16 tests |
| `desktop-ui.yml` | ubuntu | `tsc` + `vite build` of the React UI |
| `android.yml` | ubuntu | Kotlin protocol unit tests, then debug and release APKs (artifact `zentra-android-apks`) |
| `windows-desktop.yml` | windows | Controls unit tests, then the Tauri NSIS installer (artifact `zentra-windows-installer`) |
| `interop.yml` | ubuntu | zentra-link fmt, clippy and tests, then the real Rust server paired with the TypeScript reference client and the Kotlin phone client |
| `release.yml` | ubuntu + windows | On a `v*` tag: builds the APK and installer and attaches them to a GitHub Release |

All workflows use `permissions: contents: read`, need no secrets, and are free on public repositories.
