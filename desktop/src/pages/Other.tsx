import type { ReactElement } from "react";
import { LuMonitor, LuMoon, LuSun, LuTriangleAlert } from "react-icons/lu";
import { Button, ButtonLink, Card, Mark, PageHeader, StatusPill } from "../components/ui";
import { MODULES, accentClasses } from "../modules/registry";
import type { RuntimeData } from "../hooks/useRuntime";
import type { ThemePref } from "../hooks/useTheme";
import { RuntimeBanner, usePairAction } from "./Home";

export function Devices({ data }: { data: RuntimeData }) {
  const pair = usePairAction(data);
  return (
    <>
      <PageHeader title="Devices" description="Phones and tablets you've paired with this PC. Removing one revokes its access immediately."
        actions={<Button variant="primary" onClick={pair.start}>Pair a device</Button>} />
      <RuntimeBanner data={data} />
      {data.devices.length === 0 ? (
        <Card className="p-8 text-center">
          <div className="mx-auto w-fit"><Mark size={36} active={[]} /></div>
          <p className="mt-4 font-semibold">No paired devices</p>
          <p className="mx-auto mt-1 max-w-[44ch] text-[13px] text-ink-2">Being on the same Wi-Fi isn't enough. A device appears here only after you confirm its pairing code.</p>
        </Card>
      ) : (
        <ul className="divide-y divide-line rounded-card border border-line bg-surface">
          {data.devices.map((d) => (
            <li key={d.id} className="flex items-center gap-4 px-4 py-3">
              <Mark size={28} active={d.modules} />
              <div className="flex-1"><p className="font-semibold">{d.name}</p><p className="flex gap-3 text-[13px] text-ink-3"><span>Android {d.androidVersion}</span><span>ID {d.id}</span></p></div>
              <StatusPill status={d.status} />
            </li>
          ))}
        </ul>
      )}
      {pair.node}
    </>
  );
}

export function ModulePage({ id, data }: { id: string; data: RuntimeData }) {
  const m = MODULES.find((x) => x.id === id);
  if (!m) return <PageHeader title="Not found" description="That module doesn't exist." />;
  const a = accentClasses[m.accent];
  const available = data.devices.filter((d) => d.status === "online" && d.modules.includes(m.id));
  return (
    <>
      <div className="flex items-start gap-4">
        <div className={`mt-0.5 grid size-12 shrink-0 place-items-center rounded-[14px] ${a.soft}`}><m.icon size={24} className={a.fg} /></div>
        <PageHeader title={m.name} description={m.summary} />
      </div>
      <RuntimeBanner data={data} />
      {available.length === 0 ? (
        <Card className="p-6">
          <p className="font-semibold">Connect a device to start</p>
          <p className="mt-1 text-[13px] text-ink-2">{m.needs}</p>
          <div className="mt-4"><ButtonLink href="#/devices">Go to devices</ButtonLink></div>
        </Card>
      ) : (
        <Card className="p-6 text-[13px] text-ink-2">{available.length} device(s) ready.</Card>
      )}
      {m.limits && (
        <p className="mt-4 flex max-w-[70ch] items-start gap-2 text-[13px] text-ink-2">
          <LuTriangleAlert size={15} className="mt-0.5 shrink-0 text-warn" /> {m.limits}
        </p>
      )}
    </>
  );
}

export function Settings({ theme, setTheme }: { theme: ThemePref; setTheme: (t: ThemePref) => void }) {
  const opts: Array<[ThemePref, string, ReactElement]> = [
    ["light", "Light", <LuSun size={16} />],
    ["dark", "Dark", <LuMoon size={16} />],
    ["system", "Match Windows", <LuMonitor size={16} />],
  ];
  return (
    <>
      <PageHeader title="Settings" />
      <Card className="p-5">
        <p className="font-semibold">Appearance</p>
        <p className="text-[13px] text-ink-2">Your choice is remembered next time you open ZENTRA.</p>
        <div role="radiogroup" aria-label="Theme" className="mt-4 inline-flex rounded-[12px] bg-sunken p-1">
          {opts.map(([v, label, icon]) => (
            <button key={v} role="radio" aria-checked={theme === v} onClick={() => setTheme(v)}
              className={`flex h-8 items-center gap-2 rounded-[9px] px-3 text-[13px] font-medium ${theme === v ? "bg-surface text-ink shadow-[0_1px_2px_rgb(23_32_51/0.1)]" : "text-ink-2 hover:text-ink"}`}>
              {icon}{label}
            </button>
          ))}
        </div>
      </Card>
    </>
  );
}

export function Help() {
  const topics = [
    ["Installing ZENTRA", "docs/installation/README.md"],
    ["How pairing keeps you safe", "docs/security/THREAT_MODEL.md"],
    ["My phone doesn't show up", "docs/troubleshooting/README.md"],
    ["Architecture", "docs/architecture/ARCHITECTURE.md"],
  ];
  return (
    <>
      <PageHeader title="Help" description="Guides ship with ZENTRA and also live in the project's docs folder." />
      <ul className="divide-y divide-line rounded-card border border-line bg-surface">
        {topics.map(([t, p]) => (
          <li key={p} className="flex items-center justify-between gap-4 px-4 py-3">
            <span className="font-medium">{t}</span><code className="text-xs text-ink-3">{p}</code>
          </li>
        ))}
      </ul>
    </>
  );
}
