// Offline preview stand-in. The real app uses @tauri-apps/api; here every call fails loudly.
export function invoke() { return Promise.reject(new Error("runtime_unavailable")); }
