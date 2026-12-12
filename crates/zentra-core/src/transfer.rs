//! Chunked, resumable transfer bookkeeping (ADR-005, PROTOCOL.md §5.1 kind=3).
//!
//! Tracks which byte ranges have arrived. Hash verification of the finished
//! file is done by the caller (needs `sha2`, outside this std-only crate).

use std::collections::BTreeMap;

pub const DEFAULT_CHUNK: u64 = 1 << 20; // 1 MiB
pub const MAX_CHUNK: u64 = 1 << 20;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum ChunkError {
    Empty,
    TooLarge,
    PastEnd,
    Misaligned,
    Overlap,
}

#[derive(Debug, Clone)]
pub struct Manifest {
    pub size: u64,
    pub chunk: u64,
    received: BTreeMap<u64, u64>, // start -> len, non-overlapping
}

impl Manifest {
    pub fn new(size: u64, chunk: u64) -> Self {
        assert!(chunk > 0 && chunk <= MAX_CHUNK);
        Self {
            size,
            chunk,
            received: BTreeMap::new(),
        }
    }

    /// Record an incoming chunk. Duplicate *identical* chunks are idempotent
    /// (resends after a dropped ACK); any other overlap is rejected.
    pub fn accept(&mut self, offset: u64, len: u64) -> Result<bool, ChunkError> {
        if len == 0 {
            return Err(ChunkError::Empty);
        }
        if len > self.chunk {
            return Err(ChunkError::TooLarge);
        }
        let end = offset.checked_add(len).ok_or(ChunkError::PastEnd)?;
        if end > self.size {
            return Err(ChunkError::PastEnd);
        }
        if !offset.is_multiple_of(self.chunk) || (len != self.chunk && end != self.size) {
            return Err(ChunkError::Misaligned);
        }
        if self.received.get(&offset) == Some(&len) {
            return Ok(false); // already have it
        }
        if let Some((&s, &l)) = self.received.range(..end).next_back() {
            if s + l > offset {
                return Err(ChunkError::Overlap);
            }
        }
        self.received.insert(offset, len);
        Ok(true)
    }

    pub fn received_bytes(&self) -> u64 {
        self.received.values().sum()
    }

    /// First byte not yet received from the start: where a sequential sender resumes.
    pub fn resume_offset(&self) -> u64 {
        let mut pos = 0;
        for (&s, &l) in &self.received {
            if s != pos {
                break;
            }
            pos += l;
        }
        pos
    }

    pub fn missing(&self) -> Vec<(u64, u64)> {
        let mut gaps = Vec::new();
        let mut pos = 0;
        for (&s, &l) in &self.received {
            if s > pos {
                gaps.push((pos, s - pos));
            }
            pos = s + l;
        }
        if pos < self.size {
            gaps.push((pos, self.size - pos));
        }
        gaps
    }

    pub fn is_complete(&self) -> bool {
        self.received_bytes() == self.size
    }

    /// Progress in [0, 1]. Empty files are complete.
    pub fn progress(&self) -> f64 {
        if self.size == 0 {
            1.0
        } else {
            self.received_bytes() as f64 / self.size as f64
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sequential_complete() {
        let mut m = Manifest::new(2_500, 1_000);
        assert_eq!(m.accept(0, 1_000), Ok(true));
        assert_eq!(m.accept(1_000, 1_000), Ok(true));
        assert_eq!(m.accept(2_000, 500), Ok(true));
        assert!(m.is_complete());
        assert_eq!(m.resume_offset(), 2_500);
        assert!(m.missing().is_empty());
    }

    #[test]
    fn interrupted_then_resumed() {
        let mut m = Manifest::new(5_000, 1_000);
        m.accept(0, 1_000).unwrap();
        m.accept(1_000, 1_000).unwrap();
        m.accept(3_000, 1_000).unwrap(); // out of order, then connection drops
        assert_eq!(m.resume_offset(), 2_000);
        assert_eq!(m.missing(), vec![(2_000, 1_000), (4_000, 1_000)]);
        assert!((m.progress() - 0.6).abs() < 1e-9);
        m.accept(2_000, 1_000).unwrap();
        m.accept(4_000, 1_000).unwrap();
        assert!(m.is_complete());
    }

    #[test]
    fn duplicate_is_idempotent_overlap_rejected() {
        let mut m = Manifest::new(3_000, 1_000);
        assert_eq!(m.accept(1_000, 1_000), Ok(true));
        assert_eq!(m.accept(1_000, 1_000), Ok(false));
        assert_eq!(m.received_bytes(), 1_000);
        assert_eq!(m.accept(500, 1_000), Err(ChunkError::Misaligned));
    }

    #[test]
    fn bounds() {
        let mut m = Manifest::new(1_500, 1_000);
        assert_eq!(m.accept(0, 0), Err(ChunkError::Empty));
        assert_eq!(m.accept(1_000, 1_000), Err(ChunkError::PastEnd));
        assert_eq!(m.accept(0, 500), Err(ChunkError::Misaligned));
        assert_eq!(m.accept(u64::MAX - 10, 100), Err(ChunkError::PastEnd));
        assert_eq!(Manifest::new(0, 1_000).progress(), 1.0);
        let mut big = Manifest::new(10 * MAX_CHUNK, MAX_CHUNK);
        assert_eq!(big.accept(0, MAX_CHUNK + 1), Err(ChunkError::TooLarge));
    }
}
