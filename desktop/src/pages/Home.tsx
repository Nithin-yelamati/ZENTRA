import { useState } from "react";
import { LuWifi, LuUsb, LuShieldCheck, LuSmartphone, LuInfo } from "react-icons/lu";
import { Button, ButtonLink, Card, Dialog, Mark, PageHeader, StatusPill } from "../components/ui";
import { MODULES, accentClasses } from "../modules/registry";
import { runtime, type Device } from "../services/runtime";
import type { RuntimeData } from "../hooks/useRuntime";

export function RuntimeBanner({ data }: { data: RuntimeData }) {
  if (data.state.kind === "ready") return null;
  const isError = data.state.kind === "error";
  return (
    <div role="status" className={`mb-6 flex items-start gap-3 rounded-card border px-4 py-3 ${isError ? "border-bad/40 bg-bad/5" : "border-line bg-sunken"}`}>
      <LuInfo className={`mt-0.5 shrink-0 ${isError ? "text-bad" : "text-ink-2"}`} size={17} />
      <div className="text-[13px]">
        <p className="font-semibold text-ink">{isError ? "The desktop service reported an error" : "Browser preview"}</p>
        <p className="text-ink-2">{data.state.kind === "error" ? data.state.message : data.state.kind === "unavailable" ? data.state.reason : ""}</p>
      </div>
    </div>
  );
}

export function usePairAction(data: RuntimeData) {
  const [dialog, setDialog] = useState<string | null>(null);
  const start = async () => {
    if (data.state.kind !== "ready") {
      setDialog("Pairing needs the ZENTRA desktop app. Open ZENTRA from the Start menu, then pair from there.");
      return;
    }
    try { await runtime.startDiscovery(); }
    catch (e) { setDialog(`Couldn't start searching for devices: ${String(e)}`); }
  };
  const node = <Dialog open={dialog !== null} onClose={() => setDialog(null)} title="Pair a device">{dialog}</Dialog>;
  return { start, node };
}

function PairPanel({ onPair }: { onPair: () => void }) {
  const steps = [
    { icon: <LuSmartphone size={18} />, title: "Install ZENTRA on the phone", body: "Any Android 8.0 or newer phone or tablet works." },
    { icon: <LuWifi size={18} />, title: "Connect both devices", body: "Join the same Wi-Fi, or plug in a USB cable with USB debugging on." },
    { icon: <LuShieldCheck size={18} />, title: "Compare the 6-digit code", body: "Both screens show a code. Pair only if they match." },
  ];
  return (
    <section className="rounded-panel border border-line bg-surface p-6 shadow-panel md:p-8">
      <div className="flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
        <div className="max-w-[44ch]">
          <h2 className="font-display text-[22px] font-semibold leading-snug">Pair your first device</h2>
          <p className="mt-1.5 text-ink-2">Give an old phone a new job. Nothing connects until you confirm the pairing code on both screens.</p>
          <div className="mt-5 flex flex-wrap gap-2">
            <Button variant="primary" onClick={onPair}>Pair a device</Button>
            <ButtonLink href="#/help" variant="ghost">How pairing works</ButtonLink>
          </div>
        </div>
        <ol className="grid gap-3 sm:grid-cols-3 lg:max-w-[620px] lg:flex-1">
          {steps.map((s, i) => (
            <li key={s.title} className="rounded-card bg-sunken p-4">
              <div className="flex items-center gap-2 text-blue">
                <span className="grid size-6 place-items-center rounded-full bg-blue text-xs font-bold text-white">{i + 1}</span>
                {s.icon}
              </div>
              <p className="mt-3 text-[13.5px] font-semibold text-ink">{s.title}</p>
              <p className="mt-0.5 text-[13px] leading-snug text-ink-2">{s.body}</p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}

function DeviceRow({ d }: { d: Device }) {
  return (
    <a href="#/devices" className="flex items-center gap-4 rounded-card border border-line bg-surface px-4 py-3 hover:bg-sunken">
      <Mark size={30} active={d.modules} />
      <div className="min-w-0 flex-1">
        <p className="truncate font-semibold">{d.name}</p>
        <p className="flex items-center gap-1.5 text-[13px] text-ink-3">
          Android {d.androidVersion}
          {d.transport === "usb" ? <LuUsb size={13} aria-label="USB" /> : <LuWifi size={13} aria-label="Wi-Fi" />}
        </p>
      </div>
      <StatusPill status={d.status} />
    </a>
  );
}

export function Home({ data }: { data: RuntimeData }) {
  const pair = usePairAction(data);
  const online = data.devices.filter((d) => d.status === "online");
  return (
    <>
      <PageHeader title="Home" description={data.devices.length ? `${online.length} of ${data.devices.length} paired devices connected.` : undefined} />
      <RuntimeBanner data={data} />

      {data.devices.length === 0 ? (
        <PairPanel onPair={pair.start} />
      ) : (
        <section aria-labelledby="dev-h">
          <div className="mb-3 flex items-center justify-between">
            <h2 id="dev-h" className="font-display text-base font-semibold">Devices</h2>
            <Button onClick={pair.start}>Pair another</Button>
          </div>
          <div className="grid gap-2 lg:grid-cols-2">{data.devices.map((d) => <DeviceRow key={d.id} d={d} />)}</div>
        </section>
      )}

      <section aria-labelledby="mod-h" className="mt-9">
        <h2 id="mod-h" className="mb-3 font-display text-base font-semibold">Modules</h2>
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {MODULES.map((m) => {
            const a = accentClasses[m.accent];
            const ready = online.some((d) => d.modules.includes(m.id));
            return (
              <a key={m.id} href={`#/module/${m.id}`} className="group">
                <Card className="flex h-full flex-col p-4 transition-colors group-hover:border-ink-3/40">
                  <div className={`grid size-10 place-items-center rounded-[12px] ${a.soft}`}>
                    <m.icon size={20} className={a.fg} />
                  </div>
                  <p className="mt-4 font-semibold">{m.name}</p>
                  <p className="mt-1 flex-1 text-[13px] leading-snug text-ink-2">{m.summary}</p>
                  <p className="mt-4 flex items-center gap-1.5 text-xs text-ink-3">
                    <span className={`size-1.5 rounded-full ${ready ? a.dot : "bg-ink-3/50"}`} />
                    {ready ? "Ready on a connected device" : "Needs a connected device"}
                  </p>
                </Card>
              </a>
            );
          })}
        </div>
      </section>

      <section aria-labelledby="act-h" className="mt-9">
        <h2 id="act-h" className="mb-3 font-display text-base font-semibold">Recent activity</h2>
        {data.activity.length === 0 ? (
          <p className="rounded-card border border-dashed border-line px-4 py-6 text-center text-[13px] text-ink-3">
            Pairings, connections and errors will be listed here.
          </p>
        ) : (
          <ul className="divide-y divide-line rounded-card border border-line bg-surface">
            {data.activity.slice(0, 8).map((a) => (
              <li key={a.at + a.text} className="flex justify-between gap-4 px-4 py-2.5 text-[13px]">
                <span className={a.kind === "error" ? "text-bad" : "text-ink"}>{a.text}</span>
                <time className="shrink-0 text-ink-3" dateTime={new Date(a.at).toISOString()}>{new Date(a.at).toLocaleTimeString()}</time>
              </li>
            ))}
          </ul>
        )}
      </section>
      {pair.node}
    </>
  );
}
