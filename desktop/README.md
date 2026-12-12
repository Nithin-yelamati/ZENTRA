# ZENTRA Desktop: Windows companion (V1)

* `src/`: React + TypeScript + Tailwind UI. Pages: Home (live stats, phones, activity), Phones (pairing, revoke), Apps (allowlist), Macros (editor), Settings, Help. All data comes through `services/runtime.ts` (Tauri `invoke` and events). In a plain browser it shows a labelled *browser preview* state, never sample data.
* `src-tauri/`: Rust backend.

| File | Purpose |
|---|---|
| `main.rs` | State, Tauri commands, event bridge, mDNS advertising, tray, close-to-tray |
| `host.rs` | Implements `zentra_link::Host`: metrics, `pc.config`, command execution through `zentra_core::Policy` |
| `platform.rs` | Windows: Core Audio volume and mute, `SendInput` media keys and key combos, DPAPI, direct process launch (no shell) |
| `stats.rs` | sysinfo sampler (CPU, RAM, disks, network rates), cached about 0.8 s, sampled only on demand |
| `controls.rs` | Approved apps and macros, persisted as JSON, validated by `zentra-core` |

Data lives in `%APPDATA%\com.nithinyelamati.zentra\`: `identity.bin` (DPAPI-encrypted), `trust.json` (paired phones), `controls.json`.

```bash
npm install
npm run tauri dev       # Windows, with Rust and the Tauri prerequisites
npx tauri build         # NSIS installer in src-tauri/target/release/bundle/nsis/
npm run preview:offline # UI-only preview without Tauri (uses scripts/preview-shims)
```
