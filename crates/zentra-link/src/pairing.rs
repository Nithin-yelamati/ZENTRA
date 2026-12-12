//! Pairing responder (PC side) as a pure state machine. Mirrors ZentraServer in
//! communication/reference/src/node.ts so it can be unit-tested without sockets.

use crate::crypto;
use crate::protocol::{make, Inbound};
use serde_json::json;

#[derive(Debug, Clone, PartialEq)]
pub enum Out {
    Send(String),
    /// Show `code` to the PC user and ask them to confirm it matches the phone.
    AskUser {
        code: String,
        peer_name: String,
    },
    Paired {
        peer_name: String,
    },
    Fail(&'static str),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Phase {
    AwaitHello,
    AwaitReveal,
    AwaitConfirm,
    Done,
}

pub struct Responder {
    own_fp: String,
    peer_fp: String,
    own_name: String,
    ns: [u8; 32],
    phase: Phase,
    commit: String,
    peer_name: String,
    local: Option<bool>,
    remote: Option<bool>,
}

impl Responder {
    pub fn new(own_fp: &str, peer_fp: &str, own_name: &str, ns: [u8; 32]) -> Self {
        Self {
            own_fp: own_fp.into(),
            peer_fp: peer_fp.into(),
            own_name: own_name.into(),
            ns,
            phase: Phase::AwaitHello,
            commit: String::new(),
            peer_name: String::new(),
            local: None,
            remote: None,
        }
    }

    pub fn phase(&self) -> Phase {
        self.phase
    }

    pub fn peer_name(&self) -> &str {
        &self.peer_name
    }

    fn abort(&mut self, reason: &'static str) -> Vec<Out> {
        self.phase = Phase::Done;
        vec![
            Out::Send(make("pair.abort", json!({ "reason": reason }), None)),
            Out::Fail(reason),
        ]
    }

    pub fn on_message(&mut self, msg: Inbound, msg_id: &str) -> Vec<Out> {
        match (self.phase, msg) {
            (Phase::AwaitHello, Inbound::Hello { name, commit, .. }) => {
                self.commit = commit;
                self.peer_name = name;
                self.phase = Phase::AwaitReveal;
                vec![Out::Send(make(
                    "pair.nonce",
                    json!({ "name": self.own_name, "nonce": crypto::b64u(&self.ns) }),
                    Some(msg_id),
                ))]
            }
            (Phase::AwaitReveal, Inbound::Reveal { nonce }) => {
                if !crypto::commitment_matches(&self.commit, &nonce, &self.peer_fp, &self.own_fp) {
                    return self.abort("commit_mismatch");
                }
                self.phase = Phase::AwaitConfirm;
                let code = crypto::sas(&nonce, &self.ns, &self.peer_fp, &self.own_fp);
                vec![Out::AskUser {
                    code,
                    peer_name: self.peer_name.clone(),
                }]
            }
            (Phase::AwaitConfirm, Inbound::Confirm { accept }) if self.remote.is_none() => {
                if !accept {
                    return self.abort("rejected");
                }
                self.remote = Some(true);
                self.maybe_finish()
            }
            (_, Inbound::Abort { .. }) => {
                self.phase = Phase::Done;
                vec![Out::Fail("peer_aborted")]
            }
            _ => self.abort("protocol"),
        }
    }

    pub fn user_decision(&mut self, accept: bool) -> Vec<Out> {
        if self.phase != Phase::AwaitConfirm || self.local.is_some() {
            return vec![];
        }
        self.local = Some(accept);
        let mut out = vec![Out::Send(make(
            "pair.confirm",
            json!({ "accept": accept }),
            None,
        ))];
        if !accept {
            out.extend(self.abort("rejected"));
            return out;
        }
        out.extend(self.maybe_finish());
        out
    }

