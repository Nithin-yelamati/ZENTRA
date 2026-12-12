//! Pairing cryptography (PROTOCOL.md §4). Must reproduce communication/protocol/test-vectors.json.

use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use hmac::{Hmac, Mac};
use sha2::{Digest, Sha256};

pub fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

/// Lowercase hex SHA-256 of a certificate's DER bytes.
pub fn fingerprint(der: &[u8]) -> String {
    hex(&Sha256::digest(der))
}

pub fn is_fingerprint(s: &str) -> bool {
    s.len() == 64
        && s.bytes()
            .all(|c| c.is_ascii_digit() || (b'a'..=b'f').contains(&c))
}

pub fn device_id(fp: &str) -> String {
    fp.chars().take(16).collect()
}

pub fn new_nonce() -> [u8; 32] {
    rand::random()
}

pub fn b64u(bytes: &[u8]) -> String {
    URL_SAFE_NO_PAD.encode(bytes)
}

/// Decodes a 32-byte base64url nonce, rejecting padding and non-canonical encodings.
pub fn nonce_from_b64u(s: &str) -> Option<[u8; 32]> {
    let v = URL_SAFE_NO_PAD.decode(s).ok()?;
    let arr: [u8; 32] = v.try_into().ok()?;
    (b64u(&arr) == s).then_some(arr)
}

pub fn commitment(nc: &[u8; 32], fp_c: &str, fp_s: &str) -> String {
    let mut h = Sha256::new();
    h.update(b"ZENTRA-PAIR-v1|commit");
    h.update(nc);
    h.update(fp_c.as_bytes());
    h.update(fp_s.as_bytes());
    hex(&h.finalize())
}

/// Constant-time comparison of two equal-length byte strings.
pub fn ct_eq(a: &[u8], b: &[u8]) -> bool {
    a.len() == b.len() && a.iter().zip(b).fold(0u8, |acc, (x, y)| acc | (x ^ y)) == 0
}

pub fn commitment_matches(expected_hex: &str, nc: &[u8; 32], fp_c: &str, fp_s: &str) -> bool {
    ct_eq(
        expected_hex.as_bytes(),
        commitment(nc, fp_c, fp_s).as_bytes(),
    )
}

/// 6-digit short authentication string.
pub fn sas(nc: &[u8; 32], ns: &[u8; 32], fp_c: &str, fp_s: &str) -> String {
    let mut key = [0u8; 64];
    key[..32].copy_from_slice(nc);
    key[32..].copy_from_slice(ns);
    let mut mac = <Hmac<Sha256> as Mac>::new_from_slice(&key).expect("HMAC accepts any key length");
    mac.update(format!("ZENTRA-SAS-v1|{fp_c}|{fp_s}").as_bytes());
    let out = mac.finalize().into_bytes();
    let n = u32::from_be_bytes([out[0], out[1], out[2], out[3]]) % 1_000_000;
    format!("{n:06}")
}

#[cfg(test)]
mod tests {
    use super::*;

    fn unhex(s: &str) -> [u8; 32] {
        let v: Vec<u8> = (0..s.len())
            .step_by(2)
            .map(|i| u8::from_str_radix(&s[i..i + 2], 16).unwrap())
            .collect();
        v.try_into().unwrap()
    }

    #[test]
    fn conformance_vectors() {
        let raw = include_str!("../../../communication/protocol/test-vectors.json");
        let v: serde_json::Value = serde_json::from_str(raw).unwrap();
        let cases = v["pairing"].as_array().unwrap();
        assert!(cases.len() >= 3);
        for c in cases {
            let (nc, ns) = (
                unhex(c["nC"].as_str().unwrap()),
                unhex(c["nS"].as_str().unwrap()),
            );
            let (fpc, fps) = (c["fpC"].as_str().unwrap(), c["fpS"].as_str().unwrap());
            assert_eq!(commitment(&nc, fpc, fps), c["commit"].as_str().unwrap());
            assert_eq!(sas(&nc, &ns, fpc, fps), c["sas"].as_str().unwrap());
            assert!(commitment_matches(
                c["commit"].as_str().unwrap(),
                &nc,
                fpc,
                fps
            ));
        }
    }

    #[test]
    fn nonce_encoding_is_strict() {
        let n = new_nonce();
        assert_eq!(nonce_from_b64u(&b64u(&n)), Some(n));
        assert_eq!(nonce_from_b64u("short"), None);
        assert_eq!(nonce_from_b64u(&format!("{}=", b64u(&n))), None);
    }
}
