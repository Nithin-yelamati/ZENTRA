import type { ReactNode } from "react";
import { LuInfo, LuCpu, LuMemoryStick, LuHardDrive, LuArrowDownUp, LuVolume2, LuVolumeX } from "react-icons/lu";
import { ButtonLink, Card, Mark, PageHeader, StatusPill } from "../components/ui";
import { bytes, type Stats } from "../services/runtime";
import { useStats, type RuntimeData } from "../hooks/useRuntime";

export function ServiceBanner({ rt }: { rt: RuntimeData }) {
  if (!rt.available) {
    return (
      <Banner tone="info" title="Browser preview">
        The ZENTRA desktop service isn't running. This window is a browser preview, so it can't pair or show live stats.
      </Banner>
    );
  }
  if (rt.status?.error) {
    return <Banner tone="error" title="ZENTRA couldn't start its connection service">{rt.status.error}</Banner>;
  }
  return null;
}

function Banner({ tone, title, children }: { tone: "info" | "error"; title: string; children: ReactNode }) {
  return (
    <div role="status" className={`mb-6 flex items-start gap-3 rounded-card border px-4 py-3 ${tone === "error" ? "border-bad/40 bg-bad/5" : "border-line bg-sunken"}`}>
      <LuInfo className={`mt-0.5 shrink-0 ${tone === "error" ? "text-bad" : "text-ink-2"}`} size={17} />
      <div className="text-[13px]"><p className="font-semibold text-ink">{title}</p><p className="text-ink-2">{children}</p></div>
    </div>
  );
}

function Meter({ value, color }: { value: number; color: string }) {
  return (
    <div className="mt-3 h-2 overflow-hidden rounded-full bg-sunken" role="meter" aria-valuenow={Math.round(value)} aria-valuemin={0} aria-valuemax={100}>
      <div className={`h-full rounded-full ${color} transition-[width] duration-500`} style={{ width: `${Math.min(100, Math.max(0, value))}%` }} />
    </div>
  );
}

function Stat({ icon, label, value, sub, pct, color, tint }: { icon: ReactNode; label: string; value: string; sub?: string; pct?: number; color: string; tint: string }) {
  return (
    <Card className="p-4">
      <div className="flex items-center gap-2 text-[13px] font-medium text-ink-2">
        <span className={`grid size-7 place-items-center rounded-[9px] ${tint}`}>{icon}</span>{label}
      </div>
      <p className="mt-3 font-display text-[26px] font-semibold leading-none tabular-nums text-ink">{value}</p>
      {sub && <p className="mt-1 text-xs text-ink-3 tabular-nums">{sub}</p>}
      {pct !== undefined && <Meter value={pct} color={color} />}
    </Card>
  );
}

function LiveStats({ s }: { s: Stats }) {
  const ramPct = (s.ramUsed / s.ramTotal) * 100;
  const total = s.disks.reduce((a, d) => a + d.total, 0);
  const free = s.disks.reduce((a, d) => a + d.free, 0);
  return (
    <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
      <Stat icon={<LuCpu size={15} className="text-blue" />} tint="bg-blue-soft" label="CPU" value={`${s.cpu.toFixed(0)}%`} pct={s.cpu} color="bg-blue" />
      <Stat icon={<LuMemoryStick size={15} className="text-violet" />} tint="bg-violet-soft" label="Memory" value={`${ramPct.toFixed(0)}%`} sub={`${bytes(s.ramUsed)} of ${bytes(s.ramTotal)}`} pct={ramPct} color="bg-violet" />
      <Stat icon={<LuHardDrive size={15} className="text-teal" />} tint="bg-teal-soft" label="Storage free" value={bytes(free)} sub={`of ${bytes(total)} on ${s.disks.length} drive${s.disks.length === 1 ? "" : "s"}`} pct={total ? ((total - free) / total) * 100 : 0} color="bg-teal" />
      <Stat icon={<LuArrowDownUp size={15} className="text-coral" />} tint="bg-coral-soft" label="Network" value={`${bytes(s.netRx)}/s`} sub={`Up ${bytes(s.netTx)}/s`} color="bg-coral" />
      {s.volume !== undefined
        ? <Stat icon={s.muted ? <LuVolumeX size={15} className="text-blue" /> : <LuVolume2 size={15} className="text-blue" />} tint="bg-blue-soft" label="Volume" value={s.muted ? "Muted" : `${s.volume}%`} pct={s.muted ? 0 : s.volume} color="bg-blue" />
        : <Stat icon={<LuVolumeX size={15} className="text-ink-3" />} tint="bg-sunken" label="Volume" value="—" sub="No audio output device" color="bg-blue" />}
    </div>
  );
}

