import type { ButtonHTMLAttributes, ReactNode } from "react";

const cx = (...c: Array<string | false | null | undefined>) => c.filter(Boolean).join(" ");

/** ZENTRA mark: four rounded tiles in the brand accents. `dim` draws it hollow (nothing connected). */
export function Mark({ size = 28, dim = false }: { size?: number; dim?: boolean }) {
  const tiles: Array<[string, number, number]> = [["#2f6bff", 0, 0], ["#7a5af8", 1, 0], ["#0e9f9a", 0, 1], ["#f2685a", 1, 1]];
  return (
    <svg width={size} height={size} viewBox="0 0 28 28" aria-hidden="true">
      {tiles.map(([color, x, y]) => (
        <rect key={color} x={1 + x * 14} y={1 + y * 14} width={12} height={12} rx={4}
          fill={dim ? "none" : color} stroke={color} strokeWidth={dim ? 1.5 : 0} opacity={dim ? 0.55 : 1} />
      ))}
    </svg>
  );
}

type Variant = "primary" | "secondary" | "ghost" | "danger";
const btnBase = "inline-flex h-9 items-center justify-center gap-2 rounded-control px-3.5 text-[13px] font-semibold transition-colors";
const btnVariant: Record<Variant, string> = {
  primary: "bg-blue text-white hover:bg-[#2559d9]",
  secondary: "border border-line bg-surface text-ink hover:bg-sunken",
  ghost: "text-ink-2 hover:bg-sunken hover:text-ink",
  danger: "border border-line bg-surface text-bad hover:bg-sunken",
};
/** A navigation link styled as a button (never a button nested in a link). */
export function ButtonLink({ href, variant = "secondary", children }: { href: string; variant?: Variant; children: ReactNode }) {
  return <a href={href} className={cx(btnBase, btnVariant[variant])}>{children}</a>;
}
export function Button({ variant = "secondary", className, children, ...rest }: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant }) {
  return (
    <button
      {...rest}
      className={cx(btnBase, btnVariant[variant], "disabled:cursor-not-allowed disabled:opacity-50", className)}
    >
      {children}
    </button>
  );
}

export function Card({ children, className }: { children: ReactNode; className?: string }) {
  return <div className={cx("rounded-card border border-line bg-surface", className)}>{children}</div>;
}

export type Status = "online" | "offline" | "connecting" | "unavailable" | "error";
const STATUS: Record<Status, { label: string; dot: string; text: string }> = {
  online: { label: "Connected", dot: "bg-ok", text: "text-ok" },
  connecting: { label: "Connecting", dot: "bg-warn animate-pulse", text: "text-warn" },
  offline: { label: "Offline", dot: "bg-ink-3", text: "text-ink-3" },
  unavailable: { label: "Not running", dot: "bg-ink-3", text: "text-ink-2" },
  error: { label: "Error", dot: "bg-bad", text: "text-bad" },
};
export function StatusPill({ status, label }: { status: Status; label?: string }) {
  const s = STATUS[status];
  return (
    <span className={cx("inline-flex items-center gap-1.5 rounded-full bg-sunken px-2.5 py-0.5 text-xs font-medium", s.text)}>
      <span className={cx("size-1.5 rounded-full", s.dot)} />
      {label ?? s.label}
    </span>
  );
}

export function PageHeader({ title, description, actions }: { title: string; description?: string; actions?: ReactNode }) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-[62ch]">
        <h1 className="font-display text-[26px] font-semibold leading-tight tracking-[-0.01em] text-ink">{title}</h1>
        {description && <p className="mt-1 text-ink-2">{description}</p>}
      </div>
      {actions && <div className="flex gap-2">{actions}</div>}
    </header>
  );
}

export function Dialog({ open, onClose, title, children, actions }: { open: boolean; onClose: () => void; title: string; children: ReactNode; actions?: ReactNode }) {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 grid place-items-center bg-[rgb(15_20_32/0.45)] p-4" onMouseDown={onClose} role="presentation">
      <div role="dialog" aria-modal="true" aria-label={title} onMouseDown={(e) => e.stopPropagation()}
        className="w-full max-w-md rounded-panel border border-line bg-surface p-6 shadow-panel">
        <h2 className="font-display text-lg font-semibold">{title}</h2>
        <div className="mt-3 text-ink-2">{children}</div>
        <div className="mt-6 flex justify-end gap-2">{actions ?? <Button onClick={onClose} autoFocus>Close</Button>}</div>
      </div>
    </div>
  );
}

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <label className="flex flex-col gap-1.5 text-[13px]">
      <span className="font-medium text-ink">{label}</span>
      {children}
      {hint && <span className="text-ink-3">{hint}</span>}
    </label>
  );
}

export const inputClass = "h-9 rounded-control border border-line bg-surface px-3 text-[13.5px] text-ink outline-none focus:border-blue";
