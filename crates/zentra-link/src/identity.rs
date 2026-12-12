//! The PC's long-term TLS identity: an ECDSA P-256 self-signed certificate.

use crate::crypto;

#[derive(Clone)]
pub struct Identity {
    pub cert_der: Vec<u8>,
    /// PKCS#8 private key. Callers must protect this at rest (DPAPI on Windows).
    pub key_der: Vec<u8>,
}

impl std::fmt::Debug for Identity {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("Identity")
            .field("fingerprint", &self.fingerprint())
            .finish_non_exhaustive()
    }
}

impl Identity {
    pub fn generate() -> Result<Self, String> {
        let ck = rcgen::generate_simple_self_signed(vec!["zentra.local".to_string()])
            .map_err(|e| e.to_string())?;
        Ok(Self {
            cert_der: ck.cert.der().to_vec(),
            key_der: ck.key_pair.serialize_der(),
        })
    }

    pub fn fingerprint(&self) -> String {
        crypto::fingerprint(&self.cert_der)
    }

    /// Simple length-prefixed encoding for storage: [u32 cert_len][cert][key].
    pub fn to_bytes(&self) -> Vec<u8> {
        let mut out = (self.cert_der.len() as u32).to_be_bytes().to_vec();
        out.extend_from_slice(&self.cert_der);
        out.extend_from_slice(&self.key_der);
        out
    }

    pub fn from_bytes(b: &[u8]) -> Option<Self> {
        let len = u32::from_be_bytes(b.get(..4)?.try_into().ok()?) as usize;
        let cert = b.get(4..4 + len)?;
        let key = b.get(4 + len..)?;
        (!key.is_empty()).then(|| Self {
            cert_der: cert.to_vec(),
            key_der: key.to_vec(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roundtrip_and_fingerprint() {
        let id = Identity::generate().unwrap();
        let back = Identity::from_bytes(&id.to_bytes()).unwrap();
        assert_eq!(back.fingerprint(), id.fingerprint());
        assert!(crypto::is_fingerprint(&id.fingerprint()));
        assert!(Identity::from_bytes(&[0, 0, 0, 9, 1]).is_none());
    }
}
