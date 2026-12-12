// Logical path validation (PROTOCOL.md §7). Mirrors crates/zentra-core/src/path_guard.rs.
const FORBIDDEN = /[\\/:*?"<>|\u0000-\u001f\u007f]/;
const RESERVED = /^(con|prn|aux|nul|com[1-9]|lpt[1-9])(\..*)?$/i;

export function validateSegment(seg: string): string | null {
  const len = Buffer.byteLength(seg, "utf8");
  if (len === 0) return "empty segment";
  if (len > 255) return "segment too long";
  if (seg === "." || seg === "..") return "relative segment not allowed";
  if (FORBIDDEN.test(seg)) return "forbidden character";
  if (seg.endsWith(" ") || seg.endsWith(".")) return "trailing space or dot";
  if (RESERVED.test(seg)) return "reserved name";
  return null;
}

export function validateLogicalPath(p: string, opts: { allowRoot?: boolean } = {}): string | null {
  if (p === "") return opts.allowRoot ? null : "root not allowed here";
  if (Buffer.byteLength(p, "utf8") > 1024) return "path too long";
  if (p.normalize("NFC") !== p) return "path must be NFC-normalized";
  const segs = p.split("/");
  if (segs.length > 32) return "too many segments";
  for (const s of segs) {
    const e = validateSegment(s);
    if (e) return e;
  }
  return null;
}
