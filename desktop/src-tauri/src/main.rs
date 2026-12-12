#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod controls;
mod host;
mod platform;
mod stats;

use controls::{AppDto, Controls, MacroDto};
use host::DesktopHost;
use serde::Serialize;
use serde_json::Value;
use std::collections::{HashMap, VecDeque};
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};
use tauri::menu::{MenuBuilder, MenuItemBuilder};
use tauri::tray::TrayIconBuilder;
use tauri::{AppHandle, Emitter, Manager, State, WindowEvent};
use zentra_core::command::Command;
use zentra_link::{crypto, DeviceInfo, Host, Identity, Link, LinkEvent, TrustStore, DEFAULT_PORT};

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct Activity {
    at: u64,
    kind: String,
    text: String,
}

struct AppState {
    pc_name: String,
    fingerprint: String,
    link: Mutex<Option<Link>>,
    link_error: Mutex<Option<String>>,
    controls: Arc<Mutex<Controls>>,
    host: Arc<DesktopHost>,
    activity: Mutex<VecDeque<Activity>>,
    _mdns: Mutex<Option<mdns_sd::ServiceDaemon>>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct Status {
    running: bool,
    error: Option<String>,
    port: u16,
    pc_name: String,
    device_id: String,
    addresses: Vec<String>,
    pairing_mode: bool,
}

fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or_default()
}

fn pc_name() -> String {
    std::env::var("COMPUTERNAME")
        .or_else(|_| std::env::var("HOSTNAME"))
        .unwrap_or_else(|_| "My PC".into())
}

fn link(state: &AppState) -> Result<Link, String> {
    state.link.lock().unwrap().clone().ok_or_else(|| {
        state
            .link_error
            .lock()
            .unwrap()
            .clone()
            .unwrap_or_else(|| "The ZENTRA service is still starting.".into())
    })
}

fn log(state: &AppState, app: &AppHandle, kind: &str, text: String) {
    let a = Activity {
        at: now_ms(),
        kind: kind.into(),
        text,
    };
    {
        let mut q = state.activity.lock().unwrap();
        q.push_front(a.clone());
        q.truncate(50);
    }
    let _ = app.emit("zentra-activity", &a);
}

fn show_main(app: &AppHandle) {
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.unminimize();
        let _ = w.show();
        let _ = w.set_focus();
    }
}

// ───────────── commands ─────────────

#[tauri::command]
fn get_status(state: State<'_, AppState>) -> Status {
    let l = state.link.lock().unwrap().clone();
    let port = l.as_ref().map(|l| l.port()).unwrap_or(DEFAULT_PORT);
    let addresses = local_ip_address::list_afinet_netifas()
        .map(|v| {
            v.into_iter()
                .filter(|(_, ip)| {
                    ip.is_ipv4() && !ip.is_loopback() && !ip.to_string().starts_with("169.254.")
                })
                .map(|(_, ip)| format!("{ip}:{port}"))
                .collect()
        })
        .unwrap_or_default();
    Status {
        running: l.is_some(),
        error: state.link_error.lock().unwrap().clone(),
        port,
        pc_name: state.pc_name.clone(),
        device_id: crypto::device_id(&state.fingerprint),
        addresses,
        pairing_mode: l.map(|l| l.pairing_mode()).unwrap_or(false),
    }
}

#[tauri::command]
fn get_stats(state: State<'_, AppState>) -> Value {
    state.host.metrics()
}

#[tauri::command]
fn list_devices(state: State<'_, AppState>) -> Result<Vec<DeviceInfo>, String> {
    Ok(link(&state)?.devices())
}

#[tauri::command]
fn revoke_device(
    state: State<'_, AppState>,
    app: AppHandle,
    fingerprint: String,
) -> Result<(), String> {
    let l = link(&state)?;
    let name = l
        .devices()
        .into_iter()
        .find(|d| d.fingerprint == fingerprint)
        .map(|d| d.name)
        .unwrap_or_default();
    l.revoke(&fingerprint)?;
    log(
        &state,
        &app,
        "revoke",
        format!("Removed {name}. It can no longer connect."),
    );
    let _ = app.emit("zentra-devices", ());
    Ok(())
}

#[tauri::command]
fn set_pairing_mode(state: State<'_, AppState>, on: bool) -> Result<(), String> {
    link(&state)?.set_pairing_mode(on);
    Ok(())
}

#[tauri::command]
fn respond_pairing(state: State<'_, AppState>, accept: bool) -> Result<bool, String> {
    Ok(link(&state)?.respond_pairing(accept))
}

