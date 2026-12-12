## ZENTRA V1: your phone as a PC control panel

**Downloads:** `…-windows-setup.exe` for Windows 10/11 (installs per user, no admin rights needed) and `…-android.apk` for Android 8.0 or newer.

### What's included
- Live CPU, memory, storage and network stats on your phone
- Volume slider, steps and mute, plus media play/pause, next, previous and stop
- Shortcuts for apps you approve on the PC
- Macros created on the PC: volume, media, open app, key combinations, waits
- Custom buttons on the phone, a reorderable dashboard, and light and dark themes
- Secure pairing with a 6-digit code compared on both screens, mutual TLS and certificate pinning
- Automatic reconnection, phone management and revocation on the PC, and a system tray icon

### Before you install
- **Beta:** CI tests the connection and security end to end, but hardware testing on real devices is still in progress ([test plan](https://github.com/Nithin-yelamati/ZENTRA/blob/main/docs/testing/PHYSICAL_TEST_PLAN.md)).
- The Windows installer isn't code-signed yet, so SmartScreen asks for confirmation (**More info → Run anyway**).
- The APK is signed with a build-machine key. Uninstall the old version before installing a later beta.
- Allow ZENTRA on **private** networks when Windows Firewall asks.

Setup guide: [docs/installation](https://github.com/Nithin-yelamati/ZENTRA/blob/main/docs/installation/README.md)
