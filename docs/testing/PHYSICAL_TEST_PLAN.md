# Physical test plan: ZENTRA V1

CI verifies the protocol, security logic and builds. These checks need a **real Windows PC and a real Android phone**, because they depend on hardware, Windows APIs, the Android Keystore and your network. Mark each item ✅ or ❌, and note anything odd. Reference setup: Windows 11 laptop and Vivo S1 Pro (Android 12).

## A. Install
- [ ] A1. Windows installer runs without admin rights. ZENTRA opens and the tray icon appears.
- [ ] A2. The firewall prompt appears on first launch. Allowing *Private* works.
- [ ] A3. The APK installs on the phone and opens to *Connect to your PC*.

## B. Discovery and pairing
- [ ] B1. With pairing mode off, the phone lists the PC (mDNS). Tapping it shows *Pairing is off on this PC…*
- [ ] B2. With **Pair a phone** open on the PC, tapping the PC shows a 6-digit code on **both** screens, and the codes are identical.
- [ ] B3. *Codes match* stays disabled for about 2 s on both devices.
- [ ] B4. Confirming on both shows *Paired*. The phone opens the dashboard and the PC lists the phone as *Connected*.
- [ ] B5. Cancelling on either side pairs nothing (check **Phones** on the PC).
- [ ] B6. Manual address entry (`IP:47800`) works when discovery is unavailable.
- [ ] B7. Phone ID in phone Settings = ID shown for the phone on the PC.

## C. Stats (compare with Task Manager)
- [ ] C1. CPU % moves with load and roughly matches Task Manager.
- [ ] C2. Memory used and total match.
- [ ] C3. Each drive's free and total space match File Explorer.
- [ ] C4. Network down and up rates rise during a download.
- [ ] C5. Volume % matches the Windows volume flyout.

## D. Controls
- [ ] D1. The volume slider changes the PC volume. Step buttons change it by about 5%.
- [ ] D2. Mute toggles mute, and the phone shows *Muted*.
- [ ] D3. Play/pause, next and previous work with Spotify or YouTube in a browser.
- [ ] D4. An approved app opens from the phone.
- [ ] D5. A macro with volume + app + key combo (e.g. Win+D) + wait runs in order.
- [ ] D6. Removing an app on the PC removes it from the phone within about 1 s, and dependent macros disappear.
- [ ] D7. Custom buttons: create one for each action type, and each one works.
- [ ] D8. A command while an elevated (administrator) window has focus shows a clear error, not a silent failure.

## E. Connection
- [ ] E1. Turning the phone's Wi-Fi off shows *Reconnecting in N s*. Turning it on reconnects automatically.
- [ ] E2. Quitting ZENTRA on the PC → the phone shows *Reconnecting*. Restarting the PC app reconnects automatically.
- [ ] E3. Leaving the app for over 30 s disconnects (battery). Returning reconnects.
- [ ] E4. **Phones → Remove** on the PC disconnects the phone immediately. The phone says *This PC removed your phone* and can't reconnect without pairing again.
- [ ] E5. Closing the PC window keeps the phone connected (tray). **Quit** from the tray disconnects it.

## F. UI
- [ ] F1. The phone dashboard looks right in portrait and landscape, and on a tablet if available.
- [ ] F2. Reordering and hiding widgets survive an app restart.
- [ ] F3. Light, dark and system themes work and persist on both apps.
- [ ] F4. *Keep screen on while connected* keeps the phone awake only while connected.

Record results in an issue titled "V1 physical test results" with phone model, Android version and Windows build.
