<p align="center"><img src="docs/assets/mark.svg" width="56" alt=""></p>

<h1 align="center">ZENTRA</h1>
<p align="center">Give every device a new purpose.</p>
<p align="center">
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/protocol.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/protocol.yml/badge.svg" alt="Protocol tests"></a>
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/rust-core.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/rust-core.yml/badge.svg" alt="Rust core"></a>
  <a href="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/desktop-ui.yml"><img src="https://github.com/Nithin-yelamati/ZENTRA/actions/workflows/desktop-ui.yml/badge.svg" alt="Desktop UI"></a>
</p>

ZENTRA is an open-source app pair that turns an old Android phone or tablet into something useful for your Windows PC: a control panel, a security camera, a personal file server or a wireless webcam. Everything stays on your local network. There are no accounts and no cloud.

> **Project status: early development (Phase 1–2 of 9).** ZENTRA can't be installed yet. What exists today is the architecture, the security protocol (implemented and tested as a reference), the desktop security core in Rust, and the desktop UI shell. See [the checklist](docs/development/IMPLEMENTATION_CHECKLIST.md) for exactly what is done.

## Modules
| Module | What it does | Platform limits |
|---|---|---|
| **PC Control Panel** | Live CPU, RAM, storage and battery on the phone; volume, media keys, launching apps you've allowed, macros | Temperature shown only where the hardware exposes it |
| **Security Camera** | Live view, recording to the phone, snapshots, motion alerts, multiple cameras | Some phones stop the camera with the screen off |
| **Personal Cloud** | Browse, upload and download files on the phone, with resumable transfers | Uses a folder you pick on the phone, never the whole storage |
| **Wireless Webcam** | Phone camera in a preview window, over Wi-Fi or USB | Appearing as a camera in other apps needs the optional virtual camera (Windows 11 only) |

## How it fits together
```
Windows PC  ── mutual TLS + WebSocket (pinned certificates) ──►  Android phone
(Tauri 2: React UI + Rust)       Wi-Fi LAN or USB (adb forward)    (Kotlin, Compose, CameraX)
```
The phone is the server and the PC always dials out, so no ports open on your PC. Pairing works like Bluetooth: both screens show a 6-digit code, and you confirm they match. Details: [Architecture](docs/architecture/ARCHITECTURE.md) · [Protocol](communication/protocol/PROTOCOL.md) · [Threat model](docs/security/THREAT_MODEL.md).

## Screenshots
Desktop UI shell, with no devices paired. Rendered from the offline browser preview, so it shows the honest "service not running" state.

| Light | Dark |
|---|---|
| ![Home, light](docs/screenshots/home-1440-light.png) | ![Home, dark](docs/screenshots/home-1440-dark.png) |

Screenshots of the full app connected to a phone will replace these once Phases 3–4 are done.

## Repository layout
```
android/            Kotlin app (not yet started; needs Android Studio)
desktop/            Tauri 2 + React + Tailwind UI      ← UI shell built
crates/zentra-core/ Rust security core, std-only       ← built + tested
communication/
  protocol/         Spec, message catalogue, test vectors
  reference/        Executable reference implementation  ← built + tested
docs/               Architecture, security, setup, troubleshooting
scripts/test-all.sh Runs every suite that doesn't need Android or Windows
```

## Developing
Open the repo in **GitHub Codespaces** for a ready-made Node + Rust environment. See [Cloud development](docs/development/CLOUD_DEVELOPMENT.md). For a local setup, see [ENVIRONMENT.md](docs/development/ENVIRONMENT.md). Quick check: `./scripts/test-all.sh`.

## Roadmap
Phase 3 communication (Kotlin + Rust) → Phase 4 PC Control → Phase 5 Personal Cloud → Phase 6 Security Camera → Phase 7 Wireless Webcam → Phase 8 hardening → Phase 9 APK + Windows installer.

## Security
Report vulnerabilities privately, as described in [SECURITY.md](SECURITY.md).

## License
[MIT](LICENSE)
