//! CI interop fixture: runs the real zentra-link server with pairing mode on and the
//! PC-side confirmation auto-accepted, so external clients (the TypeScript reference
//! and the Kotlin client) can be tested against it. Metrics here are fixed test data.
//!
//! Prints `READY <port> <fingerprint>` on stdout, then one line per event.

use serde_json::json;
use std::sync::Arc;
use tokio::sync::mpsc;
use zentra_core::command::Command;
use zentra_link::{Host, HostError, Identity, Link, LinkEvent, TrustStore};

struct FixtureHost;

impl Host for FixtureHost {
    fn metrics(&self) -> serde_json::Value {
        json!({ "cpu": 12.5, "ramUsed": 4_000_000_000u64, "ramTotal": 16_000_000_000u64,
                "disks": [{ "mount": "C:", "total": 500_000_000_000u64, "free": 120_000_000_000u64 }],
                "netRx": 1200, "netTx": 300, "volume": 40, "muted": false })
    }
    fn config(&self) -> serde_json::Value {
        json!({ "pcName": "Interop-PC", "apps": [{ "id": "notepad", "name": "Notepad" }], "macros": [] })
    }
    fn execute(&self, cmd: Command) -> Result<(), HostError> {
        match cmd {
            Command::LaunchApp(id) if id != "notepad" => Err(HostError {
                code: "permission_denied",
                message: format!("{id} is not an approved app"),
            }),
            _ => Ok(()),
        }
    }
}

#[tokio::main]
async fn main() {
    let port: u16 = std::env::args()
        .nth(1)
        .and_then(|p| p.parse().ok())
        .unwrap_or(0);
    let identity = Identity::generate().expect("identity");
    let (tx, mut rx) = mpsc::unbounded_channel();
    let link = Link::start(
        &identity,
        "Interop-PC",
        port,
        TrustStore::in_memory(),
        Arc::new(FixtureHost),
        tx,
    )
    .await
    .expect("start");
    link.set_pairing_mode(true);
    println!("READY {} {}", link.port(), link.fingerprint());
    while let Some(ev) = rx.recv().await {
        println!("EVENT {}", serde_json::to_string(&ev).unwrap());
        match ev {
            LinkEvent::PairingRequest { .. } => {
                link.respond_pairing(true);
            }
            LinkEvent::PairingFinished { ok: true, .. } => link.set_pairing_mode(true),
            _ => {}
        }
    }
}
