// Pairing cryptography for ZENTRA protocol v1 (see PROTOCOL.md §4).
// Uses only node:crypto. Kotlin and Rust ports must reproduce test-vectors.json.
import { createHash, createHmac, randomBytes, timingSafeEqual } from "node:crypto";

const COMMIT_LABEL = Buffer.from("ZENTRA-PAIR-v1|commit", "ascii");
const SAS_LABEL = "ZENTRA-SAS-v1|";
const FP_RE = /^[0-9a-f]{64}$/;

export function assertFingerprint(fp: string): void {
  if (!FP_RE.test(fp)) throw new Error("fingerprint must be 64 lowercase hex chars");
}

/** SHA-256 of a certificate's DER bytes, lowercase hex. */
export function fingerprintOfDer(der: Buffer): string {
  return createHash("sha256").update(der).digest("hex");
}

export function deviceIdOf(fp: string): string {
  assertFingerprint(fp);
  return fp.slice(0, 16);
}

export function newNonce(): Buffer {
  return randomBytes(32);
}

export function b64u(buf: Buffer): string {
  return buf.toString("base64url");
}

export function fromB64u(s: string): Buffer {
  const b = Buffer.from(s, "base64url");
  if (b.length !== 32 || b64u(b) !== s) throw new Error("nonce must be 32 bytes base64url (no padding)");
  return b;
}

export function commitment(nC: Buffer, fpC: string, fpS: string): string {
  assertFingerprint(fpC);
  assertFingerprint(fpS);
  return createHash("sha256")
    .update(COMMIT_LABEL)
    .update(nC)
    .update(Buffer.from(fpC, "ascii"))
    .update(Buffer.from(fpS, "ascii"))
    .digest("hex");
}

export function commitmentMatches(expectedHex: string, nC: Buffer, fpC: string, fpS: string): boolean {
  const actual = Buffer.from(commitment(nC, fpC, fpS), "hex");
  const expected = Buffer.from(expectedHex, "hex");
  return expected.length === actual.length && timingSafeEqual(expected, actual);
}

/** 6-digit short authentication string. */
export function sas(nC: Buffer, nS: Buffer, fpC: string, fpS: string): string {
  assertFingerprint(fpC);
  assertFingerprint(fpS);
  const mac = createHmac("sha256", Buffer.concat([nC, nS]))
    .update(`${SAS_LABEL}${fpC}|${fpS}`, "ascii")
    .digest();
  return String(mac.readUInt32BE(0) % 1_000_000).padStart(6, "0");
}
