# Implementation Checklist

Legend: ✅ implemented and tested by automation · 🧪 implemented and built, **needs physical testing** · ⬜ not started.
Per rule 15, ✅ means automated tests exercise it.

## V1: PC Control Panel (current release)

### Communication and security
- ✅ Pairing crypto in TypeScript, Rust and Kotlin, matching the shared vectors
- ✅ PC-side server (`zentra-link`): mutual TLS, SAS responder, pairing only while the PC user enables it, rate limit, timeout, one session at a time, revocation with immediate disconnect
- ✅ Phone-side client (`android/protocol`): pinning trust manager, pairing state machine, commands with acknowledgements, reconnect with backoff
- ✅ Cross-language interop in CI: Rust server ↔ TypeScript reference and ↔ Kotlin client (pair, metrics, config, commands, allowlist refusal, pinned reconnect, wrong-pin rejection)
- ✅ Strict message validation on the PC: unknown types, extra fields and ranges rejected
- 🧪 Android Keystore key used as the TLS client certificate on a real device
- 🧪 mDNS discovery (PC advertises, phone NSD finds it)

### Windows companion
- ✅ Approved apps and macros validated by `zentra-core` (Rust tests on Linux and Windows)
- ✅ Builds into an NSIS installer (about 1.9 MB), with controls unit tests on Windows
- 🧪 Live stats (sysinfo): CPU, RAM, disks, network rates
- 🧪 Volume and mute (Core Audio), media keys and macro key combos (`SendInput`), direct app launch
- 🧪 DPAPI-protected identity, system tray, close-to-tray, single PC UI for pairing, phones, apps and macros
- ✅ Desktop UI typechecks and builds (CI)

### Android app
- ✅ Builds debug and release APKs (minified), and protocol unit tests pass
- 🧪 Connect screen (discovery and manual address), pairing dialog (code arms after 2 s)
- 🧪 Dashboard widgets: CPU, memory, storage, network, volume, media, apps, macros, custom buttons
- 🧪 Editable layout (reorder and hide), custom button editor, light, dark and system themes, keep-screen-on while connected
- 🧪 Reconnection banner, *removed by PC* handling, disconnect after 30 s in the background

### Next
- ⬜ Run `docs/testing/PHYSICAL_TEST_PLAN.md` on Windows 11 + Vivo S1 Pro and fix findings
- ⬜ Release signing: Android keystore secret, Windows code-signing certificate
- ⬜ Android emulator test in CI (Keystore TLS against the Rust server)
- ⬜ Commit `Cargo.lock` for `zentra-link` and `src-tauri` from a networked machine

## Earlier foundation (Phases 1–3)
- ✅ Architecture, decisions (ADR-001…012), risks, threat model, protocol spec, reference implementation, Rust security core, design system
- ⬜ Security Camera, Personal Cloud, Wireless Webcam (out of V1 scope)
