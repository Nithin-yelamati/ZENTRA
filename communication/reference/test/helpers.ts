import { execFileSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { WebSocket } from "ws";
import type { Identity } from "../src/node";
import { parseEnvelope, type Envelope } from "../src/envelope";

/** Fresh ECDSA P-256 self-signed identity, generated with the system openssl (tests only). */
export function makeIdentity(cn: string): Identity {
  const dir = mkdtempSync(join(tmpdir(), "zentra-id-"));
  try {
    execFileSync("openssl", [
      "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:prime256v1", "-nodes",
      "-keyout", join(dir, "k.pem"), "-out", join(dir, "c.pem"), "-days", "2", "-subj", `/CN=${cn}`,
    ], { stdio: "ignore" });
    return { cert: readFileSync(join(dir, "c.pem"), "utf8"), key: readFileSync(join(dir, "k.pem"), "utf8") };
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

/** Simulates a person looking at two screens: each side's confirm resolves true only if both codes match. */
export function humanComparingScreens() {
  let a: string | null = null, b: string | null = null;
  const waiters: Array<() => void> = [];
  const settle = () => { if (a !== null && b !== null) waiters.splice(0).forEach((w) => w()); };
  const side = (set: (c: string) => void) => (code: string) =>
    new Promise<boolean>((resolve) => { set(code); waiters.push(() => resolve(a === b)); settle(); });
  return {
    desktop: side((c) => { a = c; }),
    phone: side((c) => { b = c; }),
    codes: () => ({ desktop: a, phone: b }),
  };
}

export interface RawConn {
  ws: WebSocket;
  next(): Promise<Envelope>;
  closed: Promise<{ code: number; reason: string }>;
  sendRaw(s: string): void;
  send(type: string, payload: Record<string, unknown>): void;
}

let n = 0;
/** Low-level client for sending arbitrary (including malformed) frames. */
export function rawConnect(url: string, id: Identity): Promise<RawConn> {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url, { cert: id.cert, key: id.key, rejectUnauthorized: false } as any);
    const queue: Envelope[] = [];
    const waiting: Array<(e: Envelope) => void> = [];
    let closeResolve!: (v: { code: number; reason: string }) => void;
    const closed = new Promise<{ code: number; reason: string }>((r) => (closeResolve = r));
    ws.on("message", (d) => {
      const r = parseEnvelope(d as Buffer);
      if (!r.ok) throw new Error(`server sent invalid frame: ${r.error}`);
      const w = waiting.shift();
      w ? w(r.msg) : queue.push(r.msg);
    });
    ws.on("close", (code, reason) => closeResolve({ code, reason: reason.toString() }));
    ws.on("error", reject);
    ws.on("open", () => resolve({
      ws,
      closed,
      next: () => new Promise((r) => { const q = queue.shift(); q ? r(q) : waiting.push(r); }),
      sendRaw: (s) => ws.send(s),
      send: (type, payload) => ws.send(JSON.stringify({ v: 1, id: `t-${++n}`, type, payload })),
    }));
  });
}
