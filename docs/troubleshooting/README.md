# Troubleshooting

## The phone doesn't list my PC
* Both devices must be on the **same network**. Guest Wi-Fi and some mesh routers use *client isolation*, which blocks devices from seeing each other. Use your main network.
* Windows must treat your Wi-Fi as **Private** (Settings → Network & internet → Wi-Fi → your network).
* ZENTRA must be running on the PC: check for its tray icon.
* Type the address instead. The PC shows it in **Pair a phone** and under Settings → Connection (for example `192.168.1.20:47800`).

## "Can't reach the PC"
* Windows Firewall may be blocking ZENTRA. Open *Allow an app through Windows Firewall* and make sure **ZENTRA** is ticked for **Private**.
* A VPN on the PC or phone can route local traffic away. Pause it and try again.

## "Pairing is off on this PC"
Pairing only works while **Pair a phone** is open on the PC. Open it, then tap the PC on your phone again.

## The pairing codes don't match
Don't pair. Mismatched codes mean something between your devices is interfering, or you picked a different PC. Cancel on both screens and try again. After 5 failed attempts, pairing pauses for 10 minutes.

## "This PC removed your phone"
The phone was removed under **Phones** on the PC, or the PC's ZENTRA data was reset. Pair again from the phone's Settings → **Pair a different PC**.

## "This isn't the PC you paired with"
The PC's certificate changed. This happens if ZENTRA was reinstalled with its data deleted, or something on the network is impersonating the PC. If you reinstalled, forget the PC on the phone and pair again.

## Volume shows "—"
The PC has no active audio output device (for example, headphones unplugged on a desktop with no speakers). Volume control comes back when Windows has an output device.

## A media key or macro key press did nothing
Windows blocks simulated key presses while a program running **as administrator** has focus. Switch to another window and try again. Media keys work only with apps that respond to them.

## An app shortcut fails
The program may have moved or been uninstalled. On the PC, go to **Apps**, remove it and approve it again.

## The phone disconnects when I leave the app
That's intentional, to save battery. ZENTRA disconnects 30 s after you switch away, and reconnects when you return.
