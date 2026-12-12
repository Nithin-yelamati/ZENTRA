//! Windows integrations. Every function here receives already-validated, allowlisted
//! input from zentra-core; none of it ever builds a shell command.

use zentra_core::command::{LaunchPlan, MediaAction};

#[cfg(windows)]
mod imp {
    use super::*;
    use windows::core::PCWSTR;
    use windows::Win32::Foundation::{LocalFree, BOOL, HLOCAL};
    use windows::Win32::Media::Audio::Endpoints::IAudioEndpointVolume;
    use windows::Win32::Media::Audio::{
        eConsole, eRender, IMMDeviceEnumerator, MMDeviceEnumerator,
    };
    use windows::Win32::Security::Cryptography::{
        CryptProtectData, CryptUnprotectData, CRYPTPROTECT_UI_FORBIDDEN, CRYPT_INTEGER_BLOB,
    };
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, CLSCTX_ALL, COINIT_MULTITHREADED,
    };
    use windows::Win32::UI::Input::KeyboardAndMouse::*;

    fn endpoint() -> Result<IAudioEndpointVolume, String> {
        unsafe {
            // S_FALSE / RPC_E_CHANGED_MODE just mean COM is already initialised on this thread.
            let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
            let en: IMMDeviceEnumerator = CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_ALL)
                .map_err(|e| format!("audio: {e}"))?;
            let dev = en
                .GetDefaultAudioEndpoint(eRender, eConsole)
                .map_err(|_| "No audio output device found".to_string())?;
            dev.Activate::<IAudioEndpointVolume>(CLSCTX_ALL, None)
                .map_err(|e| format!("audio: {e}"))
        }
    }

    pub fn volume_get() -> Result<(u8, bool), String> {
        let ep = endpoint()?;
        unsafe {
            let level = ep.GetMasterVolumeLevelScalar().map_err(|e| e.to_string())?;
            let muted = ep.GetMute().map_err(|e| e.to_string())?.as_bool();
            Ok(((level * 100.0).round().clamp(0.0, 100.0) as u8, muted))
        }
    }

    pub fn volume_set(level: u8) -> Result<(), String> {
        let ep = endpoint()?;
        unsafe {
            ep.SetMasterVolumeLevelScalar(f32::from(level.min(100)) / 100.0, std::ptr::null())
                .map_err(|e| e.to_string())
        }
    }

    pub fn volume_mute(muted: bool) -> Result<(), String> {
        let ep = endpoint()?;
        unsafe {
            ep.SetMute(BOOL::from(muted), std::ptr::null())
                .map_err(|e| e.to_string())
        }
    }

    fn key_input(vk: VIRTUAL_KEY, up: bool) -> INPUT {
        let extended = matches!(
            vk,
            VK_UP
                | VK_DOWN
                | VK_LEFT
                | VK_RIGHT
                | VK_HOME
                | VK_END
                | VK_PRIOR
                | VK_NEXT
                | VK_DELETE
                | VK_SNAPSHOT
        );
        let mut flags = KEYBD_EVENT_FLAGS(0);
        if up {
            flags |= KEYEVENTF_KEYUP;
        }
        if extended {
            flags |= KEYEVENTF_EXTENDEDKEY;
        }
        INPUT {
            r#type: INPUT_KEYBOARD,
            Anonymous: INPUT_0 {
                ki: KEYBDINPUT {
                    wVk: vk,
                    wScan: 0,
                    dwFlags: flags,
                    time: 0,
                    dwExtraInfo: 0,
                },
            },
        }
    }

    fn send(vks: &[VIRTUAL_KEY]) -> Result<(), String> {
        let mut inputs: Vec<INPUT> = vks.iter().map(|v| key_input(*v, false)).collect();
        inputs.extend(vks.iter().rev().map(|v| key_input(*v, true)));
        let sent = unsafe { SendInput(&inputs, std::mem::size_of::<INPUT>() as i32) };
        if sent as usize == inputs.len() {
            Ok(())
        } else {
            Err(
                "Windows blocked the key press (an app running as administrator may have focus)"
                    .into(),
            )
        }
    }

    pub fn media(action: MediaAction) -> Result<(), String> {
        send(&[match action {
            MediaAction::PlayPause => VK_MEDIA_PLAY_PAUSE,
            MediaAction::Next => VK_MEDIA_NEXT_TRACK,
            MediaAction::Previous => VK_MEDIA_PREV_TRACK,
            MediaAction::Stop => VK_MEDIA_STOP,
        }])
    }

    fn vk_for(name: &str) -> Option<VIRTUAL_KEY> {
        Some(match name {
            "ctrl" => VK_CONTROL,
            "shift" => VK_SHIFT,
            "alt" => VK_MENU,
            "win" => VK_LWIN,
            "tab" => VK_TAB,
            "esc" => VK_ESCAPE,
            "enter" => VK_RETURN,
            "space" => VK_SPACE,
            "backspace" => VK_BACK,
            "delete" => VK_DELETE,
            "home" => VK_HOME,
            "end" => VK_END,
            "pageup" => VK_PRIOR,
            "pagedown" => VK_NEXT,
            "up" => VK_UP,
            "down" => VK_DOWN,
            "left" => VK_LEFT,
            "right" => VK_RIGHT,
            "printscreen" => VK_SNAPSHOT,
            n if n.len() == 1 && n.as_bytes()[0].is_ascii_lowercase() => {
                VIRTUAL_KEY(u16::from(n.as_bytes()[0].to_ascii_uppercase()))
            }
            n if n.len() == 1 && n.as_bytes()[0].is_ascii_digit() => {
                VIRTUAL_KEY(u16::from(n.as_bytes()[0]))
            }
            n if n.starts_with('f') => {
                let num: u16 = n[1..].parse().ok().filter(|v| (1..=12).contains(v))?;
                VIRTUAL_KEY(VK_F1.0 + num - 1)
            }
            _ => return None,
        })
    }

    pub fn keys(combo: &[String]) -> Result<(), String> {
        let vks: Option<Vec<VIRTUAL_KEY>> = combo.iter().map(|k| vk_for(k)).collect();
        send(&vks.ok_or("Unknown key in macro")?)
    }

    pub fn protect(data: &[u8]) -> Result<Vec<u8>, String> {
        unsafe {
            let input = CRYPT_INTEGER_BLOB {
                cbData: data.len() as u32,
                pbData: data.as_ptr() as *mut u8,
            };
            let mut out = CRYPT_INTEGER_BLOB::default();
            CryptProtectData(
                &input,
                PCWSTR::null(),
                None,
                None,
                None,
                CRYPTPROTECT_UI_FORBIDDEN,
                &mut out,
            )
            .map_err(|e| format!("DPAPI protect failed: {e}"))?;
            let v = std::slice::from_raw_parts(out.pbData, out.cbData as usize).to_vec();
            let _ = LocalFree(HLOCAL(out.pbData as _));
            Ok(v)
        }
    }

    pub fn unprotect(data: &[u8]) -> Result<Vec<u8>, String> {
        unsafe {
            let input = CRYPT_INTEGER_BLOB {
                cbData: data.len() as u32,
                pbData: data.as_ptr() as *mut u8,
            };
            let mut out = CRYPT_INTEGER_BLOB::default();
            CryptUnprotectData(
                &input,
                None,
                None,
                None,
                None,
                CRYPTPROTECT_UI_FORBIDDEN,
                &mut out,
            )
            .map_err(|e| format!("DPAPI unprotect failed: {e}"))?;
            let v = std::slice::from_raw_parts(out.pbData, out.cbData as usize).to_vec();
            let _ = LocalFree(HLOCAL(out.pbData as _));
            Ok(v)
        }
    }
}

