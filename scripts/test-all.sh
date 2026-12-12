#!/usr/bin/env bash
# Runs every test suite that does not need an Android SDK or Windows.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"

echo "▶ protocol reference (TypeScript)"
TSX="tsx"; command -v tsx >/dev/null || TSX="npx tsx"
(cd "$root/communication/reference" && $TSX --test --test-timeout=10000 test/*.test.ts)

echo "▶ zentra-core (Rust)"
(cd "$root/crates/zentra-core" && cargo test --quiet && cargo clippy --quiet --all-targets -- -D warnings)

echo "✔ all runnable suites passed"
