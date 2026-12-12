// Offline preview build (no Vite, no network): bundles src/ with esbuild and compiles
// Tailwind v4 via its compile() API, scanning source files for class candidates.
// Normal development uses `npm run dev` (Vite + @tailwindcss/vite) inside `tauri dev`.
import { build } from "esbuild";
import { compile } from "tailwindcss";
import { readFileSync, writeFileSync, mkdirSync, readdirSync, statSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const out = join(root, "dist-preview");
const nodePaths = (process.env.NODE_PATH ?? "").split(":").filter(Boolean);
const require = createRequire(join(root, "package.json"));
mkdirSync(out, { recursive: true });

await build({
  entryPoints: [join(root, "src/main.tsx")],
  bundle: true,
  outfile: join(out, "app.js"),
  format: "esm",
  jsx: "automatic",
  minify: true,
  nodePaths,
  // Offline preview only: the Tauri packages are replaced by stand-ins that report "not in Tauri".
  alias: {
    "@tauri-apps/api/core": join(root, "scripts/preview-shims/tauri-core.js"),
    "@tauri-apps/api/event": join(root, "scripts/preview-shims/tauri-event.js"),
    "@tauri-apps/plugin-dialog": join(root, "scripts/preview-shims/tauri-dialog.js"),
  },
  define: { "process.env.NODE_ENV": '"production"' },
  logLevel: "warning",
});

function walk(dir) {
  return readdirSync(dir).flatMap((f) => {
    const p = join(dir, f);
    return statSync(p).isDirectory() ? walk(p) : /\.(tsx?|html)$/.test(f) ? [p] : [];
  });
}
const candidates = new Set();
for (const f of walk(join(root, "src"))) {
  for (const tok of readFileSync(f, "utf8").split(/[\s"'`{}<>;]+/)) if (tok) candidates.add(tok);
}

const twDir = dirname(require.resolve("tailwindcss/package.json"));
const compiler = await compile(readFileSync(join(root, "src/styles/app.css"), "utf8"), {
  base: join(root, "src/styles"),
  loadStylesheet: async (id, base) => {
    const path = id === "tailwindcss" ? join(twDir, "index.css") : id.startsWith("tailwindcss/") ? join(twDir, id.slice(12)) : resolve(base, id);
    return { path, base: dirname(path), content: readFileSync(path, "utf8") };
  },
});
writeFileSync(join(out, "app.css"), compiler.build([...candidates]));

writeFileSync(join(out, "index.html"), `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>ZENTRA</title><link rel="stylesheet" href="app.css"></head>
<body><div id="root"></div><script type="module" src="app.js"></script></body></html>
`);
console.log(`preview built → ${out} (${candidates.size} candidate tokens scanned)`);
