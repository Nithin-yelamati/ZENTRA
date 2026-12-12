//! Logical path validation (PROTOCOL.md §7). Must stay in sync with
//! `communication/reference/src/paths.ts`.

use std::fmt;
use std::path::{Component, Path, PathBuf};

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum PathError {
    RootNotAllowed,
    TooLong,
    TooManySegments,
    EmptySegment,
    SegmentTooLong,
    Relative,
    ForbiddenChar(char),
    TrailingDotOrSpace,
    Reserved,
    NotNfcSafe,
    EscapesRoot,
}

impl fmt::Display for PathError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{self:?}")
    }
}
impl std::error::Error for PathError {}

const RESERVED: [&str; 22] = [
    "con", "prn", "aux", "nul", "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8",
    "com9", "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
];

/// Combining marks that would make a string non-NFC when following a base letter.
/// `std` has no Unicode normalization, so we conservatively reject combining
/// diacritical marks (U+0300–U+036F). The TS reference does a full NFC check;
/// the Tauri crate adds `unicode-normalization` for the exact rule.
fn has_combining_mark(s: &str) -> bool {
    s.chars().any(|c| ('\u{0300}'..='\u{036F}').contains(&c))
}

pub fn validate_segment(seg: &str) -> Result<(), PathError> {
    if seg.is_empty() {
        return Err(PathError::EmptySegment);
    }
    if seg.len() > 255 {
        return Err(PathError::SegmentTooLong);
    }
    if seg == "." || seg == ".." {
        return Err(PathError::Relative);
    }
    if let Some(c) = seg.chars().find(|c| {
        matches!(c, '\\' | '/' | ':' | '*' | '?' | '"' | '<' | '>' | '|') || c.is_control()
    }) {
        return Err(PathError::ForbiddenChar(c));
    }
    if seg.ends_with(' ') || seg.ends_with('.') {
        return Err(PathError::TrailingDotOrSpace);
    }
    let stem = seg.split('.').next().unwrap_or(seg).to_ascii_lowercase();
    if RESERVED.contains(&stem.as_str()) {
        return Err(PathError::Reserved);
    }
    Ok(())
}

/// Validates a logical path. `""` (the root) is accepted only if `allow_root`.
pub fn validate_logical_path(p: &str, allow_root: bool) -> Result<Vec<&str>, PathError> {
    if p.is_empty() {
        return if allow_root {
            Ok(Vec::new())
        } else {
            Err(PathError::RootNotAllowed)
        };
    }
    if p.len() > 1024 {
        return Err(PathError::TooLong);
    }
    if has_combining_mark(p) {
        return Err(PathError::NotNfcSafe);
    }
    let segs: Vec<&str> = p.split('/').collect();
    if segs.len() > 32 {
        return Err(PathError::TooManySegments);
    }
    for s in &segs {
        validate_segment(s)?;
    }
    Ok(segs)
}

/// Resolves a validated logical path under `root` on the local disk.
///
/// The lexical join is safe because every segment is validated. If the target
/// (or its nearest existing ancestor) exists, it is canonicalized and must still
/// be inside the canonical root, which catches symlink/junction escapes.
pub fn resolve_under(root: &Path, logical: &str, allow_root: bool) -> Result<PathBuf, PathError> {
    let segs = validate_logical_path(logical, allow_root)?;
    let mut out = root.to_path_buf();
    for s in segs {
        out.push(s);
    }
    debug_assert!(out.components().all(|c| !matches!(c, Component::ParentDir)));

    if let Ok(canon_root) = root.canonicalize() {
        let mut probe = out.as_path();
        loop {
            if let Ok(canon) = probe.canonicalize() {
                if !canon.starts_with(&canon_root) {
                    return Err(PathError::EscapesRoot);
                }
                break;
            }
            match probe.parent() {
                Some(parent) if parent.starts_with(root) => probe = parent,
                _ => break,
            }
        }
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rejects_traversal_and_bad_names() {
        let cases: &[(&str, PathError)] = &[
            ("..", PathError::Relative),
            ("a/../b", PathError::Relative),
            ("./a", PathError::Relative),
            ("/abs", PathError::EmptySegment),
            ("a//b", PathError::EmptySegment),
            ("a/", PathError::EmptySegment),
            ("C:/x", PathError::ForbiddenChar(':')),
            ("a\\b", PathError::ForbiddenChar('\\')),
            ("nul\0", PathError::ForbiddenChar('\0')),
            ("CON", PathError::Reserved),
            ("lpt1.txt", PathError::Reserved),
            ("file.", PathError::TrailingDotOrSpace),
            ("file ", PathError::TrailingDotOrSpace),
            ("e\u{0301}", PathError::NotNfcSafe),
        ];
        for (p, want) in cases {
            assert_eq!(validate_logical_path(p, false).unwrap_err(), *want, "{p:?}");
        }
        assert_eq!(
            validate_logical_path(&"x".repeat(256), false).unwrap_err(),
            PathError::SegmentTooLong
        );
        assert_eq!(
            validate_logical_path(&vec!["a"; 33].join("/"), false).unwrap_err(),
            PathError::TooManySegments
        );
        assert_eq!(
            validate_logical_path("", false).unwrap_err(),
            PathError::RootNotAllowed
        );
    }

    #[test]
    fn accepts_normal_paths() {
        for p in [
            "a",
            "Photos/IMG_0001.jpg",
            "నితిన్/notes.txt",
            "con-fig.txt",
            ".hidden",
        ] {
            assert!(validate_logical_path(p, false).is_ok(), "{p}");
        }
        assert_eq!(validate_logical_path("", true).unwrap(), Vec::<&str>::new());
    }

    #[test]
    fn resolve_stays_under_root() {
        let root = std::env::temp_dir().join(format!("zentra-pg-{}", std::process::id()));
        std::fs::create_dir_all(root.join("inside")).unwrap();
        let p = resolve_under(&root, "inside/new.txt", false).unwrap();
        assert!(p.starts_with(&root));
        assert!(resolve_under(&root, "../outside", false).is_err());
        std::fs::remove_dir_all(&root).unwrap();
    }

    #[cfg(unix)]
    #[test]
    fn resolve_detects_symlink_escape() {
        let base = std::env::temp_dir().join(format!("zentra-sl-{}", std::process::id()));
        let root = base.join("root");
        let outside = base.join("outside");
        std::fs::create_dir_all(&root).unwrap();
        std::fs::create_dir_all(&outside).unwrap();
        std::os::unix::fs::symlink(&outside, root.join("link")).unwrap();
        assert_eq!(
            resolve_under(&root, "link/secret.txt", false).unwrap_err(),
            PathError::EscapesRoot
        );
        std::fs::remove_dir_all(&base).unwrap();
    }
}
