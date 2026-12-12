import { useState, type ReactNode } from "react";
import { LuHouse, LuSmartphone, LuAppWindow, LuZap, LuSettings, LuLifeBuoy, LuMenu, LuX } from "react-icons/lu";
import { Mark, StatusPill } from "../components/ui";
import type { Status } from "../services/runtime";

export type Route = "home" | "devices" | "apps" | "macros" | "settings" | "help";

const NAV: Array<[Route, string, ReactNode]> = [
  ["home", "Home", <LuHouse size={17} />],
  ["devices", "Phones", <LuSmartphone size={17} />],
  ["apps", "Apps", <LuAppWindow size={17} className="text-teal" />],
  ["macros", "Macros", <LuZap size={17} className="text-violet" />],
];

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

export function Shell({ route, status, available, children }: { route: Route; status: Status | null; available: boolean; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);
  const service = !available ? "unavailable" : status?.running ? "online" : status?.error ? "error" : "connecting";
  const nav = (
    <nav className="flex h-full flex-col gap-6 p-3" aria-label="Main">
      <a href="#/home" onClick={close} className="flex items-center gap-2.5 px-2 pt-1">
        <Mark size={26} />
        <span className="font-display text-[17px] font-bold tracking-[0.02em]">ZENTRA</span>
      </a>
      <div className="flex flex-col gap-0.5">
        {NAV.map(([to, label, icon]) => <NavItem key={to} to={to} current={route} icon={icon} onNavigate={close}>{label}</NavItem>)}
      </div>
      <div className="mt-auto flex flex-col gap-0.5">
        <NavItem to="settings" current={route} icon={<LuSettings size={17} />} onNavigate={close}>Settings</NavItem>
        <NavItem to="help" current={route} icon={<LuLifeBuoy size={17} />} onNavigate={close}>Help</NavItem>
        <div className="mt-3 flex items-center justify-between px-2.5 py-2 text-xs text-ink-3">
          <span>Service</span>
          <StatusPill status={service} label={service === "online" ? "Running" : service === "connecting" ? "Starting" : undefined} />
        </div>
      </div>
    </nav>
  );

  return (
    <div className="flex h-full">
      <aside className="hidden w-[232px] shrink-0 border-r border-line bg-bg md:block">{nav}</aside>
      {open && (
        <div className="fixed inset-0 z-40 md:hidden" role="dialog" aria-modal="true" aria-label="Navigation">
          <div className="absolute inset-0 bg-[rgb(15_20_32/0.4)]" onClick={close} />
          <aside className="absolute inset-y-0 left-0 w-[260px] border-r border-line bg-bg">{nav}</aside>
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
          <div className="mx-auto max-w-[1080px] px-5 py-7 md:px-9 md:py-9">{children}</div>
        </main>
      </div>
    </div>
  );
}
