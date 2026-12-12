//! Token-bucket rate limiter with an injectable clock (milliseconds).

#[derive(Debug, Clone)]
pub struct TokenBucket {
    capacity: f64,
    tokens: f64,
    refill_per_ms: f64,
    last_ms: u64,
}

impl TokenBucket {
    /// `capacity` burst size, refilled at `per_second` tokens/s.
    pub fn new(capacity: u32, per_second: f64, now_ms: u64) -> Self {
        assert!(capacity > 0 && per_second > 0.0);
        Self {
            capacity: capacity as f64,
            tokens: capacity as f64,
            refill_per_ms: per_second / 1000.0,
            last_ms: now_ms,
        }
    }

    fn refill(&mut self, now_ms: u64) {
        let elapsed = now_ms.saturating_sub(self.last_ms) as f64;
        self.tokens = (self.tokens + elapsed * self.refill_per_ms).min(self.capacity);
        self.last_ms = self.last_ms.max(now_ms);
    }

    /// Ok(()) if allowed, Err(retry_after_ms) otherwise.
    pub fn try_take(&mut self, now_ms: u64) -> Result<(), u64> {
        self.refill(now_ms);
        if self.tokens >= 1.0 {
            self.tokens -= 1.0;
            Ok(())
        } else {
            Err(((1.0 - self.tokens) / self.refill_per_ms).ceil() as u64)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn burst_then_refill() {
        let mut b = TokenBucket::new(3, 2.0, 0); // 3 burst, 2/s
        assert!(b.try_take(0).is_ok());
        assert!(b.try_take(0).is_ok());
        assert!(b.try_take(0).is_ok());
        let wait = b.try_take(0).unwrap_err();
        assert_eq!(wait, 500);
        assert!(b.try_take(499).is_err());
        assert!(b.try_take(500).is_ok());
    }

    #[test]
    fn clock_going_backwards_does_not_mint_tokens() {
        let mut b = TokenBucket::new(1, 1.0, 10_000);
        assert!(b.try_take(10_000).is_ok());
        assert!(b.try_take(5_000).is_err());
        assert!(b.try_take(10_500).is_err());
        assert!(b.try_take(11_000).is_ok());
    }

    #[test]
    fn never_exceeds_capacity() {
        let mut b = TokenBucket::new(2, 100.0, 0);
        let _ = b.try_take(0);
        assert!(b.try_take(1_000_000).is_ok());
        assert!(b.try_take(1_000_000).is_ok());
        assert!(b.try_take(1_000_000).is_err());
    }
}
