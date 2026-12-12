# ZENTRA Protocol v1

Normative spec. The executable reference is `communication/reference/`.

> **V1 role assignment (ADR-010):** the Windows PC runs the server and the phone is the client (pairing initiator). The protocol is unchanged apart from which device plays which role. When the spec and the reference disagree, that is a bug that must be fixed in one of them.

## 1. Identity
* Each install generates an ECDSA P-256 key and a self-signed X.509 certificate (CN = `zentra-<random>`, validity 20 years).
* **Fingerprint** = lowercase hex SHA-256 of the certificate DER, 64 characters.
* **Device ID** = the first 16 hex characters of the fingerprint. It is used only for display and discovery and is **never** used for authentication.

## 2. Discovery (mDNS / DNS-SD)
Service type `_zentra._tcp.local.`, advertised by the server. In V1 that is the Windows companion, while it is running.

| TXT key | Example | Notes |
|---|---|---|
| `v` | `1` | Protocol version |
| `id` | `3fa9c1e07b22d415` | Device ID (not secret, not trusted) |
| `name` | `NITHIN-PC` | The computer name. Visible to the LAN |
| `os` | `windows` | |

Discovery data is **untrusted** and only drives the UI. Trust comes solely from §4.

## 3. Transport
* TLS 1.3, mutual. The client presents its identity certificate. Certificates are checked by fingerprint pinning, not by a CA chain.
* WebSocket at `wss://<host>:<port>/v1/ws`, with default port 47800.
* USB uses the same protocol to `127.0.0.1:<forwarded>` after `adb forward`.

### 3.1 Session states (server side)
| Peer certificate | State | Allowed messages |
|---|---|---|
| Pinned and not revoked | `authenticated` | All messages for enabled modules |
| Unknown | `pairing` | `pair.*` only. Any other message → `error{code:"unauthenticated"}`, then close 4401 |
| Revoked | — | Close 4403 immediately |

## 4. Pairing (short authentication string with commitment)
Notation: `fpC` = client fingerprint, `fpS` = server fingerprint, each **as observed by the computing side**. `‖` = byte concatenation, `H` = SHA-256. Nonces are 32 random bytes, base64url-encoded on the wire.

```
Client (desktop)                                   Server (Android)
nC ← random(32)
commit = H("ZENTRA-PAIR-v1|commit" ‖ nC ‖ fpC ‖ fpS)
        ── pair.hello {name, platform, commit} ──►
                                                   nS ← random(32)
        ◄── pair.nonce {name, nonce:nS} ──────────
        ── pair.reveal {nonce:nC} ───────────────►
                                                   check commit; on mismatch → pair.abort
code = SAS(nC, nS, fpC, fpS)                       code = SAS(nC, nS, fpC, fpS)
   both screens show the 6-digit code; the user compares them
        ── pair.confirm {accept} ─────────────────►
        ◄── pair.confirm {accept} ─────────────────
   each side pins the peer only if local accept AND remote accept
        ◄── pair.complete {deviceId} ──────────────   session → authenticated
```

`SAS(nC, nS, fpC, fpS) = (BE_uint32(HMAC-SHA256(key = nC ‖ nS, msg = "ZENTRA-SAS-v1|" ‖ fpC ‖ "|" ‖ fpS)[0..4]) mod 1 000 000)`, zero-padded to 6 digits. Fingerprints are hashed as their 64-character ASCII hex.

**Why it resists MITM.** An attacker terminating TLS on both sides makes each victim see the attacker's certificate, so the two victims compute codes over different fingerprints. The client commits to `nC` before it sees `nS`, and the server picks `nS` before it sees `nC`, so the attacker cannot steer both codes to match. Its success probability is about 10⁻⁶ per attempt.

**Limits:**
* A session times out 120 s after `pair.hello`.
* At most one pairing session per server at a time.
* At most 5 failed or aborted sessions per 10 minutes, after which `pair.hello` → `error{code:"rate_limited", retryAfterMs}`.
* Out-of-order messages abort the session.

## 5. Envelope
Text frames carry UTF-8 JSON, at most 64 KiB:
```json
{ "v": 1, "id": "c-17", "type": "pc.volume.set", "re": null, "payload": { "level": 40 } }
```
* `id`: 1–64 characters from `[A-Za-z0-9_-]`, unique per sender per connection.
* `re`: the `id` being answered, or absent.
* Unknown `type`, a wrong `v`, extra or missing fields, or out-of-range values → `error{code:"invalid_message"}`. The connection stays open, but 20 invalid messages in 60 s closes it with code 4429.

