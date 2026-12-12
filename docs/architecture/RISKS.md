# Technical Risk Register

| # | Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|---|
| R1 | **Windows virtual camera** needs a COM media source DLL and works only on Windows 11. Windows 10 has no supported user-mode API | High | High (webcam module is partial on Win10) | Isolated `zentra-vcam` component (ADR-006). Built-in desktop preview works everywhere. Win10 limitation stated in the UI |
| R2 | **Android background limits** (Doze, OEM task killers on Vivo/Xiaomi/Oppo) stop the server or camera | High | High for Security Camera | Foreground service with correct FGS type, a persistent notification, and in-app battery-optimization guidance. Kept-alive behaviour is never claimed when the OS can kill the app |
| R3 | **Camera stops when the screen is off** on some OEMs, and Android 9+ blocks camera access for apps not in the foreground | Medium | High | Camera FGS started while the app is visible. Documented recommendation: keep the screen on, dimmed, while plugged in. Recording status is reported honestly |
| R4 | **CameraX use-case limits** on LIMITED/LEGACY hardware (Preview + Analysis + VideoCapture together) | Medium | Medium | Query supported combinations. Fall back to Preview + VideoCapture and run motion analysis on the encoder input at lower frequency, or tell the user motion detection is unavailable on this device |
| R5 | **mDNS blocked** by router client isolation or Windows network profile set to Public | Medium | Medium | Manual IP entry, USB via adb, and clear troubleshooting docs |
| R6 | **USB requires adb** and USB debugging. adb binaries are under the Android SDK licence | Certain | Low | Don't bundle adb. Detect it on PATH and give a guided setup |
| R7 | **CPU temperature** is unavailable on most consumer Windows hardware without vendor drivers or admin rights | High | Low | Show "Not supported on this hardware". Never estimate |
| R8 | **SAF performance** is slow for large directories and some providers lack `wa` mode | Medium | Medium | Staging area (ADR-005), paginated listing, thumbnail cache |
| R9 | **Large uploads need 2× free space** during staging | Medium | Low | Pre-flight space check with a clear error |
| R10 | **Low-memory phones** (2 GB RAM) under encode + stream + record at the same time | Medium | Medium | Default to 720p30, adaptive bitrate, limit concurrent modules, handle `onTrimMemory` |
| R11 | **This build environment** has no Android SDK, no Windows target and no network | Certain | High for verification | Security and protocol logic kept in portable code tested here. Android and Tauri builds must happen on a developer machine. See `docs/development/ENVIRONMENT.md` |
| R12 | **Pairing UX**: users may tap "Pair" without comparing codes | Medium | High | The code is shown large on both screens. Confirm stays disabled for 2 s. Copy reads "Only pair if the codes match" |
| R13 | **Scope**: four modules and two native apps is many months of work for one developer | Certain | High | Phased delivery. Each module is independently shippable. v1 can ship with only the modules that are complete |
