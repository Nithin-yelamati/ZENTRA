import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { createHash, X509Certificate } from "node:crypto";
import { MemoryTrustStore, ZentraClient, ZentraServer, type Identity } from "../src/node";
import * as zc from "../src/crypto";
import { humanComparingScreens, makeIdentity, rawConnect } from "./helpers";

let phoneId: Identity, pcId: Identity, attackerA: Identity, attackerB: Identity, strangerId: Identity;
const fp = (id: Identity) => createHash("sha256").update(new X509Certificate(id.cert).raw).digest("hex");
const yes = async () => true;

before(() => {
  phoneId = makeIdentity("zentra-phone");
  pcId = makeIdentity("zentra-pc");
  attackerA = makeIdentity("zentra-evil-a");
  attackerB = makeIdentity("zentra-evil-b");
  strangerId = makeIdentity("zentra-stranger");
});

async function startPhone(opts: Partial<ConstructorParameters<typeof ZentraServer>[0]> = {}) {
  const trust = new MemoryTrustStore();
  const server = new ZentraServer({ identity: phoneId, name: "Old Vivo", trust, confirm: yes, ...opts });
  const port = await server.listen();
  return { server, trust, url: `wss://127.0.0.1:${port}/v1/ws` };
}

test("happy path: codes match on both screens, both sides pin, pinned reconnect is authenticated", async () => {
  const human = humanComparingScreens();
  const received: string[] = [];
  const { server, trust, url } = await startPhone({
    confirm: human.phone,
    onMessage: (m, _fp, reply) => { received.push(m.type); reply("device.info", {}); },
  });
  try {
    const pc = new ZentraClient(pcId, "Nithin-PC");
    const r = await pc.pair(url, human.desktop);
    assert.equal(r.ok, true, JSON.stringify(r));
    if (!r.ok) return;
    assert.match(r.code, /^\d{6}$/);
    assert.equal(human.codes().desktop, human.codes().phone);
    assert.equal(r.serverFp, fp(phoneId));
    assert.equal(r.deviceId, fp(phoneId).slice(0, 16));
    assert.equal(r.serverName, "Old Vivo");
    assert.ok(trust.isTrusted(fp(pcId)), "phone pinned the PC");

    const ws = await pc.connect(url, r.serverFp);
    const reply = await new Promise<string>((res) => {
      ws.once("message", (d) => res(JSON.parse(d.toString()).type));
      ws.send(JSON.stringify({ v: 1, id: "q1", type: "device.info", payload: {} }));
    });
    assert.equal(reply, "device.info");
    assert.deepEqual(received, ["device.info"]);
    ws.close();
  } finally { await server.close(); }
});

test("active MITM running two genuine pairing sessions is caught by code comparison", async () => {
  const human = humanComparingScreens();
  const { server: phone, trust: phoneTrust, url: phoneUrl } = await startPhone({ confirm: human.phone });
  // The attacker poses as a phone to the PC and as a PC to the phone, auto-accepting on its own side.
  const evilClient = new ZentraClient(attackerB, "Nithin-PC");
  let relayed: Promise<unknown> = Promise.resolve();
  const evilServer = new ZentraServer({
    identity: attackerA, name: "Old Vivo", trust: new MemoryTrustStore(),
    confirm: async () => { relayed = evilClient.pair(phoneUrl, yes); return true; },
  });
  const evilPort = await evilServer.listen();
  try {
    const r = await new ZentraClient(pcId, "Nithin-PC").pair(`wss://127.0.0.1:${evilPort}/v1/ws`, human.desktop);
    await relayed;
    const { desktop, phone } = human.codes();
    assert.ok(desktop && phone);
    assert.notEqual(desktop, phone, "codes must differ under MITM (fails with p≈1e-6)");
    assert.equal(r.ok, false, "PC must not complete pairing");
    assert.equal(phoneTrust.trusted.size, 0, "phone must not pin anyone");
  } finally { await evilServer.close(); await phone.close(); }
});

test("transparent relay that forwards messages verbatim is caught by the commitment", async () => {
  const { server, trust, url } = await startPhone();
  try {
    // Attacker connects with its own cert and replays a hello computed for a different server fingerprint.
    const c = await rawConnect(url, attackerA);
    const nC = zc.newNonce();
    c.send("pair.hello", { name: "Nithin-PC", platform: "windows", commit: zc.commitment(nC, fp(pcId), fp(attackerB)) });
    assert.equal((await c.next()).type, "pair.nonce");
    c.send("pair.reveal", { nonce: zc.b64u(nC) });
    const abort = await c.next();
    assert.equal(abort.type, "pair.abort");
    assert.equal(abort.payload.reason, "commit_mismatch");
    assert.equal(trust.trusted.size, 0);
    assert.ok(server.events.includes("pair-fail:commit_mismatch"));
  } finally { await server.close(); }
});

