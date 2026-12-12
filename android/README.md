# ZENTRA Android (V1: PC Control Panel)

| Module | What it is |
|---|---|
| `protocol/` | Pure Kotlin/JVM: pairing crypto, `PairingClient` state machine, `ZentraLink` (OkHttp mutual-TLS WebSocket client with pinning and reconnection), message models. Unit-tested on the JVM, and interop-tested in CI against the real Rust server (`InteropTest`). |
| `app/` | Jetpack Compose app: Android Keystore identity (`PhoneIdentity`), NSD discovery, pairing dialog, dashboard widgets, custom buttons, settings, light and dark themes. |

minSdk 26 (Android 8.0), targetSdk 35. Build with JDK 17:

```bash
./gradlew :protocol:test            # unit tests (crypto vectors, pairing, messages)
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
```

The Android SDK comes preinstalled on GitHub's Ubuntu runners. Locally, use Android Studio or set `ANDROID_HOME`.

**Release signing:** V1 release APKs are signed with the build machine's debug key so they install directly. Add a real keystore (CI secret) before publishing to a store, or before relying on in-place updates.