Error payload: `{ "code": string, "message": string, "retryAfterMs"?: number }`.
Codes: `invalid_message`, `unauthenticated`, `rate_limited`, `module_unavailable`, `permission_denied`, `not_found`, `conflict`, `insufficient_storage`, `not_supported`, `internal`.

### 5.1 Binary frames
```
0      1         5               13
┌──────┬─────────┬───────────────┬──────────── … ┐
│ kind │ stream  │ offset / pts  │ data (≤1 MiB) │
│ u8   │ u32 BE  │ u64 BE        │               │
└──────┴─────────┴───────────────┴───────────────┘
kind: 1 = video NAL (pts µs), 2 = audio (pts µs), 3 = file chunk (byte offset)
```

## 6. Message catalogue (v1)
The machine-readable version is `messages.json`, which the reference validator uses. Summary:

| Type | Direction | Payload |
|---|---|---|
| `pair.hello` | C→S | `name` (1–64), `platform` (enum `windows`,`linux`,`macos`,`android`), `commit` (64 hex) |
| `pair.nonce` | S→C | `name`, `nonce` (b64url, 32 B) |
| `pair.reveal` | C→S | `nonce` |
| `pair.confirm` | both | `accept` (bool) |
| `pair.complete` | S→C | `deviceId` (16 hex) |
| `pair.abort` | both | `reason` (enum) |
| `device.info` | C→S request | → `name`, `osv`, `model`, `modules[]`, `battery?` |
| `module.activate` / `module.deactivate` | C→S | `module` (enum `pc`,`cam`,`cloud`,`webcam`) |
| `pc.metrics` | PC→phone event, 1 Hz | `cpu` (0–100), `ramUsed`, `ramTotal`, `disks[]`, `netRx`/`netTx` (bytes/s), `volume?` (0–100) and `muted?` (absent when there is no audio device), `battery?`, `tempC?` (absent if unsupported) |
| `pc.config` | PC→phone, on connect and on change | `pcName`, `apps[{id,name}]`, `macros[{id,name}]`. Only items the PC owner approved |
| `pc.ack` | PC→phone reply | Empty. Sent with `re` when a command succeeded. Failures reply with `error` |
| `pc.volume.set` | phone→PC | `level` (int 0–100) |
| `pc.volume.mute` | phone→PC | `muted` (bool) |
| `pc.media` | phone→PC | `action` (enum `play_pause`,`next`,`previous`,`stop`) |
| `pc.app.launch` | phone→PC | `appId` (allowlist key, `[a-z0-9-]{1,32}`). **No path or arguments are accepted from the phone** |
| `pc.macro.run` | phone→PC | `macroId` (allowlist key) |
| `cam.start` | C→S | `camera` (`front`,`back`), `width`, `height`, `fps`, `purpose` (`security`,`webcam`) |
| `cam.stop`, `cam.snapshot`, `cam.record.start`, `cam.record.stop` | C→S | — |
| `cam.motion` | S→C event | `score` (0–1), `ts` |
| `fs.list` | C→S | `path` (logical, see §7), `cursor?` |
| `fs.mkdir`, `fs.rename`, `fs.delete` | C→S | `path`, plus `newName` for rename. **Delete requires `confirm: true`** in the payload, and the desktop UI sets it only after an explicit dialog |
| `fs.upload.begin` | C→S | `path`, `size`, `sha256`; → `uploadId`, `receivedBytes` (resume point) |
| `fs.upload.commit` | C→S | `uploadId` |
| `fs.download.begin` | C→S | `path`, `offset` |
| `fs.usage` | C→S | → `totalBytes`, `freeBytes` (of the chosen SAF volume) |

## 7. Logical paths
Paths are relative to the user-selected storage root: `/`-separated with no leading `/`. Each segment:
* is 1–255 bytes of UTF-8
* is not `.` or `..`
* contains none of `\ / : * ? " < > |` or NUL/control characters
* has no trailing space or dot
* is not a Windows-reserved name (`CON`, `PRN`, `AUX`, `NUL`, `COM1–9`, `LPT1–9`), so files can round-trip to Windows

The whole path must be Unicode NFC-normalized, so visually identical names cannot alias each other. There are at most 32 segments and 1024 bytes in total. The empty string means the storage root and is accepted only where a message allows it (for example `fs.list`). The reference implementation is `zentra_core::path_guard`.
