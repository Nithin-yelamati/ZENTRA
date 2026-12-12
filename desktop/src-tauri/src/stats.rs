//! Real system statistics via sysinfo. Sampling happens only when someone asks
//! (a connected phone or the visible dashboard) and is cached for ~0.8 s.

use serde_json::{json, Value};
use std::time::{Duration, Instant};
use sysinfo::{Disks, Networks, System};

pub struct Sampler {
    sys: System,
    disks: Disks,
    disks_at: Instant,
    networks: Networks,
    net_at: Instant,
    cached: Option<(Instant, Value)>,
}

impl Sampler {
    pub fn new() -> Self {
        let mut sys = System::new();
        sys.refresh_cpu_usage();
        Self {
            sys,
            disks: Disks::new_with_refreshed_list(),
            disks_at: Instant::now(),
            networks: Networks::new_with_refreshed_list(),
            net_at: Instant::now(),
            cached: None,
        }
    }

    pub fn sample(&mut self) -> Value {
        if let Some((at, v)) = &self.cached {
            if at.elapsed() < Duration::from_millis(800) {
                return v.clone();
            }
        }
        self.sys.refresh_cpu_usage();
        self.sys.refresh_memory();

        let elapsed = self.net_at.elapsed().as_secs_f64().max(0.001);
        self.networks.refresh();
        self.net_at = Instant::now();
        let (mut rx, mut tx) = (0u64, 0u64);
        for (_name, data) in &self.networks {
            rx += data.received();
            tx += data.transmitted();
        }

        if self.disks_at.elapsed() > Duration::from_secs(10) {
            self.disks.refresh_list();
            self.disks_at = Instant::now();
        } else {
            self.disks.refresh();
        }
        let mut seen = std::collections::HashSet::new();
        let disks: Vec<Value> = self
            .disks
            .iter()
            .filter(|d| d.total_space() > 0)
            .filter_map(|d| {
                let mount: String = d.mount_point().to_string_lossy().trim_end_matches('\\').chars().take(64).collect();
                seen.insert(mount.clone()).then(|| json!({ "mount": if mount.is_empty() { "/".to_string() } else { mount }, "total": d.total_space(), "free": d.available_space() }))
            })
            .take(32)
            .collect();

        let mut v = json!({
            "cpu": (f64::from(self.sys.global_cpu_usage()) * 10.0).round() / 10.0,
            "ramUsed": self.sys.used_memory(),
            "ramTotal": self.sys.total_memory().max(1),
            "disks": disks,
            "netRx": (rx as f64 / elapsed).round() as u64,
            "netTx": (tx as f64 / elapsed).round() as u64,
        });
        // Volume is omitted (not faked) when no audio device is available.
        if let Ok((level, muted)) = crate::platform::volume_get() {
            v["volume"] = json!(level);
            v["muted"] = json!(muted);
        }
        self.cached = Some((Instant::now(), v.clone()));
        v
    }
}
