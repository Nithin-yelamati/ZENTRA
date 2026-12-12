//! Approved apps and macros, owned by the PC user and persisted as JSON.
//! zentra-core's Policy is the single place that decides what may run.

use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use zentra_core::command::{AppEntry, MacroStep, MediaAction, Policy};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AppDto {
    pub id: String,
    pub name: String,
    pub exe: String,
    #[serde(default)]
    pub args: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(tag = "type", rename_all = "camelCase", rename_all_fields = "camelCase")]
pub enum StepDto {
    Volume { level: u8 },
    Mute { muted: bool },
    Media { action: String },
    Launch { app_id: String },
    Keys { keys: Vec<String> },
    Delay { ms: u32 },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MacroDto {
    pub id: String,
    pub name: String,
    pub steps: Vec<StepDto>,
}

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct ControlsFile {
    pub apps: Vec<AppDto>,
    pub macros: Vec<MacroDto>,
}

pub struct Controls {
    path: PathBuf,
    pub file: ControlsFile,
    pub policy: Policy,
}

fn media_from(s: &str) -> Result<MediaAction, String> {
    Ok(match s {
        "play_pause" => MediaAction::PlayPause,
        "next" => MediaAction::Next,
        "previous" => MediaAction::Previous,
        "stop" => MediaAction::Stop,
        _ => return Err(format!("Unknown media action {s}")),
    })
}

fn to_step(s: &StepDto) -> Result<MacroStep, String> {
    Ok(match s {
        StepDto::Volume { level } => MacroStep::Volume(*level),
        StepDto::Mute { muted } => MacroStep::Mute(*muted),
        StepDto::Media { action } => MacroStep::Media(media_from(action)?),
        StepDto::Launch { app_id } => MacroStep::Launch(app_id.clone()),
        StepDto::Keys { keys } => {
            MacroStep::Keys(keys.iter().map(|k| k.to_ascii_lowercase()).collect())
        }
        StepDto::Delay { ms } => MacroStep::DelayMs(*ms),
    })
}

/// Lowercase, hyphenated id from a display name, unique among `taken`.
pub fn slug(name: &str, taken: &[String]) -> String {
    let mut base: String = name
        .to_ascii_lowercase()
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '-' })
        .collect::<String>()
        .split('-')
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join("-");
    base.truncate(24);
    if base.is_empty() {
        base = "item".into();
    }
    let mut id = base.clone();
    let mut n = 2;
    while taken.contains(&id) {
        id = format!("{base}-{n}");
        n += 1;
    }
    id
}

impl Controls {
    pub fn load(path: &Path) -> Self {
        let file: ControlsFile = std::fs::read(path)
            .ok()
            .and_then(|b| serde_json::from_slice(&b).ok())
            .unwrap_or_default();
        let mut c = Controls {
            path: path.to_path_buf(),
            file,
            policy: Policy::default(),
        };
        c.rebuild();
        c
    }

    /// Rebuilds the policy; entries that no longer validate are dropped from the policy
    /// (so they can't run) but kept in the file so the user can fix them.
    fn rebuild(&mut self) {
        let mut p = Policy::default();
        for a in &self.file.apps {
            let _ = p.add_app(
                &a.id,
                AppEntry {
                    display_name: a.name.clone(),
                    exe: PathBuf::from(&a.exe),
                    args: a.args.clone(),
                },
            );
        }
        for m in &self.file.macros {
            if let Ok(steps) = m.steps.iter().map(to_step).collect::<Result<Vec<_>, _>>() {
                let _ = p.add_macro(&m.id, steps);
            }
        }
        self.policy = p;
    }

    fn save(&self) -> Result<(), String> {
        if let Some(d) = self.path.parent() {
            std::fs::create_dir_all(d).map_err(|e| e.to_string())?;
        }
        let tmp = self.path.with_extension("tmp");
        std::fs::write(
            &tmp,
            serde_json::to_vec_pretty(&self.file).map_err(|e| e.to_string())?,
        )
        .map_err(|e| e.to_string())?;
        std::fs::rename(tmp, &self.path).map_err(|e| e.to_string())
    }

    pub fn add_app(&mut self, name: &str, exe: &str) -> Result<AppDto, String> {
        let name = name.trim();
        let path = PathBuf::from(exe);
        if !path.is_absolute() || !path.is_file() {
            return Err("Choose an existing program file.".into());
        }
        if !path
            .extension()
            .map(|e| e.eq_ignore_ascii_case("exe"))
            .unwrap_or(false)
        {
            return Err("Only .exe programs can be approved.".into());
        }
        let taken: Vec<String> = self.file.apps.iter().map(|a| a.id.clone()).collect();
        let app = AppDto {
            id: slug(name, &taken),
            name: name.chars().take(64).collect(),
            exe: exe.into(),
            args: vec![],
        };
        let mut test = Policy::default();
        test.add_app(
            &app.id,
            AppEntry {
                display_name: app.name.clone(),
                exe: path,
                args: vec![],
            },
        )
        .map_err(|e| e.to_string())?;
        self.file.apps.push(app.clone());
        self.rebuild();
        self.save()?;
        Ok(app)
    }

    pub fn remove_app(&mut self, id: &str) -> Result<(), String> {
        self.file.apps.retain(|a| a.id != id);
        self.rebuild();
        self.save()
    }

    pub fn save_macro(&mut self, mut m: MacroDto) -> Result<MacroDto, String> {
        m.name = m.name.trim().chars().take(64).collect();
        if m.name.is_empty() {
            return Err("Give the macro a name.".into());
        }
        if m.id.is_empty() {
            let taken: Vec<String> = self.file.macros.iter().map(|x| x.id.clone()).collect();
            m.id = slug(&m.name, &taken);
        }
        let steps = m.steps.iter().map(to_step).collect::<Result<Vec<_>, _>>()?;
        // Validate against the current app list before saving.
        let mut test = Policy::default();
        for a in &self.file.apps {
            let _ = test.add_app(
                &a.id,
                AppEntry {
                    display_name: a.name.clone(),
                    exe: PathBuf::from(&a.exe),
                    args: a.args.clone(),
                },
            );
        }
        test.add_macro(&m.id, steps).map_err(|e| match e {
            zentra_core::command::CommandError::BadMacro(msg) => msg.to_string(),
            other => other.to_string(),
        })?;
        self.file.macros.retain(|x| x.id != m.id);
        self.file.macros.push(m.clone());
        self.rebuild();
        self.save()?;
        Ok(m)
    }

    pub fn delete_macro(&mut self, id: &str) -> Result<(), String> {
        self.file.macros.retain(|m| m.id != id);
        self.rebuild();
        self.save()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn slugs_are_unique_and_valid() {
        assert_eq!(slug("VS Code", &[]), "vs-code");
        assert_eq!(slug("VS Code", &["vs-code".into()]), "vs-code-2");
        assert_eq!(slug("!!!", &[]), "item");
    }

    #[test]
    fn macro_steps_deserialize_from_ui_json() {
        let m: MacroDto = serde_json::from_str(
            r#"{"id":"","name":"Focus","steps":[{"type":"volume","level":20},{"type":"keys","keys":["ctrl","shift","esc"]},{"type":"delay","ms":500},{"type":"launch","appId":"vscode"}]}"#,
        )
        .unwrap();
        assert_eq!(m.steps.len(), 4);
        assert_eq!(
            m.steps[3],
            StepDto::Launch {
                app_id: "vscode".into()
            }
        );
    }
}
