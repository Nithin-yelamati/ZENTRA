# Installing ZENTRA V1

You need a Windows 10 or 11 PC and an Android phone or tablet running Android 8.0 or newer, both on the same Wi-Fi network.

## 1. Install on your PC
1. Open the [Releases page](https://github.com/Nithin-yelamati/ZENTRA/releases) and download `ZENTRA-<version>-windows-setup.exe`.
2. Run it. If Windows SmartScreen says *Windows protected your PC*, choose **More info → Run anyway**. The installer isn't code-signed yet, which is why Windows shows this.
3. ZENTRA installs for your user account only, with no admin rights needed, and opens automatically.
4. When **Windows Defender Firewall** asks, allow ZENTRA on **Private networks** only. Phones can't connect without this.
5. Make sure your Wi-Fi is set to **Private** in Windows: Settings → Network & internet → Wi-Fi → your network → Network profile type.

ZENTRA keeps running in the system tray when you close its window. To quit, right-click the tray icon and choose **Quit ZENTRA**.

## 2. Install on your phone
1. On the phone, open the same Releases page and download `ZENTRA-<version>-android.apk`.
2. Open the file. Android asks you to allow installing apps from your browser or file manager. Allow it for this install. You can turn it off again afterwards.
3. Open ZENTRA.

## 3. Pair
1. On the PC, open ZENTRA and choose **Pair a phone**. Pairing is only possible while this window is open.
2. On the phone, your PC appears under *PCs on this network*. Tap it. If it doesn't appear, type the address shown in the PC's pairing window, for example `192.168.1.20:47800`.
3. Both screens show a **6-digit code**. If the codes match, tap **Codes match** on the phone and **Codes match, pair** on the PC. If they differ, cancel on both: something on your network is interfering.
4. The phone opens its dashboard with your PC's live stats.

## 4. Set up shortcuts (optional)
* **Apps:** on the PC, go to **Apps → Approve an app** and pick a program (`.exe`). It appears on the phone straight away.
* **Macros:** on the PC, go to **Macros → New macro** and add steps such as volume, media, open app, key combination or wait. Use **Try it** to test on the PC.
* **Custom buttons:** on the phone, go to the *My buttons* widget → **Add button**, and pick a label, colour and action.
* **Layout:** on the phone, tap the pencil icon to reorder or hide widgets.

## Removing ZENTRA
* **PC:** Settings → Apps → ZENTRA → Uninstall.
* **Phone:** uninstall it like any other app. To revoke a phone without uninstalling, choose **Phones → Remove** on the PC.

## Building from source
See [../development/CLOUD_DEVELOPMENT.md](../development/CLOUD_DEVELOPMENT.md). CI builds both packages on every push. The artifacts are on each workflow run's page.
