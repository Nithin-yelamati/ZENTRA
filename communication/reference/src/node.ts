// Reference ZENTRA endpoints over mutual TLS + WebSocket (PROTOCOL.md §3–4).
// ZentraServer plays the Android role and ZentraClient plays the desktop role.
// Both are the conformance oracle for the Kotlin/Rust ports and are not shipped.
import https from "node:https";
import type { TLSSocket } from "node:tls";
import type { AddressInfo } from "node:net";
import { WebSocket, WebSocketServer } from "ws";
import * as zc from "./crypto";
import { makeEnvelope, parseEnvelope, requiresAuth, type Envelope } from "./envelope";

export interface Identity {
  cert: string; // PEM
  key: string; // PEM
}

export interface TrustStore {
  isTrusted(fp: string): boolean;
  isRevoked(fp: string): boolean;
  trust(fp: string, name: string): void;
  revoke(fp: string): void;
}

export class MemoryTrustStore implements TrustStore {
  readonly trusted = new Map<string, string>();
  readonly revoked = new Set<string>();
  isTrusted(fp: string) { return this.trusted.has(fp) && !this.revoked.has(fp); }
  isRevoked(fp: string) { return this.revoked.has(fp); }
  trust(fp: string, name: string) { this.revoked.delete(fp); this.trusted.set(fp, name); }
  revoke(fp: string) { this.trusted.delete(fp); this.revoked.add(fp); }
}

/** Asks the local user whether the displayed code matches the other screen. */
export type ConfirmFn = (code: string, peerName: string) => Promise<boolean>;

function peerFingerprint(sock: TLSSocket): string | null {
  const c = sock.getPeerCertificate();
  return c && c.raw ? zc.fingerprintOfDer(c.raw) : null;
}

function ownFingerprint(sock: TLSSocket): string {
  const c = sock.getCertificate();
  if (!c || !("raw" in c) || !c.raw) throw new Error("local certificate missing");
  return zc.fingerprintOfDer(c.raw);
}

// ───────────────────────────── server ─────────────────────────────

export interface ServerOptions {
  identity: Identity;
  name: string;
  trust: TrustStore;
  confirm: ConfirmFn;
  onMessage?: (msg: Envelope, peerFp: string, reply: (type: string, payload: Record<string, unknown>) => void) => void;
  pairTimeoutMs?: number;
  maxFailedPairings?: number;
  failureWindowMs?: number;
  now?: () => number;
}

type PairPhase = "await_hello" | "await_reveal" | "await_confirm" | "done";

export class ZentraServer {
  private https!: https.Server;
  private wss!: WebSocketServer;
  private failures: number[] = [];
  private pairingBusy = false;
  readonly events: string[] = []; // human-readable audit trail, used by tests
  constructor(private o: ServerOptions) {}

  async listen(port = 0, host = "127.0.0.1"): Promise<number> {
    this.https = https.createServer({
      cert: this.o.identity.cert,
      key: this.o.identity.key,
      requestCert: true,
      rejectUnauthorized: false, // trust is decided by fingerprint pinning below
      minVersion: "TLSv1.3",
    });
    this.wss = new WebSocketServer({ server: this.https, path: "/v1/ws", maxPayload: 1_048_589 });
    this.wss.on("connection", (ws, req) => this.onConnection(ws, req.socket as TLSSocket));
    await new Promise<void>((r) => this.https.listen(port, host, r));
    return (this.https.address() as AddressInfo).port;
  }

  async close(): Promise<void> {
    for (const c of this.wss.clients) c.terminate();
    await new Promise<void>((r) => this.wss.close(() => r()));
    await new Promise<void>((r) => this.https.close(() => r()));
  }

  private now() { return (this.o.now ?? Date.now)(); }

  private rateLimited(): number {
    const window = this.o.failureWindowMs ?? 10 * 60_000;
    const max = this.o.maxFailedPairings ?? 5;
    const t = this.now();
    this.failures = this.failures.filter((f) => t - f < window);
    return this.failures.length >= max ? window - (t - this.failures[0]) : 0;
  }

