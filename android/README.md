# ZENTRA Android

**Status:** not started. This build environment has no Android SDK or Kotlin compiler, so no Android code was written. Unbuildable code would be unverifiable (rule 15).

Planned modules (see `docs/architecture/ARCHITECTURE.md` §2A): `app`, `core`, and `modules/{pc-control,security-camera,personal-cloud,wireless-webcam}`.

First tasks on a machine with Android Studio:
1. Create the Gradle project: minSdk 26, targetSdk 35, Kotlin, Compose BOM, version catalog.
2. `core`: Keystore identity certificate, Ktor CIO TLS server, NsdManager advertiser, pairing state machine.
3. Port the pairing crypto and make it pass `communication/protocol/test-vectors.json` in a JVM unit test.
4. Run the reference desktop client (`communication/reference`) against the phone as an interop test.