#[tauri::command]
fn list_apps(state: State<'_, AppState>) -> Vec<AppDto> {
    state.controls.lock().unwrap().file.apps.clone()
}

#[tauri::command]
fn add_app(
    state: State<'_, AppState>,
    app: AppHandle,
    name: String,
    exe: String,
) -> Result<AppDto, String> {
    let added = state.controls.lock().unwrap().add_app(&name, &exe)?;
    if let Ok(l) = link(&state) {
        l.config_changed();
    }
    log(
        &state,
        &app,
        "config",
        format!("Approved app {}", added.name),
    );
    Ok(added)
}

#[tauri::command]
fn remove_app(state: State<'_, AppState>, id: String) -> Result<(), String> {
    state.controls.lock().unwrap().remove_app(&id)?;
    if let Ok(l) = link(&state) {
        l.config_changed();
    }
    Ok(())
}

#[tauri::command]
fn list_macros(state: State<'_, AppState>) -> Vec<MacroDto> {
    state.controls.lock().unwrap().file.macros.clone()
}

#[tauri::command]
fn save_macro(
    state: State<'_, AppState>,
    app: AppHandle,
    item: MacroDto,
) -> Result<MacroDto, String> {
    let saved = state.controls.lock().unwrap().save_macro(item)?;
    if let Ok(l) = link(&state) {
        l.config_changed();
    }
    log(
        &state,
        &app,
        "config",
        format!("Saved macro {}", saved.name),
    );
    Ok(saved)
}

#[tauri::command]
fn delete_macro(state: State<'_, AppState>, id: String) -> Result<(), String> {
    state.controls.lock().unwrap().delete_macro(&id)?;
    if let Ok(l) = link(&state) {
        l.config_changed();
    }
    Ok(())
}

/// Lets the PC user try a macro or app from the PC itself, through the same policy path.
#[tauri::command]
async fn test_control(state: State<'_, AppState>, kind: String, id: String) -> Result<(), String> {
    let cmd = match kind.as_str() {
        "macro" => Command::RunMacro(id),
        "app" => Command::LaunchApp(id),
        _ => return Err("unknown control".into()),
    };
    let host = state.host.clone();
    tauri::async_runtime::spawn_blocking(move || host.execute(cmd))
        .await
        .map_err(|e| e.to_string())?
        .map_err(|e| e.message)
}

#[tauri::command]
fn recent_activity(state: State<'_, AppState>) -> Vec<Activity> {
    state.activity.lock().unwrap().iter().cloned().collect()
}

// ───────────── startup ─────────────

fn load_identity(dir: &PathBuf) -> Result<Identity, String> {
    let path = dir.join("identity.bin");
    if let Ok(enc) = std::fs::read(&path) {
        if let Some(id) = platform::unprotect(&enc)
            .ok()
            .and_then(|b| Identity::from_bytes(&b))
        {
            return Ok(id);
        }
    }
    let id = Identity::generate()?;
    std::fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    std::fs::write(&path, platform::protect(&id.to_bytes())?).map_err(|e| e.to_string())?;
    Ok(id)
}

fn advertise(name: &str, device_id: &str, port: u16) -> Result<mdns_sd::ServiceDaemon, String> {
    let daemon = mdns_sd::ServiceDaemon::new().map_err(|e| e.to_string())?;
    let label: String = name
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '-' })
        .take(40)
        .collect();
    let host = format!(
        "{}-zentra.local.",
        if label.is_empty() { "pc" } else { &label }
    );
    let mut props = HashMap::new();
    props.insert("v".to_string(), "1".to_string());
    props.insert("id".to_string(), device_id.to_string());
    props.insert("name".to_string(), name.to_string());
    props.insert("os".to_string(), "windows".to_string());
    let info = mdns_sd::ServiceInfo::new("_zentra._tcp.local.", name, &host, "", port, props)
        .map_err(|e| e.to_string())?
        .enable_addr_auto();
    daemon.register(info).map_err(|e| e.to_string())?;
    Ok(daemon)
}