  private onConnection(ws: WebSocket, sock: TLSSocket) {
    const peerFp = peerFingerprint(sock);
    if (!peerFp) { ws.close(4401, "client certificate required"); return; }
    if (this.o.trust.isRevoked(peerFp)) { this.events.push(`revoked:${peerFp.slice(0, 8)}`); ws.close(4403, "revoked"); return; }
    const ownFp = ownFingerprint(sock);
    let authed = this.o.trust.isTrusted(peerFp);
    const send = (type: string, payload: Record<string, unknown>, re?: string) => ws.send(makeEnvelope(type, payload, re));

    // pairing state for this connection
    let phase: PairPhase = "await_hello";
    let commit = "", nS: Buffer | null = null, peerName = "", code = "";
    let localAccept: boolean | null = null, remoteAccept: boolean | null = null;
    let timer: NodeJS.Timeout | null = null;
    let holdsLock = false;
    let invalid: number[] = [];

    const endPairing = (success: boolean, reason?: string) => {
      if (timer) clearTimeout(timer);
      timer = null;
      if (holdsLock) { this.pairingBusy = false; holdsLock = false; }
      if (!success && phase !== "await_hello") this.failures.push(this.now());
      if (!success && reason) { this.events.push(`pair-fail:${reason}`); }
      phase = "done";
    };
    const abort = (reason: string) => {
      if (ws.readyState === WebSocket.OPEN) send("pair.abort", { reason });
      endPairing(false, reason);
      ws.close(4400, reason);
    };
    const maybeFinish = () => {
      if (localAccept === null || remoteAccept === null) return;
      if (localAccept && remoteAccept) {
        this.o.trust.trust(peerFp, peerName);
        authed = true;
        this.events.push(`paired:${peerFp.slice(0, 8)}`);
        send("pair.complete", { deviceId: zc.deviceIdOf(ownFp) });
        endPairing(true);
      } else {
        abort("rejected");
      }
    };

    ws.on("close", () => { if (phase !== "done" && phase !== "await_hello") endPairing(false, "disconnected"); });

    ws.on("message", (data, isBinary) => {
      if (isBinary) { if (!authed) ws.close(4401, "unauthenticated"); return; }
      const res = parseEnvelope(data as Buffer);
      if (!res.ok) {
        const t = this.now();
        invalid = invalid.filter((x) => t - x < 60_000);
        invalid.push(t);
        send("error", { code: "invalid_message", message: res.error });
        if (invalid.length >= 20) ws.close(4429, "too many invalid messages");
        else if (!authed && phase !== "await_hello") abort("protocol");
        return;
      }
      const m = res.msg;

      if (authed && !m.type.startsWith("pair.")) {
        this.o.onMessage?.(m, peerFp, (type, payload) => send(type, payload, m.id));
        return;
      }
      if (requiresAuth(m.type)) {
        send("error", { code: "unauthenticated", message: "pair first" }, m.id);
        ws.close(4401, "unauthenticated");
        return;
      }
      if (authed) { send("error", { code: "conflict", message: "already paired" }, m.id); return; }

      switch (m.type) {
        case "pair.hello": {
          if (phase !== "await_hello") return abort("protocol");
          const wait = this.rateLimited();
          if (wait > 0) { send("error", { code: "rate_limited", message: "too many pairing attempts", retryAfterMs: wait }, m.id); ws.close(4429, "rate limited"); phase = "done"; return; }
          if (this.pairingBusy) { send("pair.abort", { reason: "busy" }); ws.close(4409, "busy"); phase = "done"; return; }
          this.pairingBusy = true; holdsLock = true;
          commit = m.payload.commit as string;
          peerName = m.payload.name as string;
          nS = zc.newNonce();
          phase = "await_reveal";
          timer = setTimeout(() => abort("timeout"), this.o.pairTimeoutMs ?? 120_000);
          send("pair.nonce", { name: this.o.name, nonce: zc.b64u(nS) }, m.id);
          return;
        }
        case "pair.reveal": {
          if (phase !== "await_reveal" || !nS) return abort("protocol");
          const nC = zc.fromB64u(m.payload.nonce as string);
          if (!zc.commitmentMatches(commit, nC, peerFp, ownFp)) return abort("commit_mismatch");
          code = zc.sas(nC, nS, peerFp, ownFp);
          phase = "await_confirm";
          this.o.confirm(code, peerName).then(
            (ok) => { if (phase === "await_confirm") { localAccept = ok; if (ws.readyState === WebSocket.OPEN) send("pair.confirm", { accept: ok }); maybeFinish(); } },
            () => { if (phase === "await_confirm") abort("rejected"); },
          );
          return;
        }
        case "pair.confirm": {
          if (phase !== "await_confirm" || remoteAccept !== null) return abort("protocol");
          remoteAccept = m.payload.accept as boolean;
          if (!remoteAccept) return abort("rejected");
          maybeFinish();
          return;
        }
        case "pair.abort":
          endPairing(false, `peer:${m.payload.reason as string}`);
          ws.close(1000);
          return;
        default:
          return abort("protocol");
      }
    });
  }
}

