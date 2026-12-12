# Architecture Decision Records

## ADR-001 — Android is the server; the desktop is always the client *(superseded for V1 by ADR-010)*
**Context:** Three of the four modules expose phone hardware. Windows prompts for firewall access whenever an app listens on an inbound port.
**Decision:** The phone listens and the desktop dials out. PC Control reuses the same socket in the opposite direction.
**Consequences:** No inbound port on the PC. A phone can serve several paired PCs. The phone must keep a foreground service running while it is in use.

## ADR-002 — Mutual TLS 1.3 with pinned self-signed certificates
**Context:** We need authenticated, encrypted LAN traffic with no CA and no internet. Rolling our own transport crypto is a known source of bugs.
**Decision:** Each install generates an ECDSA P-256 identity certificate. After pairing, each side pins the peer's SHA-256 certificate fingerprint and both require mutual TLS. Implementations: rustls on the desktop and JSSE/Conscrypt on Android.
**Consequences:** Encryption, integrity and replay protection come from TLS. ZENTRA's own crypto is limited to the pairing ceremony (ADR-003).

## ADR-003 — Pairing with a short authentication string (numeric comparison and commitment)
**Context:** On first contact neither side can verify the other's certificate. Sharing a Wi-Fi network does not imply trust.
**Decision:** Over an unpinned TLS connection, the two sides run a commit-then-reveal nonce exchange bound to **both certificate fingerprints as each side sees them**. Both devices display a 6-digit code, and the user confirms on **both** devices that the codes match. A man-in-the-middle produces mismatched codes. The commitment stops an attacker from grinding nonces, which caps their success rate at 10⁻⁶ per attempt. Attempts are rate-limited to 5 per 10 minutes.
**Alternatives rejected:**
* Typing the code on one side only: a MITM can complete the other side's session.
* A static PIN printed in the app: brute-forceable offline.
* QR code only: a fine *additional* method later, but tablets mounted on walls may not be able to scan.

## ADR-004 — H.264 over WebSocket, decoded with WebCodecs
**Context:** We need efficient streaming with no extra native decoder dependency. Tauri on Windows uses WebView2 (Chromium), which ships `VideoDecoder`.
**Decision:** Android hardware-encodes with `MediaCodec` from a CameraX surface. Annex-B NAL units go out in binary WebSocket frames, and the desktop decodes with WebCodecs and renders to a canvas. MJPEG is a fallback for devices whose encoder fails.
**Consequences:** Low CPU use on both ends. The virtual camera (ADR-006) needs decoded frames from the Rust side, so `zentra-vcam` decodes with Media Foundation's H.264 decoder.

## ADR-005 — SAF tree plus a staging area for file transfers
**Context:** Storage Access Framework (SAF) providers do not reliably support append or random-access writes, and resumable uploads need random access.
**Decision:** Chunks are written to an app-private staging file, keyed by upload ID with a SHA-256 manifest. On completion the file is verified and copied into the user-selected SAF tree. Remote paths are logical, relative paths, validated segment by segment.
**Consequences:** Uploads resume reliably. A file temporarily needs about twice its size in free space, so the server checks this up front and refuses with `insufficient_storage`.

## ADR-006 — Virtual camera as a separate, opt-in native component
**Decision:** `zentra-vcam` uses `MFCreateVirtualCamera` and works on Windows 11 only. It is shipped and installed separately from the main app, with its own documentation. The main app never reports "webcam connected" unless the virtual camera has actually started and is delivering frames.

## ADR-007 — Security logic in a dependency-free Rust crate
**Decision:** `crates/zentra-core` holds path validation, the command allowlist, envelope validation, rate limiting and the transfer manifest. It uses only `std` and has no Tauri or Windows types, so `cargo test` runs on any platform in CI.

## ADR-008 — minSdk 26 (Android 8.0)
**Context:** We need stable NSD, Keystore-backed TLS keys, `MediaCodec` surface input and modern FGS behaviour.
**Decision:** minSdk 26 and targetSdk 35. This covers the large majority of "old" phones still in use. Android 7 and older are out of scope and documented as unsupported.

## ADR-009 — No mocks in production code paths
**Decision:** The UI reads only from the runtime service. When it has nothing to read, it shows empty, unavailable or error states. Development previews must be visibly labelled `DEV PREVIEW`, and sample data lives only under `desktop/src/dev/` or `tests/`.

## ADR-010 — V1 (PC Control Panel): the PC is the server, the phone connects
**Context:** V1 ships only the PC Control Panel. In this module the phone is the controller and the PC owns everything being controlled. PhoneBox, a mature MIT-licensed project in this space, also puts the server on the computer. With Android as the server, the phone would need a TLS server backed by a Keystore key and would have to keep listening in the background.
**Decision:** The Windows companion (`crates/zentra-link`) listens on TCP 47800 and advertises `_zentra._tcp` over mDNS. The phone dials out with OkHttp. **The pairing protocol is unchanged:** the phone takes the "client" (initiator) role and the PC takes the "server" (responder) role from PROTOCOL.md §4, with the same commitment, SAS and pinning.
**Consequences:**
* Simpler Android code and better battery life. The phone has no listener and connects only while the app is in use.
* Windows asks once for firewall permission. Guidance is to allow private networks only.
* The PC only allows pairing while the user has the *Pair a phone* window open. Otherwise `pair.hello` gets `permission_denied`. This replaces "phone shows pairing mode" from ADR-001.
* The camera, cloud and webcam modules (out of V1 scope) can revisit the direction per module. The protocol is symmetric enough to allow it.

## ADR-011 — rustls with the ring provider
**Decision:** `zentra-link` uses rustls 0.23 with `ring` instead of the default `aws-lc-rs`, so the Windows build needs no CMake or NASM. rustls marks `ring::default_provider` deprecated only because it lacks post-quantum key exchange. TLS 1.3 with classical ECDHE (X25519/P-256) is still used. Revisit when a PQ-capable provider builds cleanly on Windows CI.

## ADR-012 — Phone-side customisation stays on the phone; macros live on the PC
**Decision:** Dashboard layout and custom buttons are stored on the phone (SharedPreferences). Buttons can only trigger fixed actions: media keys, volume steps, mute, or an approved app or macro *by ID*. Macros, including key combinations, are created and approved on the PC and validated by `zentra_core::command::Policy`. A compromised or stolen phone therefore can't make the PC press arbitrary keys or run arbitrary programs.
