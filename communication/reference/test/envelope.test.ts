import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { parseEnvelope } from "../src/envelope";
import { validateLogicalPath } from "../src/paths";
import * as zc from "../src/crypto";

const env = (type: string, payload: unknown, extra: Record<string, unknown> = {}) =>
  JSON.stringify({ v: 1, id: "a1", type, payload, ...extra });
const bad = (raw: string, why: RegExp) => {
  const r = parseEnvelope(raw);
  assert.equal(r.ok, false, `expected rejection: ${raw.slice(0, 80)}`);
  if (!r.ok) assert.match(r.error, why);
};

test("valid messages pass", () => {
  for (const raw of [
    env("pc.volume.set", { level: 40 }),
    env("pc.metrics", { cpu: 12.5, ramUsed: 4e9, ramTotal: 16e9, disks: [{ mount: "C:", total: 5e11, free: 1e11 }], netRx: 1200, netTx: 300, volume: 40, muted: false }),
    env("pc.config", { pcName: "Nithin-PC", apps: [{ id: "vscode", name: "VS Code" }], macros: [{ id: "focus", name: "Focus mode" }] }),
    env("pair.hello", { name: "Vivo S1 Pro", platform: "android", commit: "a".repeat(64) }),
    env("fs.list", { path: "" }),
    env("fs.list", { path: "Photos/2026/Goa trip" }),
    env("fs.delete", { path: "old.txt", confirm: true }),
    env("pc.app.launch", { appId: "vscode" }),
  ]) assert.equal(parseEnvelope(raw).ok, true, raw);
});

test("envelope-level rejections", () => {
  bad("{", /not JSON/);
  bad("[]", /object/);
  bad(JSON.stringify({ v: 2, id: "a", type: "fs.usage", payload: {} }), /version/);
  bad(JSON.stringify({ v: 1, id: "a b", type: "fs.usage", payload: {} }), /bad id/);
  bad(env("shell.exec", { cmd: "calc" }), /unknown type/);
  bad(env("fs.usage", {}, { admin: true }), /unexpected envelope key/);
  bad(JSON.stringify({ v: 1, id: "a", type: "pc.app.launch", payload: { appId: "x".repeat(70000) } }), /too large/);
});

test("payload rejections", () => {
  bad(env("pc.volume.set", { level: 101 }), /above maximum/);
  bad(env("pc.volume.set", { level: 4.5 }), /integer/);
  bad(env("pc.volume.set", { level: "40" }), /expected number/);
  bad(env("pc.volume.set", {}), /missing/);
  bad(env("pc.volume.set", { level: 1, extra: 1 }), /unexpected field/);
  bad(env("pc.media", { action: "shutdown" }), /allowed value/);
  bad(env("pc.metrics", { cpu: 1, ramUsed: 1, ramTotal: 2, disks: [] }), /netRx: missing/);
  bad(env("pc.config", { pcName: "x", apps: [{ id: "../x", name: "x" }], macros: [] }), /bad format/);
  bad(env("pc.app.launch", { appId: "C:\\Windows\\System32\\cmd.exe" }), /bad format/);
  bad(env("pc.app.launch", { appId: "calc", args: "/c del" }), /unexpected field/);
  bad(env("fs.delete", { path: "a.txt" }), /missing/);
  bad(env("fs.delete", { path: "a.txt", confirm: "yes" }), /must be true/);
  bad(env("fs.list", { path: "../etc" }), /relative segment/);
  bad(env("fs.rename", { path: "a.txt", newName: "../../b.txt" }), /forbidden character/);
});

test("logical path guard", () => {
  const rejects: Array<[string, RegExp]> = [
    ["..", /relative/], ["a/../b", /relative/], ["./a", /relative/], ["/abs", /empty/], ["a//b", /empty/],
    ["a/", /empty/], ["C:/x", /forbidden/], ["a\\b", /forbidden/], ["nul\u0000", /forbidden/],
    ["CON", /reserved/], ["lpt1.txt", /reserved/], ["file.", /trailing/], ["file ", /trailing/],
    ["x".repeat(256), /segment too long/], [Array(33).fill("a").join("/"), /too many/],
    ["e\u0301", /NFC/],
  ];
  for (const [p, why] of rejects) {
    const e = validateLogicalPath(p);
    assert.ok(e && why.test(e), `${JSON.stringify(p)} → ${e}`);
  }
  for (const p of ["a", "Photos/IMG_0001.jpg", "నితిన్/notes.txt", "con-fig.txt", ".hidden"]) {
    assert.equal(validateLogicalPath(p), null, p);
  }
  assert.equal(validateLogicalPath(""), "root not allowed here");
});

test("conformance vectors match", () => {
  const vectors = JSON.parse(readFileSync(join(__dirname, "..", "..", "protocol", "test-vectors.json"), "utf8"));
  assert.ok(vectors.pairing.length >= 3);
  for (const v of vectors.pairing) {
    const nC = Buffer.from(v.nC, "hex"), nS = Buffer.from(v.nS, "hex");
    assert.equal(zc.commitment(nC, v.fpC, v.fpS), v.commit);
    assert.equal(zc.sas(nC, nS, v.fpC, v.fpS), v.sas);
  }
});
