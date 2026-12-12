# Troubleshooting

## My phone doesn't show up
* Both devices must be on the **same network**. Guest networks and some mesh routers use *client isolation*, which blocks devices from seeing each other. Try your main network, or USB.
* Windows must treat your Wi-Fi as a **Private** network (Settings → Network & internet → Wi-Fi → your network). Public networks block discovery.
* The ZENTRA app on the phone must be open, with its notification showing.
* If discovery still fails, use **Add by IP address**. The phone shows its address on the ZENTRA home screen.

## The pairing codes don't match
Don't pair. Mismatched codes mean something between your devices is interfering, or you connected to a different device. Cancel on both screens, check you picked the right phone, and try again. After 5 failed attempts, pairing pauses for 10 minutes.

## The camera stops when the screen turns off
Many phones (including Vivo, Xiaomi and Oppo) limit background camera use. Keep the phone plugged in, let ZENTRA keep the screen on (dimmed), and turn off battery optimisation for ZENTRA in Android settings.

## ZENTRA doesn't appear as a camera in Zoom or Teams
That needs the optional virtual camera component, which works on Windows 11 only. The built-in preview window works on any Windows version.

## CPU temperature says "Not supported"
Most Windows PCs don't expose a temperature sensor to normal apps. ZENTRA shows a temperature only when it can read a real value.
