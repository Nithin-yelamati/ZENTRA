//! Connects zentra-link to this PC: metrics from the sampler, config from the
//! approved controls, and command execution through zentra-core's policy.

use crate::controls::Controls;
use crate::platform;
use crate::stats::Sampler;
use serde_json::{json, Value};
use std::sync::{Arc, Mutex};
use zentra_core::command::{Action, Command, CommandError};
use zentra_link::{Host, HostError};

pub struct DesktopHost {
    pub pc_name: String,
    pub controls: Arc<Mutex<Controls>>,
    pub sampler: Arc<Mutex<Sampler>>,
}

fn not_supported(e: String) -> HostError {
    HostError {
        code: "not_supported",
        message: e,
    }
}

impl DesktopHost {
    pub fn run_actions(actions: Vec<Action>) -> Result<(), HostError> {
        for a in actions {
            match a {
                Action::SetVolume(v) => platform::volume_set(v).map_err(not_supported)?,
                Action::SetMute(m) => platform::volume_mute(m).map_err(not_supported)?,
                Action::Media(m) => platform::media(m).map_err(not_supported)?,
                Action::Keys(k) => platform::keys(&k).map_err(not_supported)?,
                Action::Launch(plan) => platform::launch(&plan).map_err(|e| HostError {
                    code: "not_found",
                    message: e,
                })?,
                Action::Delay(ms) => {
                    std::thread::sleep(std::time::Duration::from_millis(u64::from(ms)))
                }
            }
        }
        Ok(())
    }
}

impl Host for DesktopHost {
    fn metrics(&self) -> Value {
        self.sampler.lock().unwrap().sample()
    }

    fn config(&self) -> Value {
        let c = self.controls.lock().unwrap();
        let apps: Vec<Value> = c
            .file
            .apps
            .iter()
            .map(|a| json!({ "id": a.id, "name": a.name }))
            .collect();
        let macros: Vec<Value> = c
            .file
            .macros
            .iter()
            .filter(|m| c.policy.macros().any(|(id, _)| id == &m.id))
            .map(|m| json!({ "id": m.id, "name": m.name }))
            .collect();
        json!({ "pcName": self.pc_name, "apps": apps, "macros": macros })
    }

    fn execute(&self, cmd: Command) -> Result<(), HostError> {
        // Resolve under the lock, run without it (macros may contain delays).
        let actions = self
            .controls
            .lock()
            .unwrap()
            .policy
            .authorize(&cmd)
            .map_err(|e| match e {
                CommandError::NotAllowlisted(id) => HostError {
                    code: "permission_denied",
                    message: format!("'{id}' isn't approved on this PC"),
                },
                other => HostError {
                    code: "invalid_message",
                    message: other.to_string(),
                },
            })?;
        Self::run_actions(actions)
    }
}
