# ZENTRA Desktop (Windows companion)

**Status:** The UI shell, design system and themes are built and screenshot-checked. The Tauri backend (`src-tauri/`) is not created yet.

## Icons: one change needed on a networked machine
This preview imports Lucide icons through `react-icons/lu`, because `lucide-react` couldn't be installed offline. They are the same icon set. Before the first real build:

1. Run `npm i`.
2. Replace `react-icons/lu` imports with `lucide-react`. The names change, for example `LuHouse` → `House` and `LuCctv` → `Cctv`.
3. Replace `IconType` in `modules/registry.ts` with `LucideIcon`.

## Run
* **Offline preview** (what was verified here): `npm run preview:offline`, then serve `dist-preview/`.
* **Normal dev** (needs `npm i`, Rust and the Tauri prerequisites): `npm run tauri dev`. Scaffold `src-tauri` with `npm create tauri-app` settings matching `vite.config.ts` (port 1420), then add `zentra-core` as a path dependency.

## Rules
* All data comes from `src/services/runtime.ts`. No sample data in production code (ADR-009).
* Design tokens live in `src/styles/app.css`. Module accents are blue (PC Control), violet (Camera), teal (Cloud) and coral (Webcam).
