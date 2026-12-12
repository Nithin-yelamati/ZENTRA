import { useEffect, useRef, useState } from "react";
import { LuCheck, LuShieldCheck, LuWifi } from "react-icons/lu";
import { Button, Card, Dialog, Mark, PageHeader, StatusPill } from "../components/ui";
import { api, errorText, on, type LinkEvent } from "../services/runtime";
import type { RuntimeData } from "../hooks/useRuntime";
import { ServiceBanner } from "./Home";

type PairState =
  | { step: "waiting" }
  | { step: "code"; code: string; peerName: string; armed: boolean }
  | { step: "done"; ok: boolean; text: string };

/** Pairing: turns pairing mode on only while this dialog is open. */
function PairDialog({ open, onClose, rt }: { open: boolean; onClose: () => void; rt: RuntimeData }) {
  const [st, setSt] = useState<PairState>({ step: "waiting" });
  const [err, setErr] = useState<string | null>(null);
  const armTimer = useRef<number | undefined>(undefined);

  useEffect(() => {
    if (!open) return;
    setSt({ step: "waiting" });
    setErr(null);
    api.setPairingMode(true).catch((e) => setErr(errorText(e)));
    const unsub = on<LinkEvent>("zentra-event", (ev) => {
      if (ev.kind === "pairingRequest") {
        setSt({ step: "code", code: ev.code, peerName: ev.peerName, armed: false });
        // A short delay so the code is actually read before it can be confirmed.
        window.clearTimeout(armTimer.current);
        armTimer.current = window.setTimeout(() => setSt((s) => (s.step === "code" ? { ...s, armed: true } : s)), 2000);
      } else if (ev.kind === "pairingFinished") {
        setSt(ev.ok
          ? { step: "done", ok: true, text: `${ev.peerName} is paired. It can now control this PC.` }
          : { step: "done", ok: false, text: ev.reason === "rejected" ? "Pairing was cancelled. Nothing was paired." : `Pairing didn't complete (${ev.reason}). Nothing was paired.` });
      }
    });
    return () => {
      window.clearTimeout(armTimer.current);
      unsub.then((u) => u());
      api.setPairingMode(false).catch(() => {});
    };
  }, [open]);

  const answer = (accept: boolean) => api.respondPairing(accept).catch((e) => setErr(errorText(e)));
  const addr = rt.status?.addresses[0];

  return (
    <Dialog open={open} onClose={onClose} title="Pair a phone"
      actions={st.step === "code" ? (
        <>
          <Button onClick={() => answer(false)}>Cancel</Button>
          <Button variant="primary" disabled={!st.armed} onClick={() => answer(true)}>Codes match, pair</Button>
        </>
      ) : <Button onClick={onClose} autoFocus>{st.step === "done" ? "Done" : "Cancel"}</Button>}>
      {err && <p className="mb-3 text-[13px] text-bad">{err}</p>}
      {st.step === "waiting" && (
        <div className="space-y-4 text-[13.5px]">
          <p>On your phone, open ZENTRA and choose <b className="text-ink">{rt.status?.pcName ?? "this PC"}</b>.</p>
          <div className="flex items-start gap-3 rounded-card bg-sunken p-3">
            <LuWifi className="mt-0.5 shrink-0 text-blue" size={17} />
            <p>Both devices must be on the same Wi-Fi. If the PC isn't listed on the phone, enter this address: {addr ? <code className="font-semibold text-ink">{addr}</code> : "no network address found"}</p>
          </div>
          <p className="flex items-center gap-2 text-ink-3"><span className="size-2 animate-pulse rounded-full bg-blue" />Waiting for your phone…</p>
        </div>
      )}
      {st.step === "code" && (
        <div className="text-center">
          <p className="text-[13.5px]"><b className="text-ink">{st.peerName}</b> wants to pair. Check that your phone shows the same code.</p>
          <p className="my-5 font-display text-[44px] font-semibold tracking-[0.18em] text-ink tabular-nums" aria-live="polite">{st.code.slice(0, 3)} {st.code.slice(3)}</p>
          <p className="flex items-center justify-center gap-1.5 text-xs text-ink-3"><LuShieldCheck size={14} />Only pair if the codes match. Different codes mean something is interfering.</p>
        </div>
      )}
      {st.step === "done" && (
        <p className={`flex items-start gap-2 text-[13.5px] ${st.ok ? "text-ink" : "text-bad"}`}>{st.ok && <LuCheck className="mt-0.5 text-ok" />}{st.text}</p>
      )}
    </Dialog>
  );
}

export function Devices({ rt, startPairing, onPairingClosed }: { rt: RuntimeData; startPairing: boolean; onPairingClosed: () => void }) {
  const [pairing, setPairing] = useState(false);
  const [confirm, setConfirm] = useState<{ fp: string; name: string } | null>(null);
  const [err, setErr] = useState<string | null>(null);
  useEffect(() => { if (startPairing && rt.status?.running) setPairing(true); }, [startPairing, rt.status?.running]);

  const revoke = async () => {
    if (!confirm) return;
    try { await api.revoke(confirm.fp); setConfirm(null); rt.refresh(); } catch (e) { setErr(errorText(e)); }
  };

  return (
    <>
      <PageHeader title="Phones" description="Phones paired with this PC. Removing one disconnects it and revokes its access."
        actions={<Button variant="primary" disabled={!rt.status?.running} onClick={() => setPairing(true)}>Pair a phone</Button>} />
      <ServiceBanner rt={rt} />
      {err && <p className="mb-4 text-[13px] text-bad">{err}</p>}
      {rt.devices.length === 0 ? (
        <Card className="p-8 text-center">
          <div className="mx-auto w-fit"><Mark size={36} dim /></div>
          <p className="mt-4 font-semibold">No paired phones</p>
          <p className="mx-auto mt-1 max-w-[46ch] text-[13px] text-ink-2">Being on the same Wi-Fi isn't enough. A phone appears here only after you confirm its pairing code on both screens.</p>
        </Card>
      ) : (
        <ul className="divide-y divide-line rounded-card border border-line bg-surface">
          {rt.devices.map((d) => (
            <li key={d.fingerprint} className="flex flex-wrap items-center gap-4 px-4 py-3">
              <Mark size={28} dim={!d.online} />
              <div className="min-w-0 flex-1">
                <p className="truncate font-semibold">{d.name}</p>
                <p className="flex flex-wrap gap-x-3 text-[13px] text-ink-3"><span>Paired {new Date(d.pairedAt * 1000).toLocaleDateString()}</span><span>ID {d.id}</span></p>
              </div>
              <StatusPill status={d.online ? "online" : "offline"} />
              <Button variant="danger" onClick={() => setConfirm({ fp: d.fingerprint, name: d.name })}>Remove</Button>
            </li>
          ))}
        </ul>
      )}
      <PairDialog open={pairing} rt={rt} onClose={() => { setPairing(false); onPairingClosed(); rt.refresh(); }} />
      <Dialog open={confirm !== null} onClose={() => setConfirm(null)} title={`Remove ${confirm?.name ?? "phone"}?`}
        actions={<><Button onClick={() => setConfirm(null)}>Keep</Button><Button variant="danger" onClick={revoke}>Remove phone</Button></>}>
        It will be disconnected now and can't connect again unless you pair it again.
      </Dialog>
    </>
  );
}
