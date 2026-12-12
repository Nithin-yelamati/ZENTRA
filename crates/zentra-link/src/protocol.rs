//! Envelope parsing and validation for messages the PC accepts from a phone (PROTOCOL.md §5–6).

use serde_json::{json, Map, Value};
use std::sync::atomic::{AtomicU64, Ordering};
use zentra_core::command::{Command, Value as CmdValue};

pub const MAX_TEXT_FRAME: usize = 65_536;

#[derive(Debug, Clone, PartialEq)]
pub struct Envelope {
    pub id: String,
    pub kind: String,
    pub re: Option<String>,
    pub payload: Map<String, Value>,
}

fn is_id(s: &str) -> bool {
    (1..=64).contains(&s.len())
        && s.bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

/// Envelope-level parsing (shape only). Payload checks happen in [`validate_inbound`].
pub fn parse(text: &str) -> Result<Envelope, String> {
    if text.len() > MAX_TEXT_FRAME {
        return Err("frame too large".into());
    }
    let v: Value = serde_json::from_str(text).map_err(|_| "not JSON".to_string())?;
    let obj = v.as_object().ok_or("envelope must be an object")?;
    for k in obj.keys() {
        if !matches!(k.as_str(), "v" | "id" | "type" | "re" | "payload") {
            return Err(format!("unexpected envelope key {k}"));
        }
    }
    if obj.get("v") != Some(&json!(1)) {
        return Err("unsupported version".into());
    }
    let id = obj
        .get("id")
        .and_then(Value::as_str)
        .filter(|s| is_id(s))
        .ok_or("bad id")?;
    let re = match obj.get("re") {
        None | Some(Value::Null) => None,
        Some(Value::String(s)) if is_id(s) => Some(s.clone()),
        _ => return Err("bad re".into()),
    };
    let kind = obj
        .get("type")
        .and_then(Value::as_str)
        .ok_or("missing type")?;
    let payload = obj
        .get("payload")
        .and_then(Value::as_object)
        .ok_or("payload must be an object")?;
    Ok(Envelope {
        id: id.to_string(),
        kind: kind.to_string(),
        re,
        payload: payload.clone(),
    })
}

fn only(p: &Map<String, Value>, allowed: &[&str]) -> Result<(), String> {
    match p.keys().find(|k| !allowed.contains(&k.as_str())) {
        Some(k) => Err(format!("payload.{k}: unexpected field")),
        None => Ok(()),
    }
}

fn str_field<'a>(p: &'a Map<String, Value>, k: &str) -> Result<&'a str, String> {
    p.get(k)
        .and_then(Value::as_str)
        .ok_or_else(|| format!("payload.{k}: expected string"))
}

/// What a phone may send. Anything else is `invalid_message`.
#[derive(Debug, Clone, PartialEq)]
pub enum Inbound {
    Hello {
        name: String,
        platform: String,
        commit: String,
    },
    Reveal {
        nonce: [u8; 32],
    },
    Confirm {
        accept: bool,
    },
    Abort {
        reason: String,
    },
    Command(Command),
}

