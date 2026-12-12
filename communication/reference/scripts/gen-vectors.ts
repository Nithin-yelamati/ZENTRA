// Generates protocol/test-vectors.json from fixed inputs. Re-run only when the protocol changes.
import { createHash } from "node:crypto";
import { writeFileSync } from "node:fs";
import { join } from "node:path";
import { commitment, sas } from "../src/crypto";

const h = (s: string) => createHash("sha256").update(s).digest();
const cases = ["alpha", "beta", "gamma", "delta"].map((label) => {
  const nC = h(`nC-${label}`), nS = h(`nS-${label}`);
  const fpC = h(`fpC-${label}`).toString("hex"), fpS = h(`fpS-${label}`).toString("hex");
  return { label, nC: nC.toString("hex"), nS: nS.toString("hex"), fpC, fpS, commit: commitment(nC, fpC, fpS), sas: sas(nC, nS, fpC, fpS) };
});
writeFileSync(
  join(__dirname, "..", "..", "protocol", "test-vectors.json"),
  JSON.stringify({ description: "ZENTRA v1 pairing vectors. nC/nS are raw nonce bytes in hex (base64url on the wire).", pairing: cases }, null, 2) + "\n",
);
console.log(cases.map((c) => `${c.label}: ${c.sas}`).join("\n"));
