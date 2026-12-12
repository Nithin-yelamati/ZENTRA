// Interop test: the TypeScript reference client pairs with a running zentra-link server,
// reconnects pinned, and checks that every server message conforms to messages.json.
// Usage: tsx scripts/interop-client.ts <port> <expected-server-fingerprint>
import { makeIdentity } from "../test/helpers";
import { ZentraClient } from "../src/node";
import { parseEnvelope, type Envelope } from "../src/envelope";

const [port, expectedFp] = process.argv.slice(2);
const url = `wss://127.0.0.1:${port}/v1/ws`;
const fail = (msg: string): never => { console.error(`FAIL: ${msg}`); process.exit(1); };

async function main() {
  const id = makeIdentity("zentra-interop-ts");
  const client = new ZentraClient(id, "TS reference");
  const r = await client.pair(url, async (code) => { console.log(`code shown: ${code}`); return true; });
  if (!r.ok) fail(`pairing failed: ${r.reason}`);
  if (r.ok && r.serverFp !== expectedFp) fail("server fingerprint differs from the one the server printed");
  console.log("PASS pairing");

  const ws = await client.connect(url, expectedFp);
  const seen = new Map<string, Envelope>();
  const replies = new Map<string, Envelope>();
  ws.on("message", (d: Buffer) => {
    const res = parseEnvelope(d);
    if (!res.ok) fail(`server sent a message that violates messages.json: ${res.error}: ${d.toString().slice(0, 200)}`);
    if (res.ok) { seen.set(res.msg.type, res.msg); if (res.msg.re) replies.set(res.msg.re, res.msg); }
  });
  const waitFor = async (pred: () => boolean, what: string) => {
    for (let i = 0; i < 50 && !pred(); i++) await new Promise((r) => setTimeout(r, 100));
    if (!pred()) fail(`timed out waiting for ${what}`);
  };
  await waitFor(() => seen.has("pc.config") && seen.has("pc.metrics"), "pc.config and pc.metrics");
  console.log("PASS config + metrics conform");

  ws.send(JSON.stringify({ v: 1, id: "i-1", type: "pc.volume.set", payload: { level: 30 } }));
  ws.send(JSON.stringify({ v: 1, id: "i-2", type: "pc.app.launch", payload: { appId: "not-approved" } }));
  ws.send(JSON.stringify({ v: 1, id: "i-3", type: "pc.app.launch", payload: { appId: "x", args: "/c calc" } }));
  await waitFor(() => replies.has("i-1") && replies.has("i-2") && replies.has("i-3"), "command replies");
  if (replies.get("i-1")!.type !== "pc.ack") fail("volume.set was not acknowledged");
  if (replies.get("i-2")!.payload.code !== "permission_denied") fail("unapproved app was not refused");
  if (replies.get("i-3")!.payload.code !== "invalid_message") fail("extra args field was not rejected");
  console.log("PASS commands: ack, allowlist refusal, strict validation");
  ws.close();
  process.exit(0);
}
main().catch((e) => fail(String(e)));