pub fn validate_inbound(env: &Envelope) -> Result<Inbound, String> {
    let p = &env.payload;
    match env.kind.as_str() {
        "pair.hello" => {
            only(p, &["name", "platform", "commit"])?;
            let name = str_field(p, "name")?;
            if name.is_empty() || name.len() > 64 {
                return Err("payload.name: length".into());
            }
            let platform = str_field(p, "platform")?;
            if !matches!(platform, "windows" | "linux" | "macos" | "android") {
                return Err("payload.platform: not an allowed value".into());
            }
            let commit = str_field(p, "commit")?;
            if !crate::crypto::is_fingerprint(commit) {
                return Err("payload.commit: bad format".into());
            }
            Ok(Inbound::Hello {
                name: name.into(),
                platform: platform.into(),
                commit: commit.into(),
            })
        }
        "pair.reveal" => {
            only(p, &["nonce"])?;
            let nonce = crate::crypto::nonce_from_b64u(str_field(p, "nonce")?)
                .ok_or("payload.nonce: bad format")?;
            Ok(Inbound::Reveal { nonce })
        }
        "pair.confirm" => {
            only(p, &["accept"])?;
            let accept = p
                .get("accept")
                .and_then(Value::as_bool)
                .ok_or("payload.accept: expected boolean")?;
            Ok(Inbound::Confirm { accept })
        }
        "pair.abort" => {
            only(p, &["reason"])?;
            Ok(Inbound::Abort {
                reason: str_field(p, "reason")?.chars().take(32).collect(),
            })
        }
        t if t.starts_with("pc.") => {
            let fields: Vec<(&str, CmdValue)> = p
                .iter()
                .map(|(k, v)| {
                    let cv = match v {
                        Value::Bool(b) => CmdValue::Bool(*b),
                        Value::String(s) => CmdValue::Str(s.clone()),
                        Value::Number(n) if n.is_i64() => {
                            CmdValue::Int(n.as_i64().unwrap_or_default())
                        }
                        Value::Number(n) => CmdValue::Num(n.as_f64().unwrap_or(f64::NAN)),
                        _ => CmdValue::Str(String::new()),
                    };
                    (k.as_str(), cv)
                })
                .collect();
            Command::parse(t, &fields)
                .map(Inbound::Command)
                .map_err(|e| e.to_string())
        }
        _ => Err("unknown type".into()),
    }
}

static SEQ: AtomicU64 = AtomicU64::new(0);

pub fn make(kind: &str, payload: Value, re: Option<&str>) -> String {
    let id = format!("s-{}", SEQ.fetch_add(1, Ordering::Relaxed) + 1);
    let mut env = json!({ "v": 1, "id": id, "type": kind, "payload": payload });
    if let Some(r) = re {
        env["re"] = json!(r);
    }
    env.to_string()
}

pub fn error(code: &str, message: &str, re: Option<&str>) -> String {
    make("error", json!({ "code": code, "message": message }), re)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn env(kind: &str, payload: Value) -> String {
        json!({"v": 1, "id": "a1", "type": kind, "payload": payload}).to_string()
    }

    #[test]
    fn parses_and_validates_commands() {
        let e = parse(&env("pc.volume.set", json!({"level": 40}))).unwrap();
        assert_eq!(
            validate_inbound(&e),
            Ok(Inbound::Command(Command::VolumeSet(40)))
        );
        let e = parse(&env(
            "pair.hello",
            json!({"name": "Vivo", "platform": "android", "commit": "a".repeat(64)}),
        ))
        .unwrap();
        assert!(matches!(validate_inbound(&e), Ok(Inbound::Hello { .. })));
    }

    #[test]
    fn rejects_bad_input() {
        assert!(parse("{").is_err());
        assert!(
            parse(&json!({"v": 2, "id": "a", "type": "x", "payload": {}}).to_string()).is_err()
        );
        assert!(
            parse(&json!({"v": 1, "id": "a b", "type": "x", "payload": {}}).to_string()).is_err()
        );
        assert!(parse(
            &json!({"v": 1, "id": "a", "type": "x", "payload": {}, "admin": true}).to_string()
        )
        .is_err());
        assert!(parse(&"x".repeat(70_000)).is_err());
        let bad = |k: &str, p: Value| validate_inbound(&parse(&env(k, p)).unwrap()).is_err();
        assert!(bad("shell.exec", json!({"cmd": "calc"})));
        assert!(bad("pc.volume.set", json!({"level": 101})));
        assert!(bad("pc.volume.set", json!({"level": 40.5})));
        assert!(bad(
            "pc.app.launch",
            json!({"appId": "C:\\Windows\\cmd.exe"})
        ));
        assert!(bad("pc.app.launch", json!({"appId": "x", "args": "/c"})));
        assert!(bad(
            "pair.hello",
            json!({"name": "x", "platform": "ios", "commit": "a".repeat(64)})
        ));
        assert!(bad("pair.reveal", json!({"nonce": "short"})));
    }

    #[test]
    fn made_messages_parse() {
        let m = make("pc.ack", json!({}), Some("p-1"));
        let e = parse(&m).unwrap();
        assert_eq!(e.kind, "pc.ack");
        assert_eq!(e.re.as_deref(), Some("p-1"));
    }
}
