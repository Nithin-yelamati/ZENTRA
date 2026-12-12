# Threat Model

## Assets
Camera and microphone streams, files on the phone, control of the PC (volume, media, launching allowlisted apps), and the identity keys on both devices.

## Adversaries
| Adversary | Capability | In scope |
|---|---|---|
| Other device on the same LAN | Scan ports, read mDNS, connect, send arbitrary bytes | Yes |
| Active LAN attacker (ARP spoofing, rogue AP) | Intercept and modify traffic between PC and phone | Yes |
| Malicious paired phone | Send any valid protocol message | Yes: commands are still validated and allowlisted |
| Internet attacker | — | Only if the user port-forwards. Nothing listens beyond the LAN by default, and the docs warn against forwarding |
| Physical access to an unlocked device | Full access | No (that's an OS concern) |

## Controls → threats
| Threat | Control | Evidence |
|---|---|---|
| Stranger connects and streams the camera | Every non-pairing message requires a pinned certificate; others get 4401 | `pairing.test.ts`: "unpaired client cannot use module messages" |
| MITM during pairing | SAS numeric comparison, bound to both certificate fingerprints, with commit-then-reveal | "active MITM … caught", "transparent relay … caught", mutation-tested |
| Brute-forcing pairing | 5 failed sessions per 10 min, one session at a time, 120 s timeout | rate-limit, busy and timeout tests |
| Lost or old PC keeps access | Revocation on either side; revoked fingerprints are refused with 4403 | "revoked device is refused" |
| Phone runs arbitrary commands on the PC | No shell. `appId`/`macroId` resolve to an allowlist the PC owner created. Extra fields are rejected | `zentra_core::command` tests, envelope tests |
| Path traversal in Personal Cloud | Segment validation, reserved names, NFC rule, canonicalized containment check (symlinks) | `path_guard` tests (TS and Rust), symlink mutation test |
| Malformed or oversized input | Strict schema, 64 KiB text frame limit, 1 MiB binary limit, 20 invalid messages per minute closes the connection | envelope tests |
| Silent recording | Android FGS notification and an in-app recording indicator. Recording only on explicit command. Camera and mic permissions are never bypassed | Design only (Phase 6) |
| Key theft from disk | Android Keystore (non-exportable). DPAPI on Windows | Design only (Phase 3) |

## Known residual risks
* mDNS reveals the device name and module list to the LAN. The name is user-editable.
* The pairing rate limit is global, so a LAN attacker can block pairing (denial of service) but cannot break it.
* SAS security depends on users actually comparing the codes (see R12).
