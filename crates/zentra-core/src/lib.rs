//! ZENTRA desktop security core.
//!
//! Everything here is pure `std` so it can be unit-tested on any OS (ADR-007).
//! Platform code (Windows audio, process launch, etc.) consumes the *validated*
//! types produced here and never sees raw client input.

pub mod command;
pub mod path_guard;
pub mod ratelimit;
pub mod transfer;
