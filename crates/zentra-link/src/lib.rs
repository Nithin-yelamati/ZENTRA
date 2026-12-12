//! ZENTRA PC-side link: the phone connects to the PC over mutual TLS + WebSocket
//! (ADR-010), pairs with the SAS ceremony, then receives live metrics and sends
//! validated, allowlisted commands.

pub mod crypto;
pub mod identity;
pub mod pairing;
pub mod protocol;
pub mod server;
pub mod trust;

pub use identity::Identity;
pub use server::{DeviceInfo, Host, HostError, Link, LinkEvent, DEFAULT_PORT};
pub use trust::TrustStore;