export function Home({ rt }: { rt: RuntimeData }) {
  const stats = useStats(rt.available && !!rt.status?.running);
  const online = rt.devices.filter((d) => d.online);
  return (
    <>
      <PageHeader title="Home" description={rt.status ? `${rt.status.pcName} is ready for your phone.` : undefined}
        actions={rt.status?.running ? <ButtonLink href="#/devices?pair" variant="primary">Pair a phone</ButtonLink> : undefined} />
      <ServiceBanner rt={rt} />

      {rt.status?.running && (
        <section aria-labelledby="pc-h" className="mb-9">
          <h2 id="pc-h" className="mb-3 font-display text-base font-semibold">This PC right now</h2>
          {stats ? <LiveStats s={stats} /> : <p className="text-[13px] text-ink-3">Reading system stats…</p>}
          <p className="mt-2 text-xs text-ink-3">Your phone sees these same numbers once it's connected.</p>
        </section>
      )}

      <section aria-labelledby="ph-h" className="mb-9">
        <h2 id="ph-h" className="mb-3 font-display text-base font-semibold">Phones</h2>
        {rt.devices.length === 0 ? (
          <Card className="flex flex-col items-start gap-4 p-6 sm:flex-row sm:items-center">
            <Mark size={34} dim />
            <div className="flex-1">
              <p className="font-semibold">No phone paired yet</p>
              <p className="text-[13px] text-ink-2">Install ZENTRA on your Android phone, connect it to the same Wi-Fi, then pair. You'll compare a 6-digit code on both screens.</p>
            </div>
            {rt.status?.running && <ButtonLink href="#/devices?pair" variant="primary">Pair a phone</ButtonLink>}
          </Card>
        ) : (
          <div className="grid gap-2 md:grid-cols-2">
            {rt.devices.map((d) => (
              <a key={d.fingerprint} href="#/devices" className="flex items-center gap-3 rounded-card border border-line bg-surface px-4 py-3 hover:bg-sunken">
                <Mark size={26} dim={!d.online} />
                <span className="flex-1 truncate font-semibold">{d.name}</span>
                <StatusPill status={d.online ? "online" : "offline"} />
              </a>
            ))}
          </div>
        )}
        {online.length > 0 && <p className="mt-2 text-xs text-ink-3">{online.length} connected now.</p>}
      </section>

      <section aria-labelledby="act-h">
        <h2 id="act-h" className="mb-3 font-display text-base font-semibold">Recent activity</h2>
        {rt.activity.length === 0 ? (
          <p className="rounded-card border border-dashed border-line px-4 py-6 text-center text-[13px] text-ink-3">Pairings, connections and commands from your phone will be listed here.</p>
        ) : (
          <ul className="divide-y divide-line rounded-card border border-line bg-surface">
            {rt.activity.slice(0, 10).map((a, i) => (
              <li key={`${a.at}-${i}`} className="flex justify-between gap-4 px-4 py-2.5 text-[13px]">
                <span className={a.kind === "error" ? "text-bad" : "text-ink"}>{a.text}</span>
                <time className="shrink-0 text-ink-3" dateTime={new Date(a.at).toISOString()}>{new Date(a.at).toLocaleTimeString()}</time>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
