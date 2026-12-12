# Implementation Checklist

Legend: ✅ implemented and tested · 🟡 written but not built or run · ⬜ not started.
Per rule 15, nothing is marked ✅ without passing tests.

## Phase 1 — Research and architecture
- ✅ Environment inspected (`ENVIRONMENT.md`)
- ✅ Architecture, decisions, risks, threat model, protocol spec
- ✅ Monorepo structure
- ⬜ Verify Android Gradle/AGP/Compose BOM and Tauri 2 versions on a networked dev machine
- 🟡 Codespaces dev container and CI workflows added (`docs/development/CLOUD_DEVELOPMENT.md`). See the Actions tab for actual run results

## Phase 2 — Design system
- ✅ Colour, type, radius, spacing and shadow tokens (light and dark)
- ✅ Mark, Button, ButtonLink, Card, StatusPill, PageHeader, Dialog, sidebar shell (drawer below 768 px)
- ✅ Theme persistence (localStorage in WebView. Moves to the SQLite settings table once Tauri is wired up)
- ✅ Responsive dashboard with honest empty and "runtime unavailable" states, screenshot-checked at 1440, 1024 and 390 px
- ⬜ Compose theme mirroring the tokens (`android/core/.../theme`)
- 🟡 Lucide icons: the preview uses the same Lucide set through `react-icons/lu`, because `lucide-react` couldn't be installed offline. Swap steps are in `desktop/README.md`
- ⬜ UI component tests (Vitest + Testing Library: needs a networked install)
- ⬜ TypeScript typecheck of `desktop/` (needs `@types/react`, which isn't available offline. Built with esbuild, which strips types without checking them)

## Phase 3 — Communication foundation
- ✅ Protocol v1 spec
- ✅ Reference pairing over real mutual TLS + WebSocket: happy path, MITM detection, user rejection, commitment tampering, out-of-order messages, rate limiting, timeout
- ✅ Pinning, unknown-cert rejection, revocation
- ✅ Envelope validator from `messages.json`
- ✅ Conformance test vectors (`protocol/test-vectors.json`)
- ⬜ Kotlin implementation in `android/core` (Ktor CIO server, NsdManager, Keystore identity) that must pass the vectors
- ⬜ Rust client in `src-tauri` (tokio-tungstenite + rustls with a custom verifier, mdns-sd)
- ⬜ Reconnection with backoff (1, 2, 4 … 30 s) and the device-offline state

## Phase 4 — PC Control Panel
- ✅ `zentra_core::command`: allowlisted app launch and macros, volume/media validation
- ✅ `zentra_core::ratelimit`
- ⬜ `platform::windows`: sysinfo, Core Audio volume, SMTC media, CreateProcessW
- ⬜ Temperature: show "Not supported" unless a real sensor responds
- ⬜ Android widget grid (rearrangeable, portrait and landscape), layouts saved in Room

## Phase 5 — Personal Cloud
- ✅ `zentra_core::path_guard` (traversal, reserved names, limits)
- ✅ `zentra_core::transfer`: chunk manifest, resume offset, out-of-order and overlap rejection
- ⬜ Android SAF tree picker, staging and commit, listing pagination, thumbnails
- ⬜ Desktop file browser UI with progress, resume and confirm-before-delete
- ⬜ Photo backup. **Open question:** source device (another phone? the PC?) to be decided with the user

## Phase 6 — Security Camera
- ⬜ CameraX Preview + ImageAnalysis (motion) + Recorder, with use-case combination fallback (R4)
- ⬜ Motion detection: downscaled luma frame differencing with a configurable threshold, plus tests on recorded clips
- ⬜ MediaCodec H.264 stream, WebCodecs viewer, snapshot, recording list
- ⬜ FGS type `camera`, persistent recording indicator

## Phase 7 — Wireless Webcam
- ⬜ Low-latency stream profile, latency measurement (pts vs. receive time)
- ⬜ Desktop preview window
- ⬜ `zentra-vcam` MF virtual camera (Windows 11) as a separate component

## Phase 8 — Testing and optimization
- ⬜ Device matrix (Android 8, 10, 12, 14; 2 GB and 4 GB RAM)
- ⬜ Profiling (Android Studio profiler, Windows perf counters). No numbers published until measured

## Phase 9 — Release
- ⬜ Signed APK (GitHub Actions), Tauri NSIS/MSI installer, release notes, screenshots of the real app
