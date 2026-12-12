import { useEffect, useState } from "react";
import { open as openFile } from "@tauri-apps/plugin-dialog";
import { LuAppWindow, LuPlay, LuTrash2 } from "react-icons/lu";
import { Button, Card, Dialog, Field, PageHeader, inputClass } from "../components/ui";
import { api, errorText, type App } from "../services/runtime";
import type { RuntimeData } from "../hooks/useRuntime";
import { ServiceBanner } from "./Home";

export function Apps({ rt }: { rt: RuntimeData }) {
  const [apps, setApps] = useState<App[]>([]);
  const [draft, setDraft] = useState<{ name: string; exe: string } | null>(null);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const load = () => api.apps().then(setApps).catch((e) => setMsg({ ok: false, text: errorText(e) }));
  useEffect(() => { if (rt.available) load(); }, [rt.available]);

  const choose = async () => {
    try {
      const picked = await openFile({ multiple: false, directory: false, filters: [{ name: "Programs", extensions: ["exe"] }] });
      if (typeof picked === "string") {
        const base = picked.split(/[\\/]/).pop()?.replace(/\.exe$/i, "") ?? "App";
        setDraft({ name: base.charAt(0).toUpperCase() + base.slice(1), exe: picked });
      }
    } catch (e) { setMsg({ ok: false, text: errorText(e) }); }
  };
  const save = async () => {
    if (!draft) return;
    try { const a = await api.addApp(draft.name, draft.exe); setDraft(null); setMsg({ ok: true, text: `${a.name} approved. It now appears on your phone.` }); load(); }
    catch (e) { setMsg({ ok: false, text: errorText(e) }); }
  };
  const run = async (a: App) => {
    try { await api.test("app", a.id); setMsg({ ok: true, text: `Started ${a.name}.` }); } catch (e) { setMsg({ ok: false, text: errorText(e) }); }
  };
  const remove = async (a: App) => {
    try { await api.removeApp(a.id); load(); setMsg({ ok: true, text: `${a.name} removed. Macros that launched it were turned off.` }); } catch (e) { setMsg({ ok: false, text: errorText(e) }); }
  };

  return (
    <>
      <PageHeader title="Apps" description="Your phone can open only the programs you approve here. It can't send paths, arguments or commands of its own."
        actions={<Button variant="primary" disabled={!rt.available} onClick={choose}>Approve an app</Button>} />
      <ServiceBanner rt={rt} />
      {msg && <p className={`mb-4 text-[13px] ${msg.ok ? "text-ok" : "text-bad"}`}>{msg.text}</p>}
      {apps.length === 0 ? (
        <Card className="p-8 text-center">
          <LuAppWindow size={28} className="mx-auto text-teal" />
          <p className="mt-3 font-semibold">No approved apps</p>
          <p className="mx-auto mt-1 max-w-[46ch] text-[13px] text-ink-2">Approve programs like your browser, VS Code or Spotify to get one-tap shortcuts on your phone.</p>
        </Card>
      ) : (
        <ul className="divide-y divide-line rounded-card border border-line bg-surface">
          {apps.map((a) => (
            <li key={a.id} className="flex flex-wrap items-center gap-3 px-4 py-3">
              <span className="grid size-9 place-items-center rounded-[11px] bg-teal-soft"><LuAppWindow size={17} className="text-teal" /></span>
              <div className="min-w-0 flex-1"><p className="font-semibold">{a.name}</p><p className="truncate text-xs text-ink-3">{a.exe}</p></div>
              <Button variant="ghost" onClick={() => run(a)}><LuPlay size={14} />Try it</Button>
              <Button variant="danger" onClick={() => remove(a)} aria-label={`Remove ${a.name}`}><LuTrash2 size={14} /></Button>
            </li>
          ))}
        </ul>
      )}
      <Dialog open={draft !== null} onClose={() => setDraft(null)} title="Approve this app?"
        actions={<><Button onClick={() => setDraft(null)}>Cancel</Button><Button variant="primary" onClick={save}>Approve</Button></>}>
        {draft && (
          <div className="space-y-3">
            <Field label="Name on your phone"><input className={inputClass} value={draft.name} maxLength={64} onChange={(e) => setDraft({ ...draft, name: e.target.value })} /></Field>
            <p className="break-all text-xs text-ink-3">{draft.exe}</p>
          </div>
        )}
      </Dialog>
    </>
  );
}
