# Contributing to ZENTRA

Thanks for helping! A few ground rules keep ZENTRA honest and secure.

1. **No fake data in production paths.** UI reads from `desktop/src/services/runtime.ts`. Sample data belongs in tests or in a clearly labelled dev preview.
2. **Protocol changes start in the spec.** Update `communication/protocol/` and the reference implementation first, regenerate `test-vectors.json` (`npm run vectors`), then port to Kotlin and Rust.
3. **Security logic goes in `crates/zentra-core`** with tests, not in platform code.
4. **A feature is done when it's tested.** Mark it ✅ in `docs/development/IMPLEMENTATION_CHECKLIST.md` only once tests pass.
5. **Check licences** before copying code from other projects.

Before opening a PR, run `./scripts/test-all.sh`, plus the Android and desktop builds if you touched them.

Write copy in sentence case and plain words. Error messages say what happened and how to fix it.
