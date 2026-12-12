import { useState, type ReactNode } from "react";
import { LuHouse, LuSmartphone, LuSettings, LuLifeBuoy, LuMenu, LuX } from "react-icons/lu";
import { Mark, StatusPill } from "../components/ui";
import { MODULES, accentClasses } from "../modules/registry";
import type { RuntimeState } from "../services/runtime";

export type Route = "home" | "devices" | "settings" | "help" | `module/${string}`;

function NavItem({ to, current, icon, children, onNavigate }: { to: Route; current: Route; icon: ReactNode; children: ReactNode; onNavigate: () => void }) {
  const active = current === to;
  return (
    <a href={`#/${to}`} onClick={onNavigate} aria-current={active ? "page" : undefined}
      className={`flex h-9 items-center gap-2.5 rounded-control px-2.5 text-[13.5px] font-medium transition-colors ${active ? "bg-surface text-ink shadow-[0_1px_2px_rgb(23_32_51/0.06)] ring-1 ring-line" : "text-ink-2 hover:bg-sunken hover:text-ink"}`}>
      <span className="grid size-5 place-items-center">{icon}</span>
      <span className="truncate">{children}</span>
    </a>
  );
}

export function Shell({ route, runtime, children }: { route: Route; runtime: RuntimeState; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);
  const nav = (
    <nav className="flex h-full flex-col gap-6 p-3" aria-label="Main">
      <a href="#/home" onClick={close} className="flex items-center gap-2.5 px-2 pt-1">
        <Mark size={26} />
        <span className="font-display text-[17px] font-bold tracking-[0.02em]">ZENTRA</span>
      </a>
      <div className="flex flex-col gap-0.5">
        <NavItem to="home" current={route} icon={<LuHouse size={17} />} onNavigate={close}>Home</NavItem>
        <NavItem to="devices" current={route} icon={<LuSmartphone size={17} />} onNavigate={close}>Devices</NavItem>
      </div>
      <div className="flex flex-col gap-0.5">
        <p className="px-2.5 pb-1 text-xs font-medium text-ink-3">Modules</p>
        {MODULES.map((m) => (
          <NavItem key={m.id} to={`module/${m.id}`} current={route} onNavigate={close}
            icon={<m.icon size={17} className={accentClasses[m.accent].fg} />}>{m.name}</NavItem>
        ))}
      </div>
      <div className="mt-auto flex flex-col gap-0.5">
        <NavItem to="settings" current={route} icon={<LuSettings size={17} />} onNavigate={close}>Settings</NavItem>
        <NavItem to="help" current={route} icon={<LuLifeBuoy size={17} />} onNavigate={close}>Help</NavItem>
        <div className="mt-3 flex items-center justify-between rounded-control px-2.5 py-2 text-xs text-ink-3">
          <span>Desktop service</span>
          <StatusPill status={runtime.kind === "ready" ? "online" : runtime.kind === "error" ? "error" : "unavailable"}
            label={runtime.kind === "ready" ? "Running" : undefined} />
        </div>
      </div>
    </nav>
  );

  return (
    <div className="flex h-full">
      <aside className="hidden w-[244px] shrink-0 border-r border-line bg-bg md:block">{nav}</aside>

      {open && (
        <div className="fixed inset-0 z-40 md:hidden" role="dialog" aria-modal="true" aria-label="Navigation">
          <div className="absolute inset-0 bg-[rgb(15_20_32/0.4)]" onClick={close} />
          <aside className="absolute inset-y-0 left-0 w-[264px] border-r border-line bg-bg">{nav}</aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex h-12 items-center gap-2 border-b border-line px-3 md:hidden">
          <button className="grid size-9 place-items-center rounded-control text-ink-2 hover:bg-sunken" onClick={() => setOpen((o) => !o)} aria-label={open ? "Close menu" : "Open menu"}>
            {open ? <LuX size={18} /> : <LuMenu size={18} />}
          </button>
          <Mark size={20} />
          <span className="font-display font-bold tracking-[0.02em]">ZENTRA</span>
        </div>
        <main className="min-w-0 flex-1 overflow-y-auto">
          <div className="mx-auto max-w-[1120px] px-5 py-7 md:px-9 md:py-9">{children}</div>
        </main>
      </div>
    </div>
  );
}