#[cfg(not(windows))]
mod imp {
    use super::*;
    const NS: &str = "Only supported on Windows";
    pub fn volume_get() -> Result<(u8, bool), String> {
        Err(NS.into())
    }
    pub fn volume_set(_: u8) -> Result<(), String> {
        Err(NS.into())
    }
    pub fn volume_mute(_: bool) -> Result<(), String> {
        Err(NS.into())
    }
    pub fn media(_: MediaAction) -> Result<(), String> {
        Err(NS.into())
    }
    pub fn keys(_: &[String]) -> Result<(), String> {
        Err(NS.into())
    }
    /// Non-Windows builds exist only for development; the key is stored unencrypted there.
    pub fn protect(d: &[u8]) -> Result<Vec<u8>, String> {
        Ok(d.to_vec())
    }
    pub fn unprotect(d: &[u8]) -> Result<Vec<u8>, String> {
        Ok(d.to_vec())
    }
}

pub use imp::*;

/// Starts an allowlisted program directly (CreateProcessW), never via a shell.
pub fn launch(plan: &LaunchPlan) -> Result<(), String> {
    if !plan.exe.is_file() {
        return Err(format!(
            "{} no longer exists. Update it in ZENTRA on the PC.",
            plan.exe.display()
        ));
    }
    let mut cmd = std::process::Command::new(&plan.exe);
    cmd.args(&plan.args);
    if let Some(dir) = plan.exe.parent() {
        cmd.current_dir(dir);
    }
    cmd.spawn()
        .map(|_| ())
        .map_err(|e| format!("Couldn't start {}: {e}", plan.exe.display()))
}
