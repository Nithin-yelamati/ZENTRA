//! Paired phones, pinned by certificate fingerprint, persisted as JSON.

use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct TrustedDevice {
    pub fingerprint: String,
    pub name: String,
    pub paired_at: u64,
}

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct TrustStore {
    pub trusted: Vec<TrustedDevice>,
    pub revoked: Vec<String>,
    #[serde(skip)]
    path: Option<PathBuf>,
}

impl TrustStore {
    pub fn load(path: &Path) -> Self {
        let mut s: TrustStore = std::fs::read(path)
            .ok()
            .and_then(|b| serde_json::from_slice(&b).ok())
            .unwrap_or_default();
        s.path = Some(path.to_path_buf());
        s
    }

    pub fn in_memory() -> Self {
        Self::default()
    }

    fn save(&self) -> std::io::Result<()> {
        let Some(path) = &self.path else {
            return Ok(());
        };
        if let Some(dir) = path.parent() {
            std::fs::create_dir_all(dir)?;
        }
        let tmp = path.with_extension("tmp");
        std::fs::write(&tmp, serde_json::to_vec_pretty(self)?)?;
        std::fs::rename(tmp, path)
    }

    pub fn is_trusted(&self, fp: &str) -> bool {
        !self.is_revoked(fp) && self.trusted.iter().any(|d| d.fingerprint == fp)
    }

    pub fn is_revoked(&self, fp: &str) -> bool {
        self.revoked.iter().any(|r| r == fp)
    }

    pub fn name_of(&self, fp: &str) -> Option<String> {
        self.trusted
            .iter()
            .find(|d| d.fingerprint == fp)
            .map(|d| d.name.clone())
    }

    pub fn trust(&mut self, fp: &str, name: &str) -> std::io::Result<()> {
        self.revoked.retain(|r| r != fp);
        self.trusted.retain(|d| d.fingerprint != fp);
        let now = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or_default();
        self.trusted.push(TrustedDevice {
            fingerprint: fp.into(),
            name: name.into(),
            paired_at: now,
        });
        self.save()
    }

    pub fn revoke(&mut self, fp: &str) -> std::io::Result<()> {
        self.trusted.retain(|d| d.fingerprint != fp);
        if !self.is_revoked(fp) {
            self.revoked.push(fp.into());
        }
        self.save()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn trust_revoke_persist() {
        let dir = std::env::temp_dir().join(format!("zentra-trust-{}", std::process::id()));
        let path = dir.join("trust.json");
        let mut t = TrustStore::load(&path);
        t.trust("a".repeat(64).as_str(), "Vivo").unwrap();
        assert!(TrustStore::load(&path).is_trusted(&"a".repeat(64)));
        t.revoke(&"a".repeat(64)).unwrap();
        let back = TrustStore::load(&path);
        assert!(!back.is_trusted(&"a".repeat(64)));
        assert!(back.is_revoked(&"a".repeat(64)));
        t.trust(&"a".repeat(64), "Vivo again").unwrap();
        assert!(
            TrustStore::load(&path).is_trusted(&"a".repeat(64)),
            "re-pairing clears revocation"
        );
        std::fs::remove_dir_all(dir).unwrap();
    }
}
