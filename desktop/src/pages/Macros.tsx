import { useEffect, useState } from "react";
import { LuArrowDown, LuArrowUp, LuPlay, LuPlus, LuTrash2, LuX, LuZap } from "react-icons/lu";
import { Button, Card, Dialog, Field, PageHeader, inputClass } from "../components/ui";
import { api, errorText, type App, type Macro, type Step } from "../services/runtime";
import type { RuntimeData } from "../hooks/useRuntime";
import { ServiceBanner } from "./Home";

const KEYS = ["ctrl", "shift", "alt", "win", "tab", "esc", "enter", "space", "backspace", "delete", "home", "end", "pageup", "pagedown", "up", "down", "left", "right", "printscreen",
  ..."abcdefghijklmnopqrstuvwxyz0123456789".split(""), ...Array.from({ length: 12 }, (_, i) => `f${i + 1}`)];
const MEDIA: Record<string, string> = { play_pause: "Play / pause", next: "Next track", previous: "Previous track", stop: "Stop" };

function describe(s: Step, apps: App[]): string {
  switch (s.type) {
    case "volume": return `Set volume to ${s.level}%`;
    case "mute": return s.muted ? "Mute" : "Unmute";
    case "media": return MEDIA[s.action];
    case "launch": return `Open ${apps.find((a) => a.id === s.appId)?.name ?? s.appId}`;
    case "keys": return `Press ${s.keys.map((k) => k.length === 1 ? k.toUpperCase() : k[0].toUpperCase() + k.slice(1)).join(" + ")}`;
    case "delay": return `Wait ${(s.ms / 1000).toFixed(1)} s`;
  }
}

function newStep(type: Step["type"], apps: App[]): Step {
  switch (type) {
    case "volume": return { type, level: 30 };
    case "mute": return { type, muted: true };
    case "media": return { type, action: "play_pause" };
    case "launch": return { type, appId: apps[0]?.id ?? "" };
    case "keys": return { type, keys: ["ctrl", "c"] };
    case "delay": return { type, ms: 500 };
  }
}

function StepEditor({ step, apps, onChange }: { step: Step; apps: App[]; onChange: (s: Step) => void }) {
  switch (step.type) {
    case "volume":
      return <input type="range" min={0} max={100} value={step.level} onChange={(e) => onChange({ ...step, level: Number(e.target.value) })} className="w-36 accent-[#2f6bff]" aria-label="Volume level" />;
    case "mute":
      return <select className={inputClass} value={String(step.muted)} onChange={(e) => onChange({ ...step, muted: e.target.value === "true" })}><option value="true">Mute</option><option value="false">Unmute</option></select>;
    case "media":
      return <select className={inputClass} value={step.action} onChange={(e) => onChange({ ...step, action: e.target.value as typeof step.action })}>{Object.entries(MEDIA).map(([v, l]) => <option key={v} value={v}>{l}</option>)}</select>;
    case "launch":
      return apps.length === 0 ? <span className="text-xs text-bad">Approve an app first</span>
        : <select className={inputClass} value={step.appId} onChange={(e) => onChange({ ...step, appId: e.target.value })}>{apps.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}</select>;
    case "keys":
      return (
        <div className="flex flex-wrap items-center gap-1">
          {step.keys.map((k, i) => (
            <select key={i} className={`${inputClass} w-24`} value={k} onChange={(e) => onChange({ ...step, keys: step.keys.map((x, j) => j === i ? e.target.value : x) })}>{KEYS.map((x) => <option key={x}>{x}</option>)}</select>
          ))}
          {step.keys.length < 4 && <Button variant="ghost" onClick={() => onChange({ ...step, keys: [...step.keys, "a"] })} aria-label="Add key"><LuPlus size={14} /></Button>}
          {step.keys.length > 1 && <Button variant="ghost" onClick={() => onChange({ ...step, keys: step.keys.slice(0, -1) })} aria-label="Remove last key"><LuX size={14} /></Button>}
        </div>
      );
    case "delay":
      return <input type="number" min={50} max={10000} step={50} className={`${inputClass} w-28`} value={step.ms} onChange={(e) => onChange({ ...step, ms: Number(e.target.value) })} aria-label="Delay in milliseconds" />;
  }
}

