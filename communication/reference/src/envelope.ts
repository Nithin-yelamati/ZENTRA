// Envelope + payload validation driven by protocol/messages.json (PROTOCOL.md §5–7).
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { validateLogicalPath, validateSegment } from "./paths";

type Field =
  | { type: "string"; min?: number; max?: number; pattern?: string; optional?: boolean }
  | { type: "int" | "number"; min?: number; max?: number; optional?: boolean }
  | { type: "bool"; optional?: boolean }
  | { type: "enum"; values: string[]; optional?: boolean }
  | { type: "literal"; value: unknown; optional?: boolean }
  | { type: "path" | "segment"; optional?: boolean }
  | { type: "array"; max?: number; items: Field; optional?: boolean }
  | { type: "object"; fields: Record<string, Field>; optional?: boolean };

interface Catalogue {
  version: number;
  limits: { maxTextFrameBytes: number };
  types: Record<string, { auth: boolean; fields: Record<string, Field> }>;
}

export const catalogue: Catalogue = JSON.parse(
  readFileSync(join(__dirname, "..", "..", "protocol", "messages.json"), "utf8"),
);

export interface Envelope {
  v: 1;
  id: string;
  type: string;
  re?: string;
  payload: Record<string, unknown>;
}

export type Result = { ok: true; msg: Envelope } | { ok: false; error: string };

const ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const ENVELOPE_KEYS = new Set(["v", "id", "type", "re", "payload"]);

function isPlainObject(x: unknown): x is Record<string, unknown> {
  return typeof x === "object" && x !== null && !Array.isArray(x);
}

function checkField(name: string, f: Field, val: unknown): string | null {
  switch (f.type) {
    case "string": {
      if (typeof val !== "string") return `${name}: expected string`;
      const len = Buffer.byteLength(val, "utf8");
      if (f.min !== undefined && len < f.min) return `${name}: too short`;
      if (f.max !== undefined && len > f.max) return `${name}: too long`;
      if (f.pattern && !new RegExp(f.pattern).test(val)) return `${name}: bad format`;
      return null;
    }
    case "int":
    case "number": {
      if (typeof val !== "number" || !Number.isFinite(val)) return `${name}: expected number`;
      if (f.type === "int" && !Number.isSafeInteger(val)) return `${name}: expected integer`;
      if (f.min !== undefined && val < f.min) return `${name}: below minimum`;
      if (f.max !== undefined && val > f.max) return `${name}: above maximum`;
      return null;
    }
    case "bool":
      return typeof val === "boolean" ? null : `${name}: expected boolean`;
    case "enum":
      return typeof val === "string" && f.values.includes(val) ? null : `${name}: not an allowed value`;
    case "literal":
      return val === f.value ? null : `${name}: must be ${JSON.stringify(f.value)}`;
    case "path": {
      if (typeof val !== "string") return `${name}: expected string`;
      const e = validateLogicalPath(val, { allowRoot: true });
      return e ? `${name}: ${e}` : null;
    }
    case "segment": {
      if (typeof val !== "string") return `${name}: expected string`;
      const e = validateSegment(val);
      return e ? `${name}: ${e}` : null;
    }
    case "array": {
      if (!Array.isArray(val)) return `${name}: expected array`;
      if (f.max !== undefined && val.length > f.max) return `${name}: too many items`;
      for (let i = 0; i < val.length; i++) {
        const e = checkField(`${name}[${i}]`, f.items, val[i]);
        if (e) return e;
      }
      return null;
    }
    case "object":
      return checkFields(name, f.fields, val);
  }
}

function checkFields(prefix: string, fields: Record<string, Field>, obj: unknown): string | null {
  if (!isPlainObject(obj)) return `${prefix}: expected object`;
  for (const key of Object.keys(obj)) {
    if (!(key in fields)) return `${prefix}.${key}: unexpected field`;
  }
  for (const [key, f] of Object.entries(fields)) {
    const present = Object.prototype.hasOwnProperty.call(obj, key) && obj[key] !== undefined;
    if (!present) {
      if (f.optional) continue;
      return `${prefix}.${key}: missing`;
    }
    const e = checkField(`${prefix}.${key}`, f, obj[key]);
    if (e) return e;
  }
  return null;
}

/** Parse and validate one text frame. Never throws. */
export function parseEnvelope(raw: string | Buffer): Result {
  const size = typeof raw === "string" ? Buffer.byteLength(raw, "utf8") : raw.length;
  if (size > catalogue.limits.maxTextFrameBytes) return { ok: false, error: "frame too large" };
  let data: unknown;
  try {
    data = JSON.parse(typeof raw === "string" ? raw : raw.toString("utf8"));
  } catch {
    return { ok: false, error: "not JSON" };
  }
  if (!isPlainObject(data)) return { ok: false, error: "envelope must be an object" };
  for (const k of Object.keys(data)) if (!ENVELOPE_KEYS.has(k)) return { ok: false, error: `unexpected envelope key ${k}` };
  if (data.v !== 1) return { ok: false, error: "unsupported version" };
  if (typeof data.id !== "string" || !ID_RE.test(data.id)) return { ok: false, error: "bad id" };
  if (data.re !== undefined && data.re !== null && (typeof data.re !== "string" || !ID_RE.test(data.re)))
    return { ok: false, error: "bad re" };
  if (typeof data.type !== "string" || !(data.type in catalogue.types)) return { ok: false, error: "unknown type" };
  const err = checkFields("payload", catalogue.types[data.type].fields, data.payload);
  if (err) return { ok: false, error: err };
  return {
    ok: true,
    msg: { v: 1, id: data.id, type: data.type, re: (data.re as string) ?? undefined, payload: data.payload as Record<string, unknown> },
  };
}

export function requiresAuth(type: string): boolean {
  return catalogue.types[type]?.auth ?? true;
}

let seq = 0;
export function makeEnvelope(type: string, payload: Record<string, unknown>, re?: string): string {
  const env: Record<string, unknown> = { v: 1, id: `m-${++seq}`, type, payload };
  if (re) env.re = re;
  return JSON.stringify(env);
}