fn describe(ev: &LinkEvent) -> (&'static str, String) {
    match ev {
        LinkEvent::PairingRequest { peer_name, .. } => {
            ("pair", format!("{peer_name} wants to pair"))
        }
        LinkEvent::PairingFinished {
            ok: true,
            peer_name,
            ..
        } => ("pair", format!("Paired with {peer_name}")),
        LinkEvent::PairingFinished {
            ok: false,
            peer_name,
            reason,
        } => (
            "error",
            format!(
                "Pairing with {} failed ({reason})",
                if peer_name.is_empty() {
                    "a phone"
                } else {
                    peer_name
                }
            ),
        ),
        LinkEvent::Connected { name, .. } => ("connect", format!("{name} connected")),
        LinkEvent::Disconnected { name, .. } => ("disconnect", format!("{name} disconnected")),
        LinkEvent::CommandRan {
            name,
            command,
            ok: true,
            ..
        } => ("command", format!("{name}: {command}")),
        LinkEvent::CommandRan {
            name,
            command,
            detail,
            ..
        } => ("error", format!("{name}: {command} failed: {detail}")),
    }
}

fn main() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .setup(|app| {
            let dir = app.path().app_config_dir().map_err(|e| e.to_string())?;
            let identity = load_identity(&dir)?;
            let name = pc_name();
            let controls = Arc::new(Mutex::new(Controls::load(&dir.join("controls.json"))));
            let host = Arc::new(DesktopHost {
                pc_name: name.clone(),
                controls: controls.clone(),
                sampler: Arc::new(Mutex::new(stats::Sampler::new())),
            });
            app.manage(AppState {
                pc_name: name.clone(),
                fingerprint: identity.fingerprint(),
                link: Mutex::new(None),
                link_error: Mutex::new(None),
                controls,
                host: host.clone(),
                activity: Mutex::new(VecDeque::new()),
                _mdns: Mutex::new(None),
            });

            let (tx, mut rx) = tokio::sync::mpsc::unbounded_channel::<LinkEvent>();
            let handle = app.handle().clone();
            let trust = TrustStore::load(&dir.join("trust.json"));
            tauri::async_runtime::spawn(async move {
                let state = handle.state::<AppState>();
                match Link::start(&identity, &name, DEFAULT_PORT, trust, host, tx).await {
                    Ok(l) => {
                        match advertise(&name, &crypto::device_id(&identity.fingerprint()), l.port()) {
                            Ok(d) => *state._mdns.lock().unwrap() = Some(d),
                            Err(e) => log(&state, &handle, "error", format!("Network discovery unavailable: {e}. Phones can still connect by address.")),
                        }
                        *state.link.lock().unwrap() = Some(l);
                        let _ = handle.emit("zentra-status", ());
                    }
                    Err(e) => {
                        *state.link_error.lock().unwrap() = Some(e.clone());
                        log(&state, &handle, "error", e);
                        let _ = handle.emit("zentra-status", ());
                    }
                }
                while let Some(ev) = rx.recv().await {
                    let (kind, text) = describe(&ev);
                    log(&state, &handle, kind, text);
                    if matches!(ev, LinkEvent::PairingRequest { .. }) {
                        show_main(&handle);
                    }
                    if matches!(ev, LinkEvent::Connected { .. } | LinkEvent::Disconnected { .. } | LinkEvent::PairingFinished { .. }) {
                        let _ = handle.emit("zentra-devices", ());
                    }
                    let _ = handle.emit("zentra-event", &ev);
                }
            });

            let open = MenuItemBuilder::with_id("open", "Open ZENTRA").build(app)?;
            let pair = MenuItemBuilder::with_id("pair", "Pair a phone").build(app)?;
            let quit = MenuItemBuilder::with_id("quit", "Quit ZENTRA").build(app)?;
            let menu = MenuBuilder::new(app).items(&[&open, &pair, &quit]).build()?;
            let mut tray = TrayIconBuilder::with_id("zentra").tooltip("ZENTRA").menu(&menu).on_menu_event(|app, ev| {
                match ev.id().as_ref() {
                    "open" => show_main(app),
                    "pair" => {
                        show_main(app);
                        let _ = app.emit("zentra-navigate", "pair");
                    }
                    "quit" => app.exit(0),
                    _ => {}
                }
            });
            if let Some(icon) = app.default_window_icon() {
                tray = tray.icon(icon.clone());
            }
            tray.build(app)?;
            Ok(())
        })
        .on_window_event(|window, event| {
            // Closing the window keeps ZENTRA running in the tray so phones stay connected.
            if let WindowEvent::CloseRequested { api, .. } = event {
                let _ = window.hide();
                api.prevent_close();
            }
        })
        .invoke_handler(tauri::generate_handler![
            get_status,
            get_stats,
            list_devices,
            revoke_device,
            set_pairing_mode,
            respond_pairing,
            list_apps,
            add_app,
            remove_app,
            list_macros,
            save_macro,
            delete_macro,
            test_control,
            recent_activity
        ])
        .run(tauri::generate_context!())
        .expect("error while running ZENTRA");
}
