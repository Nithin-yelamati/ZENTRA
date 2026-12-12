import type { ReactElement } from "react";
import { LuMonitor, LuMoon, LuSun } from "react-icons/lu";
import { Card, PageHeader } from "../components/ui";
import type { RuntimeData } from "../hooks/useRuntime";
import type { ThemePref } from "../hooks/useTheme";

export function Settings({ rt, theme, setTheme }: { rt: RuntimeData; theme: ThemePref; setTheme: (t: ThemePref) => void }) {
  const opts: Array<[ThemePref, string, ReactElement]> = [["light", "Light", <LuSun size={16} />], ["dark", "Dark", <LuMoon size={16} />], ["system", "Match Windows", <LuMonitor size={16} />]];
  const s = rt.status;
  return (
    <>
      <PageHeader title="Settings" />
      <div className="space-y-4">
        <Card className="p-5">
          <p className="font-semibold">Appearance</p>
          <p className="text-[13px] text-ink-2">Remembered next time you open ZENTRA.</p>
          <div role="radiogroup" aria-label="Theme" className="mt-4 inline-flex flex-wrap rounded-[12px] bg-sunken p-1">
            {opts.map(([v, label, icon]) => (
              <button key={v} role="radio" aria-checked={theme === v} onClick={() => setTheme(v)}
                className={`flex h-8 items-center gap-2 rounded-[9px] px-3 text-[13px] font-medium ${theme === v ? "bg-surface text-ink shadow-[0_1px_2px_rgb(23_32_51/0.1)]" : "text-ink-2 hover:text-ink"}`}>{icon}{label}</button>
            ))}
          </div>
        </Card>
        <Card className="p-5">
          <p className="font-semibold">Connection</p>
          {s ? (
            <dl className="mt-3 grid grid-cols-[max-content_1fr] gap-x-6 gap-y-2 text-[13px]">
              <dt className="text-ink-3">PC name</dt><dd>{s.pcName}</dd>
              <dt className="text-ink-3">Port</dt><dd className="tabular-nums">{s.port}</dd>
              <dt className="text-ink-3">Addresses</dt><dd>{s.addresses.length ? s.addresses.join(", ") : "No network connection"}</dd>
              <dt className="text-ink-3">PC ID</dt><dd className="tabular-nums">{s.deviceId}</dd>
            </dl>
          ) : <p className="mt-1 text-[13px] text-ink-2">Available in the ZENTRA desktop app.</p>}
          <p className="mt-4 text-xs text-ink-3">The first time ZENTRA runs, Windows asks whether to allow it on networks. Allow private networks only. Closing this window keeps ZENTRA running in the system tray; quit it from the tray icon.</p>
        </Card>
      </div>
    </>
  );
}

export function Help() {
  const items: Array<[string, string]> = [
    ["Connect your phone", "Install the ZENTRA app on your Android phone (Android 8.0 or newer) and join the same Wi-Fi as this PC. On the PC, choose Pair a phone. On the phone, pick this PC from the list, or type the address shown in the pairing window."],
    ["Compare the code", "Both screens show a 6-digit code. Confirm on both only if they match. Different codes mean another device is in the middle, so cancel."],
    ["Phone can't find the PC", "Make sure your Wi-Fi is set to Private in Windows settings, and that guest Wi-Fi or client isolation isn't on. You can always connect by typing the address."],
    ["A key press or media control did nothing", "Windows blocks simulated keys while an app running as administrator is in front. Switch to another window and try again."],
    ["Remove a phone", "Go to Phones and choose Remove. It's disconnected immediately and must pair again to reconnect."],
  ];
  return (
    <>
      <PageHeader title="Help" />
      <div className="space-y-3">
        {items.map(([t, b]) => (
          <Card key={t} className="p-4"><p className="font-semibold">{t}</p><p className="mt-1 max-w-[72ch] text-[13px] text-ink-2">{b}</p></Card>
        ))}
      </div>
    </>
  );
}