export function Macros({ rt }: { rt: RuntimeData }) {
  const [macros, setMacros] = useState<Macro[]>([]);
  const [apps, setApps] = useState<App[]>([]);
  const [edit, setEdit] = useState<Macro | null>(null);
  const [addType, setAddType] = useState<Step["type"]>("media");
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const load = () => Promise.all([api.macros(), api.apps()]).then(([m, a]) => { setMacros(m); setApps(a); }).catch((e) => setMsg({ ok: false, text: errorText(e) }));
  useEffect(() => { if (rt.available) load(); }, [rt.available]);

  const save = async () => {
    if (!edit) return;
    try { const m = await api.saveMacro(edit); setEdit(null); setMsg({ ok: true, text: `${m.name} saved. It now appears on your phone.` }); load(); }
    catch (e) { setMsg({ ok: false, text: errorText(e) }); }
  };
  const run = async (m: Macro) => { try { await api.test("macro", m.id); setMsg({ ok: true, text: `Ran ${m.name}.` }); } catch (e) { setMsg({ ok: false, text: errorText(e) }); } };
  const remove = async (m: Macro) => { try { await api.deleteMacro(m.id); load(); } catch (e) { setMsg({ ok: false, text: errorText(e) }); } };
  const setSteps = (steps: Step[]) => edit && setEdit({ ...edit, steps });
  const move = (i: number, d: number) => { if (!edit) return; const s = [...edit.steps]; [s[i], s[i + d]] = [s[i + d], s[i]]; setSteps(s); };

  return (
    <>
      <PageHeader title="Macros" description="A macro runs several actions with one tap on your phone. Only macros you create here can run."
        actions={<Button variant="primary" disabled={!rt.available} onClick={() => setEdit({ id: "", name: "", steps: [] })}>New macro</Button>} />
      <ServiceBanner rt={rt} />
      {msg && <p className={`mb-4 text-[13px] ${msg.ok ? "text-ok" : "text-bad"}`}>{msg.text}</p>}
      {macros.length === 0 ? (
        <Card className="p-8 text-center">
          <LuZap size={28} className="mx-auto text-violet" />
          <p className="mt-3 font-semibold">No macros yet</p>
          <p className="mx-auto mt-1 max-w-[50ch] text-[13px] text-ink-2">For example, "Focus": set volume to 20%, open VS Code, then press Win + D.</p>
        </Card>
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {macros.map((m) => (
            <Card key={m.id} className="flex flex-col p-4">
              <div className="flex items-center gap-2"><span className="grid size-8 place-items-center rounded-[10px] bg-violet-soft"><LuZap size={16} className="text-violet" /></span><p className="flex-1 font-semibold">{m.name}</p></div>
              <ol className="mt-3 flex-1 list-decimal space-y-0.5 pl-5 text-[13px] text-ink-2">{m.steps.map((s, i) => <li key={i}>{describe(s, apps)}</li>)}</ol>
              <div className="mt-4 flex gap-2">
                <Button variant="ghost" onClick={() => run(m)}><LuPlay size={14} />Try it</Button>
                <Button onClick={() => setEdit(structuredClone(m))}>Edit</Button>
                <Button variant="danger" onClick={() => remove(m)} aria-label={`Delete ${m.name}`}><LuTrash2 size={14} /></Button>
              </div>
            </Card>
          ))}
        </div>
      )}

      <Dialog open={edit !== null} onClose={() => setEdit(null)} title={edit?.id ? "Edit macro" : "New macro"}
        actions={<><Button onClick={() => setEdit(null)}>Cancel</Button><Button variant="primary" disabled={!edit?.name.trim() || !edit?.steps.length} onClick={save}>Save macro</Button></>}>
        {edit && (
          <div className="space-y-4">
            <Field label="Name"><input className={inputClass} value={edit.name} maxLength={64} placeholder="Focus mode" onChange={(e) => setEdit({ ...edit, name: e.target.value })} /></Field>
            <ol className="space-y-2">
              {edit.steps.map((s, i) => (
                <li key={i} className="rounded-card bg-sunken p-2.5">
                  <div className="flex items-center gap-1.5 text-[13px] font-medium text-ink">
                    <span className="flex-1">{i + 1}. {describe(s, apps)}</span>
                    <Button variant="ghost" disabled={i === 0} onClick={() => move(i, -1)} aria-label="Move up"><LuArrowUp size={14} /></Button>
                    <Button variant="ghost" disabled={i === edit.steps.length - 1} onClick={() => move(i, 1)} aria-label="Move down"><LuArrowDown size={14} /></Button>
                    <Button variant="ghost" onClick={() => setSteps(edit.steps.filter((_, j) => j !== i))} aria-label="Remove step"><LuX size={14} /></Button>
                  </div>
                  <div className="mt-2"><StepEditor step={s} apps={apps} onChange={(ns) => setSteps(edit.steps.map((x, j) => j === i ? ns : x))} /></div>
                </li>
              ))}
            </ol>
            {edit.steps.length < 32 && (
              <div className="flex gap-2">
                <select className={`${inputClass} flex-1`} value={addType} onChange={(e) => setAddType(e.target.value as Step["type"])} aria-label="Step type">
                  <option value="media">Media control</option><option value="volume">Set volume</option><option value="mute">Mute / unmute</option>
                  <option value="launch">Open an approved app</option><option value="keys">Press keys</option><option value="delay">Wait</option>
                </select>
                <Button onClick={() => setSteps([...edit.steps, newStep(addType, apps)])}><LuPlus size={14} />Add step</Button>
              </div>
            )}
          </div>
        )}
      </Dialog>
    </>
  );
}