test("user rejects on the phone → nobody pins", async () => {
  const { server, trust, url } = await startPhone({ confirm: async () => false });
  try {
    const r = await new ZentraClient(pcId, "PC").pair(url, yes);
    assert.equal(r.ok, false);
    assert.equal(trust.trusted.size, 0);
  } finally { await server.close(); }
});

test("user rejects on the PC → phone does not pin", async () => {
  const { server, trust, url } = await startPhone();
  try {
    const r = await new ZentraClient(pcId, "PC").pair(url, async () => false);
    assert.equal(r.ok, false);
    if (!r.ok) assert.equal(r.reason, "rejected");
    await new Promise((res) => setTimeout(res, 50));
    assert.equal(trust.trusted.size, 0);
  } finally { await server.close(); }
});

test("unpaired client cannot use module messages", async () => {
  const { server, url } = await startPhone();
  try {
    const c = await rawConnect(url, strangerId);
    c.send("fs.list", { path: "" });
    const e = await c.next();
    assert.equal(e.type, "error");
    assert.equal(e.payload.code, "unauthenticated");
    assert.equal((await c.closed).code, 4401);
  } finally { await server.close(); }
});

test("revoked device is refused; pin mismatch is refused by the client", async () => {
  const { server, trust, url } = await startPhone();
  try {
    const pc = new ZentraClient(pcId, "PC");
    const r = await pc.pair(url, yes);
    assert.ok(r.ok);
    await assert.rejects(pc.connect(url, fp(strangerId)), /pinned fingerprint/);
    trust.revoke(fp(pcId));
    const c = await rawConnect(url, pcId);
    assert.equal((await c.closed).code, 4403);
    assert.ok(server.events.some((e) => e.startsWith("revoked:")));
  } finally { await server.close(); }
});

test("out-of-order pairing message aborts", async () => {
  const { server, url } = await startPhone();
  try {
    const c = await rawConnect(url, strangerId);
    c.send("pair.hello", { name: "x", platform: "windows", commit: "0".repeat(64) });
    await c.next();
    c.send("pair.confirm", { accept: true });
    const a = await c.next();
    assert.equal(a.type, "pair.abort");
    assert.equal(a.payload.reason, "protocol");
  } finally { await server.close(); }
});

test("pairing session times out", async () => {
  const { server, url } = await startPhone({ pairTimeoutMs: 150 });
  try {
    const c = await rawConnect(url, strangerId);
    c.send("pair.hello", { name: "x", platform: "windows", commit: "0".repeat(64) });
    await c.next();
    const a = await c.next();
    assert.equal(a.payload.reason, "timeout");
  } finally { await server.close(); }
});

test("only one pairing session at a time", async () => {
  const { server, url } = await startPhone();
  try {
    const a = await rawConnect(url, strangerId);
    a.send("pair.hello", { name: "a", platform: "windows", commit: "0".repeat(64) });
    await a.next();
    const b = await rawConnect(url, attackerA);
    b.send("pair.hello", { name: "b", platform: "windows", commit: "0".repeat(64) });
    const m = await b.next();
    assert.equal(m.type, "pair.abort");
    assert.equal(m.payload.reason, "busy");
  } finally { await server.close(); }
});

test("rate limit: 5 failed attempts block pairing until the window passes", async () => {
  let clock = 1_000_000;
  const { server, url } = await startPhone({ now: () => clock });
  try {
    for (let i = 0; i < 5; i++) {
      const c = await rawConnect(url, strangerId);
      c.send("pair.hello", { name: "x", platform: "windows", commit: "0".repeat(64) });
      await c.next();
      c.send("pair.reveal", { nonce: zc.b64u(zc.newNonce()) });
      assert.equal((await c.next()).payload.reason, "commit_mismatch");
      await c.closed;
    }
    const blocked = await rawConnect(url, strangerId);
    blocked.send("pair.hello", { name: "x", platform: "windows", commit: "0".repeat(64) });
    const e = await blocked.next();
    assert.equal(e.payload.code, "rate_limited");
    assert.ok((e.payload.retryAfterMs as number) > 0);

    clock += 10 * 60_000 + 1;
    const ok = await rawConnect(url, strangerId);
    ok.send("pair.hello", { name: "x", platform: "windows", commit: "0".repeat(64) });
    assert.equal((await ok.next()).type, "pair.nonce");
  } finally { await server.close(); }
});
