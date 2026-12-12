//! PC Control commands: parsing, validation and allowlist authorization.
//!
//! The phone can only *name* things the PC owner configured on the PC:
//! an `appId` resolves to an executable path + fixed arguments stored locally,
//! a `macroId` resolves to a list of the same safe commands. The phone never
//! supplies a path, an argument or a shell string.

use std::collections::HashMap;
use std::fmt;
use std::path::PathBuf;

#[derive(Debug, Clone, PartialEq)]
pub enum Value {
    Int(i64),
    Num(f64),
    Bool(bool),
    Str(String),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MediaAction {
    PlayPause,
    Next,
    Previous,
    Stop,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Command {
    VolumeSet(u8),
    VolumeMute(bool),
    Media(MediaAction),
    LaunchApp(String),
    RunMacro(String),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum CommandError {
    UnknownType(String),
    Missing(&'static str),
    Unexpected(String),
    Invalid(&'static str),
    NotAllowlisted(String),
    BadAllowlistEntry(&'static str),
    BadMacro(&'static str),
}

impl fmt::Display for CommandError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{self:?}")
    }
}
impl std::error::Error for CommandError {}

fn is_id(s: &str) -> bool {
    !s.is_empty()
        && s.len() <= 32
        && s.bytes()
            .all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
}

fn only_fields(fields: &[(&str, Value)], allowed: &[&str]) -> Result<(), CommandError> {
    for (k, _) in fields {
        if !allowed.contains(k) {
            return Err(CommandError::Unexpected((*k).to_string()));
        }
    }
    Ok(())
}

fn get<'a>(fields: &'a [(&str, Value)], key: &'static str) -> Result<&'a Value, CommandError> {
    fields
        .iter()
        .find(|(k, _)| *k == key)
        .map(|(_, v)| v)
        .ok_or(CommandError::Missing(key))
}

impl Command {
    /// Builds a command from an already-JSON-decoded message type and payload fields.
    pub fn parse(msg_type: &str, fields: &[(&str, Value)]) -> Result<Command, CommandError> {
        match msg_type {
            "pc.volume.set" => {
                only_fields(fields, &["level"])?;
                match get(fields, "level")? {
                    Value::Int(n) if (0..=100).contains(n) => Ok(Command::VolumeSet(*n as u8)),
                    _ => Err(CommandError::Invalid("level must be an integer 0–100")),
                }
            }
            "pc.volume.mute" => {
                only_fields(fields, &["muted"])?;
                match get(fields, "muted")? {
                    Value::Bool(b) => Ok(Command::VolumeMute(*b)),
                    _ => Err(CommandError::Invalid("muted must be boolean")),
                }
            }
            "pc.media" => {
                only_fields(fields, &["action"])?;
                let action = match get(fields, "action")? {
                    Value::Str(s) => match s.as_str() {
                        "play_pause" => MediaAction::PlayPause,
                        "next" => MediaAction::Next,
                        "previous" => MediaAction::Previous,
                        "stop" => MediaAction::Stop,
                        _ => return Err(CommandError::Invalid("unknown media action")),
                    },
                    _ => return Err(CommandError::Invalid("action must be a string")),
                };
                Ok(Command::Media(action))
            }
            "pc.app.launch" => {
                only_fields(fields, &["appId"])?;
                match get(fields, "appId")? {
                    Value::Str(s) if is_id(s) => Ok(Command::LaunchApp(s.clone())),
                    _ => Err(CommandError::Invalid("appId must match [a-z0-9-]{1,32}")),
                }
            }
            "pc.macro.run" => {
                only_fields(fields, &["macroId"])?;
                match get(fields, "macroId")? {
                    Value::Str(s) if is_id(s) => Ok(Command::RunMacro(s.clone())),
                    _ => Err(CommandError::Invalid("macroId must match [a-z0-9-]{1,32}")),
                }
            }
            other => Err(CommandError::UnknownType(other.to_string())),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AppEntry {
    pub display_name: String,
    /// Absolute path to the executable, chosen by the PC owner in a file dialog.
    pub exe: PathBuf,
    /// Fixed arguments chosen by the PC owner. Never extended by the phone.
    pub args: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum MacroStep {
    Volume(u8),
    Mute(bool),
    Media(MediaAction),
    Launch(String),
    DelayMs(u32),
    /// A key combination chosen by the PC owner, e.g. ["ctrl", "shift", "esc"].
    Keys(Vec<String>),
}

/// Key names allowed in macro key combinations. The platform layer maps them to
/// virtual-key codes; anything else is rejected when the macro is saved.
pub const KEY_NAMES: &[&str] = &[
    "ctrl",
    "shift",
    "alt",
    "win",
    "tab",
    "esc",
    "enter",
    "space",
    "backspace",
    "delete",
    "home",
    "end",
    "pageup",
    "pagedown",
    "up",
    "down",
    "left",
    "right",
    "printscreen",
    "a",
    "b",
    "c",
    "d",
    "e",
    "f",
    "g",
    "h",
    "i",
    "j",
    "k",
    "l",
    "m",
    "n",
    "o",
    "p",
    "q",
    "r",
    "s",
    "t",
    "u",
    "v",
    "w",
    "x",
    "y",
    "z",
    "0",
    "1",
    "2",
    "3",
    "4",
    "5",
    "6",
    "7",
    "8",
    "9",
    "f1",
    "f2",
    "f3",
    "f4",
    "f5",
    "f6",
    "f7",
    "f8",
    "f9",
    "f10",
    "f11",
    "f12",
];

pub const MAX_COMBO_KEYS: usize = 4;

pub fn valid_combo(keys: &[String]) -> bool {
    !keys.is_empty()
        && keys.len() <= MAX_COMBO_KEYS
        && keys.iter().all(|k| KEY_NAMES.contains(&k.as_str()))
}

/// A launch the platform layer may execute directly (CreateProcessW / posix_spawn, no shell).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct LaunchPlan {
    pub exe: PathBuf,
    pub args: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Action {
    SetVolume(u8),
    SetMute(bool),
    Media(MediaAction),
    Launch(LaunchPlan),
    Delay(u32),
    Keys(Vec<String>),
}

#[derive(Debug, Default)]
pub struct Policy {
    apps: HashMap<String, AppEntry>,
    macros: HashMap<String, Vec<MacroStep>>,
}

pub const MAX_MACRO_STEPS: usize = 32;
pub const MAX_MACRO_DELAY_MS: u32 = 10_000;

impl Policy {
    pub fn add_app(&mut self, id: &str, entry: AppEntry) -> Result<(), CommandError> {
        if !is_id(id) {
            return Err(CommandError::BadAllowlistEntry(
                "id must match [a-z0-9-]{1,32}",
            ));
        }
        if !entry.exe.is_absolute() {
            return Err(CommandError::BadAllowlistEntry(
                "exe must be an absolute path",
            ));
        }
        if entry.display_name.trim().is_empty() || entry.display_name.len() > 64 {
            return Err(CommandError::BadAllowlistEntry(
                "display name must be 1–64 chars",
            ));
        }
        if entry.args.len() > 16 || entry.args.iter().any(|a| a.len() > 512 || a.contains('\0')) {
            return Err(CommandError::BadAllowlistEntry(
                "too many or invalid arguments",
            ));
        }
        self.apps.insert(id.to_string(), entry);
        Ok(())
    }

    pub fn remove_app(&mut self, id: &str) {
        self.apps.remove(id);
        // Macros referencing a removed app become invalid rather than silently skipping.
        self.macros.retain(|_, steps| {
            !steps
                .iter()
                .any(|s| matches!(s, MacroStep::Launch(a) if a == id))
        });
    }

    pub fn add_macro(&mut self, id: &str, steps: Vec<MacroStep>) -> Result<(), CommandError> {
        if !is_id(id) {
            return Err(CommandError::BadMacro("id must match [a-z0-9-]{1,32}"));
        }
        if steps.is_empty() || steps.len() > MAX_MACRO_STEPS {
            return Err(CommandError::BadMacro("macro must have 1–32 steps"));
        }
        for s in &steps {
            match s {
                MacroStep::Volume(v) if *v > 100 => {
                    return Err(CommandError::BadMacro("volume out of range"))
                }
                MacroStep::Launch(a) if !self.apps.contains_key(a) => {
                    return Err(CommandError::BadMacro(
                        "macro launches an app that is not allowlisted",
                    ))
                }
                MacroStep::Keys(k) if !valid_combo(k) => {
                    return Err(CommandError::BadMacro("unknown key or too many keys"))
                }
                MacroStep::DelayMs(d) if *d > MAX_MACRO_DELAY_MS => {
                    return Err(CommandError::BadMacro("delay too long"))
                }
                _ => {}
            }
        }
        self.macros.insert(id.to_string(), steps);
        Ok(())
    }

    /// Turns a validated command into concrete actions, or refuses.
    pub fn authorize(&self, cmd: &Command) -> Result<Vec<Action>, CommandError> {
        Ok(match cmd {
            Command::VolumeSet(v) => vec![Action::SetVolume(*v)],
            Command::VolumeMute(m) => vec![Action::SetMute(*m)],
            Command::Media(a) => vec![Action::Media(*a)],
            Command::LaunchApp(id) => vec![Action::Launch(self.plan(id)?)],
            Command::RunMacro(id) => {
                let steps = self
                    .macros
                    .get(id)
                    .ok_or_else(|| CommandError::NotAllowlisted(id.clone()))?;
                steps
                    .iter()
                    .map(|s| {
                        Ok(match s {
                            MacroStep::Volume(v) => Action::SetVolume(*v),
                            MacroStep::Mute(m) => Action::SetMute(*m),
                            MacroStep::Media(a) => Action::Media(*a),
                            MacroStep::Launch(a) => Action::Launch(self.plan(a)?),
                            MacroStep::DelayMs(d) => Action::Delay(*d),
                            MacroStep::Keys(k) => Action::Keys(k.clone()),
                        })
                    })
                    .collect::<Result<_, CommandError>>()?
            }
        })
    }

    pub fn apps(&self) -> impl Iterator<Item = (&String, &AppEntry)> {
        self.apps.iter()
    }

    pub fn macros(&self) -> impl Iterator<Item = (&String, &Vec<MacroStep>)> {
        self.macros.iter()
    }

    pub fn remove_macro(&mut self, id: &str) {
        self.macros.remove(id);
    }

    fn plan(&self, id: &str) -> Result<LaunchPlan, CommandError> {
        let e = self
            .apps
            .get(id)
            .ok_or_else(|| CommandError::NotAllowlisted(id.to_string()))?;
        Ok(LaunchPlan {
            exe: e.exe.clone(),
            args: e.args.clone(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn s(v: &str) -> Value {
        Value::Str(v.into())
    }

    fn abs(p: &str) -> PathBuf {
        if cfg!(windows) {
            PathBuf::from(format!("C:\\{p}"))
        } else {
            PathBuf::from(format!("/{p}"))
        }
    }

    fn policy() -> Policy {
        let mut p = Policy::default();
        p.add_app(
            "vscode",
            AppEntry {
                display_name: "VS Code".into(),
                exe: abs("code.exe"),
                args: vec![],
            },
        )
        .unwrap();
        p
    }

    #[test]
    fn parses_valid_commands() {
        assert_eq!(
            Command::parse("pc.volume.set", &[("level", Value::Int(40))]),
            Ok(Command::VolumeSet(40))
        );
        assert_eq!(
            Command::parse("pc.media", &[("action", s("next"))]),
            Ok(Command::Media(MediaAction::Next))
        );
        assert_eq!(
            Command::parse("pc.app.launch", &[("appId", s("vscode"))]),
            Ok(Command::LaunchApp("vscode".into()))
        );
    }

    #[test]
    fn rejects_invalid_commands() {
        assert!(Command::parse("pc.volume.set", &[("level", Value::Int(101))]).is_err());
        assert!(Command::parse("pc.volume.set", &[("level", Value::Num(40.0))]).is_err());
        assert!(Command::parse("pc.volume.set", &[]).is_err());
        assert!(Command::parse("pc.media", &[("action", s("shutdown"))]).is_err());
        assert_eq!(
            Command::parse(
                "pc.app.launch",
                &[("appId", s("vscode")), ("args", s("--evil"))]
            ),
            Err(CommandError::Unexpected("args".into()))
        );
        assert!(Command::parse("pc.app.launch", &[("appId", s("C:\\Windows\\cmd.exe"))]).is_err());
        assert!(Command::parse("pc.app.launch", &[("appId", s("cmd & calc"))]).is_err());
        assert_eq!(
            Command::parse("shell.exec", &[]),
            Err(CommandError::UnknownType("shell.exec".into()))
        );
    }

    #[test]
    fn launch_requires_allowlist_and_uses_stored_args_only() {
        let p = policy();
        let actions = p.authorize(&Command::LaunchApp("vscode".into())).unwrap();
        assert_eq!(
            actions,
            vec![Action::Launch(LaunchPlan {
                exe: abs("code.exe"),
                args: vec![]
            })]
        );
        assert_eq!(
            p.authorize(&Command::LaunchApp("notepad".into())),
            Err(CommandError::NotAllowlisted("notepad".into()))
        );
    }

    #[test]
    fn allowlist_entries_are_validated() {
        let mut p = Policy::default();
        let rel = AppEntry {
            display_name: "x".into(),
            exe: PathBuf::from("code.exe"),
            args: vec![],
        };
        assert!(p.add_app("x", rel).is_err());
        let ok = AppEntry {
            display_name: "x".into(),
            exe: abs("x.exe"),
            args: vec![],
        };
        assert!(p.add_app("Bad Id", ok.clone()).is_err());
        let nul = AppEntry {
            args: vec!["a\0b".into()],
            ..ok
        };
        assert!(p.add_app("x", nul).is_err());
    }

    #[test]
    fn macro_key_combos_are_validated() {
        let mut p = policy();
        let k = |v: &[&str]| MacroStep::Keys(v.iter().map(|s| s.to_string()).collect());
        assert!(p
            .add_macro("tm", vec![k(&["ctrl", "shift", "esc"])])
            .is_ok());
        assert!(p.add_macro("bad", vec![k(&["ctrl", "rm -rf"])]).is_err());
        assert!(p.add_macro("bad", vec![k(&[])]).is_err());
        assert!(p
            .add_macro("bad", vec![k(&["a", "b", "c", "d", "e"])])
            .is_err());
        assert_eq!(
            p.authorize(&Command::RunMacro("tm".into())).unwrap(),
            vec![Action::Keys(vec![
                "ctrl".into(),
                "shift".into(),
                "esc".into()
            ])]
        );
    }

    #[test]
    fn macros_only_reference_allowlisted_apps() {
        let mut p = policy();
        assert!(p
            .add_macro("work", vec![MacroStep::Launch("notepad".into())])
            .is_err());
        assert!(p
            .add_macro("work", vec![MacroStep::DelayMs(60_000)])
            .is_err());
        assert!(p.add_macro("work", vec![]).is_err());
        p.add_macro(
            "work",
            vec![
                MacroStep::Volume(20),
                MacroStep::Launch("vscode".into()),
                MacroStep::Media(MediaAction::PlayPause),
            ],
        )
        .unwrap();
        let acts = p.authorize(&Command::RunMacro("work".into())).unwrap();
        assert_eq!(acts.len(), 3);
        // Removing the app removes macros that depend on it.
        p.remove_app("vscode");
        assert!(p.authorize(&Command::RunMacro("work".into())).is_err());
    }
}