// ───────────────────────────── client ─────────────────────────────

export type PairResult =
  | { ok: true; serverFp: string; deviceId: string; serverName: string; code: string }
  | { ok: false; reason: string; code?: string };

function openSocket(url: string, id: Identity): Promise<{ ws: WebSocket; serverFp: string; ownFp: string }> {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url, { cert: id.cert, key: id.key, rejectUnauthorized: false, minVersion: "TLSv1.3" } as any);
    ws.once("open", () => {
      const sock = (ws as any)._socket as TLSSocket;
      const serverFp = peerFingerprint(sock);
      if (!serverFp) { ws.terminate(); return reject(new Error("no server certificate")); }
      resolve({ ws, serverFp, ownFp: ownFingerprint(sock) });
    });
    ws.once("error", reject);
    ws.once("close", (code) => reject(new Error(`closed ${code}`)));
  });
}

export class ZentraClient {
  constructor(private id: Identity, private name: string) {}

  /** Run the pairing ceremony against an unknown server. */
  async pair(url: string, confirm: ConfirmFn): Promise<PairResult> {
    const { ws, serverFp, ownFp } = await openSocket(url, this.id);
    return new Promise<PairResult>((resolve) => {
      const nC = zc.newNonce();
      let code = "", serverName = "";
      let localAccept: boolean | null = null, remoteAccept: boolean | null = null, deviceId = "";
      let settled = false;
      const finish = (r: PairResult) => { if (!settled) { settled = true; resolve(r); ws.close(1000); } };
      const send = (type: string, payload: Record<string, unknown>) => ws.send(makeEnvelope(type, payload));
      const check = () => {
        if (localAccept && remoteAccept && deviceId) {
          if (deviceId !== zc.deviceIdOf(serverFp)) return finish({ ok: false, reason: "device_id_mismatch", code });
          finish({ ok: true, serverFp, deviceId, serverName, code });
        }
      };

      ws.on("close", (c, why) => finish({ ok: false, reason: why.toString() || `closed_${c}`, code: code || undefined }));
      ws.on("message", (data) => {
        const res = parseEnvelope(data as Buffer);
        if (!res.ok) { send("pair.abort", { reason: "protocol" }); return finish({ ok: false, reason: "protocol" }); }
        const m = res.msg;
        switch (m.type) {
          case "pair.nonce": {
            if (code) return finish({ ok: false, reason: "protocol" });
            serverName = m.payload.name as string;
            const nS = zc.fromB64u(m.payload.nonce as string);
            send("pair.reveal", { nonce: zc.b64u(nC) });
            code = zc.sas(nC, nS, ownFp, serverFp);
            confirm(code, serverName).then((ok) => {
              if (settled) return;
              localAccept = ok;
              send("pair.confirm", { accept: ok });
              if (!ok) return finish({ ok: false, reason: "rejected", code });
              check();
            });
            return;
          }
          case "pair.confirm":
            remoteAccept = m.payload.accept as boolean;
            if (!remoteAccept) return finish({ ok: false, reason: "rejected", code });
            return check();
          case "pair.complete":
            if (!remoteAccept) return finish({ ok: false, reason: "protocol", code });
            deviceId = m.payload.deviceId as string;
            return check();
          case "pair.abort":
            return finish({ ok: false, reason: m.payload.reason as string, code: code || undefined });
          case "error":
            return finish({ ok: false, reason: m.payload.code as string });
        }
      });
      send("pair.hello", { name: this.name, platform: "windows", commit: zc.commitment(nC, ownFp, serverFp) });
    });
  }

  /** Connect to an already-paired server; refuses if the server cert is not the pinned one. */
  async connect(url: string, pinnedServerFp: string): Promise<WebSocket> {
    const { ws, serverFp } = await openSocket(url, this.id);
    if (serverFp !== pinnedServerFp) {
      ws.terminate();
      throw new Error("server certificate does not match pinned fingerprint");
    }
    ws.removeAllListeners("close");
    ws.removeAllListeners("error");
    return ws;
  }
}