    fn maybe_finish(&mut self) -> Vec<Out> {
        match (self.local, self.remote) {
            (Some(true), Some(true)) => {
                self.phase = Phase::Done;
                vec![
                    Out::Send(make(
                        "pair.complete",
                        json!({ "deviceId": crypto::device_id(&self.own_fp) }),
                        None,
                    )),
                    Out::Paired {
                        peer_name: self.peer_name.clone(),
                    },
                ]
            }
            _ => vec![],
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::protocol::parse;

    const FP_PC: &str = "1111111111111111111111111111111111111111111111111111111111111111";
    const FP_PHONE: &str = "2222222222222222222222222222222222222222222222222222222222222222";

    fn sent(out: &[Out]) -> Vec<crate::protocol::Envelope> {
        out.iter()
            .filter_map(|o| {
                if let Out::Send(s) = o {
                    Some(parse(s).unwrap())
                } else {
                    None
                }
            })
            .collect()
    }

    /// Plays the phone side using the shared crypto, exactly as the Kotlin client does.
    fn run(phone_sees_pc_fp: &str, pc_accepts: bool, phone_accepts: bool) -> (Vec<Out>, String) {
        let nc = crypto::new_nonce();
        let mut r = Responder::new(FP_PC, FP_PHONE, "Nithin-PC", crypto::new_nonce());
        let commit = crypto::commitment(&nc, FP_PHONE, phone_sees_pc_fp);
        let out = r.on_message(
            Inbound::Hello {
                name: "Vivo".into(),
                platform: "android".into(),
                commit,
            },
            "h1",
        );
        let nonce_msg = &sent(&out)[0];
        assert_eq!(nonce_msg.kind, "pair.nonce");
        let ns = crypto::nonce_from_b64u(nonce_msg.payload["nonce"].as_str().unwrap()).unwrap();
        let phone_code = crypto::sas(&nc, &ns, FP_PHONE, phone_sees_pc_fp);
        let mut all = r.on_message(Inbound::Reveal { nonce: nc }, "r1");
        if r.phase() == Phase::Done {
            return (all, phone_code);
        }
        all.extend(r.on_message(
            Inbound::Confirm {
                accept: phone_accepts,
            },
            "c1",
        ));
        all.extend(r.user_decision(pc_accepts));
        (all, phone_code)
    }

    #[test]
    fn happy_path_codes_match_and_pairs() {
        let (out, phone_code) = run(FP_PC, true, true);
        let pc_code = out
            .iter()
            .find_map(|o| {
                if let Out::AskUser { code, .. } = o {
                    Some(code.clone())
                } else {
                    None
                }
            })
            .unwrap();
        assert_eq!(pc_code, phone_code);
        assert!(out.contains(&Out::Paired {
            peer_name: "Vivo".into()
        }));
        let complete = sent(&out)
            .into_iter()
            .find(|e| e.kind == "pair.complete")
            .unwrap();
        assert_eq!(complete.payload["deviceId"], &FP_PC[..16]);
    }

    #[test]
    fn mitm_fingerprint_mismatch_fails_commitment() {
        let mitm = "3333333333333333333333333333333333333333333333333333333333333333";
        let (out, _) = run(mitm, true, true);
        assert_eq!(out.last(), Some(&Out::Fail("commit_mismatch")));
        assert!(!out.iter().any(|o| matches!(o, Out::Paired { .. })));
    }

    #[test]
    fn either_side_rejecting_prevents_pairing() {
        for (pc, phone) in [(false, true), (true, false), (false, false)] {
            let (out, _) = run(FP_PC, pc, phone);
            assert!(
                !out.iter().any(|o| matches!(o, Out::Paired { .. })),
                "pc={pc} phone={phone}"
            );
            assert!(out.contains(&Out::Fail("rejected")));
        }
    }

    #[test]
    fn out_of_order_aborts() {
        let mut r = Responder::new(FP_PC, FP_PHONE, "PC", crypto::new_nonce());
        let out = r.on_message(Inbound::Confirm { accept: true }, "x");
        assert_eq!(out.last(), Some(&Out::Fail("protocol")));
        assert!(r.user_decision(true).is_empty());
    }
}
