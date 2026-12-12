//! Mutual-TLS WebSocket server (PC side). Unknown peers may only pair, and only while
//! the PC user has pairing mode switched on. Pinned peers get a control session.

use crate::crypto;
use crate::identity::Identity;
use crate::pairing::{Out, Phase, Responder};
use crate::protocol::{self, Inbound};
use crate::trust::TrustStore;
use futures_util::{SinkExt, StreamExt};
use rustls::client::danger::HandshakeSignatureValid;
use rustls::crypto::WebPkiSupportedAlgorithms;
use rustls::pki_types::{CertificateDer, PrivateKeyDer, PrivatePkcs8KeyDer, UnixTime};
use rustls::server::danger::{ClientCertVerified, ClientCertVerifier};
use rustls::{DigitallySignedStruct, DistinguishedName, SignatureScheme};
use serde::Serialize;
use serde_json::{json, Value};
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tokio::net::{TcpListener, TcpStream};
use tokio::sync::{broadcast, mpsc, oneshot, watch};
use tokio::time::MissedTickBehavior;
use tokio_rustls::TlsAcceptor;
use tokio_tungstenite::tungstenite::handshake::server::{ErrorResponse, Request, Response};
use tokio_tungstenite::tungstenite::http::StatusCode;
use tokio_tungstenite::tungstenite::protocol::frame::coding::CloseCode;
use tokio_tungstenite::tungstenite::protocol::{CloseFrame, WebSocketConfig};
use tokio_tungstenite::tungstenite::Message;
use tokio_tungstenite::WebSocketStream;
use zentra_core::command::Command;
use zentra_core::ratelimit::TokenBucket;

pub const DEFAULT_PORT: u16 = 47800;
const PAIR_TIMEOUT: Duration = Duration::from_secs(120);
const MAX_FAILED_PAIRINGS: usize = 5;
const FAILURE_WINDOW: Duration = Duration::from_secs(600);
const IDLE_TIMEOUT: Duration = Duration::from_secs(45);

type Ws = WebSocketStream<tokio_rustls::server::TlsStream<TcpStream>>;

#[derive(Debug, Clone, PartialEq)]
pub struct HostError {
    /// One of the protocol error codes, e.g. `permission_denied`, `not_supported`, `internal`.
    pub code: &'static str,
    pub message: String,
}

/// The PC capabilities the link exposes. Implemented by the desktop app.
pub trait Host: Send + Sync + 'static {
    /// `pc.metrics` payload.
    fn metrics(&self) -> Value;
    /// `pc.config` payload.
    fn config(&self) -> Value;
    fn execute(&self, cmd: Command) -> Result<(), HostError>;
}

#[derive(Debug, Clone, Serialize, PartialEq)]
#[serde(
    tag = "kind",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum LinkEvent {
    PairingRequest {
        code: String,
        peer_name: String,
    },
    PairingFinished {
        ok: bool,
        peer_name: String,
        reason: String,
    },
    Connected {
        fingerprint: String,
        name: String,
    },
    Disconnected {
        fingerprint: String,
        name: String,
    },
    CommandRan {
        name: String,
        command: String,
        ok: bool,
        detail: String,
    },
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DeviceInfo {
    pub fingerprint: String,
    pub id: String,
    pub name: String,
    pub paired_at: u64,
    pub online: bool,
}

/// Accepts any client certificate at the TLS layer but still verifies the handshake
/// signature, so the peer proves possession of its key. Trust is decided afterwards by
/// fingerprint pinning (ADR-002).
#[derive(Debug)]
struct AnyClientCert {
    algs: WebPkiSupportedAlgorithms,
}

impl ClientCertVerifier for AnyClientCert {
    fn offer_client_auth(&self) -> bool {
        true
    }
    fn client_auth_mandatory(&self) -> bool {
        true
    }
    fn root_hint_subjects(&self) -> &[DistinguishedName] {
        &[]
    }
    fn verify_client_cert(
        &self,
        _end_entity: &CertificateDer<'_>,
        _intermediates: &[CertificateDer<'_>],
        _now: UnixTime,
    ) -> Result<ClientCertVerified, rustls::Error> {
        Ok(ClientCertVerified::assertion())
    }
    fn verify_tls12_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        rustls::crypto::verify_tls12_signature(message, cert, dss, &self.algs)
    }
    fn verify_tls13_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        rustls::crypto::verify_tls13_signature(message, cert, dss, &self.algs)
    }
    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.algs.supported_schemes()
    }
}

struct Shared {
    own_fp: String,
    pc_name: String,
    host: Arc<dyn Host>,
    trust: Mutex<TrustStore>,
    pairing_mode: AtomicBool,
    pairing_busy: AtomicBool,
    failures: Mutex<Vec<Instant>>,
    decision: Mutex<Option<oneshot::Sender<bool>>>,
    events: mpsc::UnboundedSender<LinkEvent>,
    config_tx: watch::Sender<u64>,
    revoke_tx: broadcast::Sender<String>,
    online: Mutex<HashMap<String, String>>,
}

impl Shared {
    fn emit(&self, ev: LinkEvent) {
        let _ = self.events.send(ev);
    }

    fn retry_after_ms(&self) -> Option<u64> {
        let mut f = self.failures.lock().unwrap();
        f.retain(|t| t.elapsed() < FAILURE_WINDOW);
        (f.len() >= MAX_FAILED_PAIRINGS)
            .then(|| (FAILURE_WINDOW.saturating_sub(f[0].elapsed())).as_millis() as u64)
    }

    fn record_failure(&self) {
        self.failures.lock().unwrap().push(Instant::now());
    }
}

/// Handle to the running server.
#[derive(Clone)]
pub struct Link {
    s: Arc<Shared>,
    port: u16,
}

impl Link {
    /// Binds `0.0.0.0:port` (use 0 for an ephemeral port in tests) and starts accepting.
    pub async fn start(
        identity: &Identity,
        pc_name: &str,
        port: u16,
        trust: TrustStore,
        host: Arc<dyn Host>,
        events: mpsc::UnboundedSender<LinkEvent>,
    ) -> Result<Link, String> {
        // ring keeps the Windows build free of CMake/NASM (aws-lc-rs needs them). rustls marks it
        // deprecated only because it lacks post-quantum key exchange; classical ECDHE is still used.
        #[allow(deprecated)]
        let provider = Arc::new(rustls::crypto::ring::default_provider());
        let algs = provider.signature_verification_algorithms;
        let cfg = rustls::ServerConfig::builder_with_provider(provider)
            .with_protocol_versions(&[&rustls::version::TLS13, &rustls::version::TLS12])
            .map_err(|e| e.to_string())?
            .with_client_cert_verifier(Arc::new(AnyClientCert { algs }))
            .with_single_cert(
                vec![CertificateDer::from(identity.cert_der.clone())],
                PrivateKeyDer::Pkcs8(PrivatePkcs8KeyDer::from(identity.key_der.clone())),
            )
            .map_err(|e| e.to_string())?;
        let acceptor = TlsAcceptor::from(Arc::new(cfg));
        let listener = TcpListener::bind(("0.0.0.0", port))
            .await
            .map_err(|e| format!("Couldn't listen on port {port}: {e}"))?;
        let port = listener.local_addr().map_err(|e| e.to_string())?.port();
        let (config_tx, _) = watch::channel(0u64);
        let (revoke_tx, _) = broadcast::channel(16);
        let s = Arc::new(Shared {
            own_fp: identity.fingerprint(),
            pc_name: pc_name.chars().take(64).collect(),
            host,
            trust: Mutex::new(trust),
            pairing_mode: AtomicBool::new(false),
            pairing_busy: AtomicBool::new(false),
            failures: Mutex::new(Vec::new()),
            decision: Mutex::new(None),
            events,
            config_tx,
            revoke_tx,
            online: Mutex::new(HashMap::new()),
        });
        let accept_s = s.clone();
        tokio::spawn(async move {
            loop {
                match listener.accept().await {
                    Ok((tcp, _addr)) => {
                        let (s, acc) = (accept_s.clone(), acceptor.clone());
                        tokio::spawn(async move {
                            let _ = handle(s, acc, tcp).await;
                        });
                    }
                    Err(_) => tokio::time::sleep(Duration::from_millis(200)).await,
                }
            }
        });
        Ok(Link { s, port })
    }

    pub fn port(&self) -> u16 {
        self.port
    }

    pub fn fingerprint(&self) -> &str {
        &self.s.own_fp
    }

    pub fn set_pairing_mode(&self, on: bool) {
        self.s.pairing_mode.store(on, Ordering::SeqCst);
        if !on {
            if let Some(tx) = self.s.decision.lock().unwrap().take() {
                let _ = tx.send(false);
            }
        }
    }

    pub fn pairing_mode(&self) -> bool {
        self.s.pairing_mode.load(Ordering::SeqCst)
    }

    /// The PC user's answer to the current pairing request. Returns false if none is pending.
    pub fn respond_pairing(&self, accept: bool) -> bool {
        self.s
            .decision
            .lock()
            .unwrap()
            .take()
            .map(|tx| tx.send(accept).is_ok())
            .unwrap_or(false)
    }

    pub fn devices(&self) -> Vec<DeviceInfo> {
        let online = self.s.online.lock().unwrap().clone();
        self.s
            .trust
            .lock()
            .unwrap()
            .trusted
            .iter()
            .map(|d| DeviceInfo {
                fingerprint: d.fingerprint.clone(),
                id: crypto::device_id(&d.fingerprint),
                name: d.name.clone(),
                paired_at: d.paired_at,
                online: online.contains_key(&d.fingerprint),
            })
            .collect()
    }

    /// Removes a phone's access and disconnects it immediately if online.
    pub fn revoke(&self, fp: &str) -> Result<(), String> {
        self.s
            .trust
            .lock()
            .unwrap()
            .revoke(fp)
            .map_err(|e| e.to_string())?;
        let _ = self.s.revoke_tx.send(fp.to_string());
        Ok(())
    }

    /// Pushes a fresh `pc.config` to every connected phone.
    pub fn config_changed(&self) {
        self.s.config_tx.send_modify(|v| *v += 1);
    }
}

fn check_path(req: &Request, resp: Response) -> Result<Response, ErrorResponse> {
    if req.uri().path() == "/v1/ws" {
        Ok(resp)
    } else {
        let mut r = ErrorResponse::new(Some("not found".into()));
        *r.status_mut() = StatusCode::NOT_FOUND;
        Err(r)
    }
}

fn close_msg(code: u16, reason: &'static str) -> Message {
    Message::Close(Some(CloseFrame {
        code: CloseCode::from(code),
        reason: reason.into(),
    }))
}

async fn handle(s: Arc<Shared>, acc: TlsAcceptor, tcp: TcpStream) -> Result<(), String> {
    tcp.set_nodelay(true).ok();
    let tls = tokio::time::timeout(Duration::from_secs(10), acc.accept(tcp))
        .await
        .map_err(|_| "TLS handshake timed out".to_string())?
        .map_err(|e| e.to_string())?;
    let peer = tls
        .get_ref()
        .1
        .peer_certificates()
        .and_then(|c| c.first())
        .map(|c| crypto::fingerprint(c.as_ref()))
        .ok_or("client certificate required")?;
    let cfg = WebSocketConfig {
        max_message_size: Some(1 << 20),
        max_frame_size: Some(1 << 20),
        ..Default::default()
    };
    let mut ws = tokio::time::timeout(
        Duration::from_secs(10),
        tokio_tungstenite::accept_hdr_async_with_config(tls, check_path, Some(cfg)),
    )
    .await
    .map_err(|_| "WebSocket handshake timed out".to_string())?
    .map_err(|e| e.to_string())?;

    let (revoked, trusted) = {
        let t = s.trust.lock().unwrap();
        (t.is_revoked(&peer), t.is_trusted(&peer))
    };
    if revoked {
        let _ = ws.send(close_msg(4403, "revoked")).await;
        return Ok(());
    }
    if trusted {
        session_auth(s, ws, peer).await
    } else {
        session_pair(s, ws, peer).await
    }
}

async fn next_text(ws: &mut Ws) -> Option<String> {
    while let Some(msg) = ws.next().await {
        match msg {
            Ok(Message::Text(t)) => return Some(t),
            Ok(Message::Ping(_)) | Ok(Message::Pong(_)) | Ok(Message::Frame(_)) => continue,
            _ => return None,
        }
    }
    None
}

async fn reject(mut ws: Ws, text: String, code: u16, reason: &'static str) -> Result<(), String> {
    let _ = ws.send(Message::text(text)).await;
    let _ = ws.send(close_msg(code, reason)).await;
    Ok(())
}

struct BusyGuard(Arc<Shared>);

impl Drop for BusyGuard {
    fn drop(&mut self) {
        self.0.decision.lock().unwrap().take();
        self.0.pairing_busy.store(false, Ordering::SeqCst);
    }
}

async fn session_pair(s: Arc<Shared>, mut ws: Ws, peer: String) -> Result<(), String> {
    let Ok(Some(first)) = tokio::time::timeout(Duration::from_secs(30), next_text(&mut ws)).await
    else {
        return Ok(());
    };
    let env = match protocol::parse(&first) {
        Ok(e) => e,
        Err(e) => {
            return reject(
                ws,
                protocol::error("invalid_message", &e, None),
                4400,
                "invalid",
            )
            .await
        }
    };
    if env.kind != "pair.hello" {
        return reject(
            ws,
            protocol::error("unauthenticated", "pair first", Some(&env.id)),
            4401,
            "unauthenticated",
        )
        .await;
    }
    if !s.pairing_mode.load(Ordering::SeqCst) {
        let msg = "Pairing is off on this PC. Open ZENTRA on the PC and choose Pair a phone.";
        return reject(
            ws,
            protocol::error("permission_denied", msg, Some(&env.id)),
            4401,
            "pairing off",
        )
        .await;
    }
    if let Some(wait) = s.retry_after_ms() {
        let text = protocol::make(
            "error",
            json!({ "code": "rate_limited", "message": "Too many pairing attempts. Try again later.", "retryAfterMs": wait }),
            Some(&env.id),
        );
        return reject(ws, text, 4429, "rate limited").await;
    }
    if s.pairing_busy.swap(true, Ordering::SeqCst) {
        return reject(
            ws,
            protocol::make("pair.abort", json!({ "reason": "busy" }), None),
            4409,
            "busy",
        )
        .await;
    }
    let guard = BusyGuard(s.clone());

    let mut r = Responder::new(&s.own_fp, &peer, &s.pc_name, crypto::new_nonce());
    let deadline = tokio::time::Instant::now() + PAIR_TIMEOUT;
    let mut decision_rx: Option<oneshot::Receiver<bool>> = None;
    let mut pending = match protocol::validate_inbound(&env) {
        Ok(m) => r.on_message(m, &env.id),
        Err(e) => {
            return reject(
                ws,
                protocol::error("invalid_message", &e, Some(&env.id)),
                4400,
                "invalid",
            )
            .await
        }
    };

    loop {
        for o in std::mem::take(&mut pending) {
            match o {
                Out::Send(t) => ws.send(Message::text(t)).await.map_err(|e| e.to_string())?,
                Out::AskUser { code, peer_name } => {
                    let (tx, rx) = oneshot::channel();
                    *s.decision.lock().unwrap() = Some(tx);
                    decision_rx = Some(rx);
                    s.emit(LinkEvent::PairingRequest { code, peer_name });
                }
                Out::Paired { peer_name } => {
                    s.trust
                        .lock()
                        .unwrap()
                        .trust(&peer, &peer_name)
                        .map_err(|e| e.to_string())?;
                    s.pairing_mode.store(false, Ordering::SeqCst);
                    s.emit(LinkEvent::PairingFinished {
                        ok: true,
                        peer_name,
                        reason: String::new(),
                    });
                    drop(guard);
                    return session_auth(s, ws, peer).await;
                }
                Out::Fail(reason) => {
                    s.record_failure();
                    s.emit(LinkEvent::PairingFinished {
                        ok: false,
                        peer_name: r.peer_name().into(),
                        reason: reason.into(),
                    });
                    let _ = ws.send(close_msg(4400, "pairing failed")).await;
                    return Ok(());
                }
            }
        }
        tokio::select! {
            msg = next_text(&mut ws) => {
                let Some(text) = msg else {
                    if r.phase() != Phase::Done {
                        s.record_failure();
                        s.emit(LinkEvent::PairingFinished { ok: false, peer_name: r.peer_name().into(), reason: "disconnected".into() });
                    }
                    return Ok(());
                };
                pending = match protocol::parse(&text).and_then(|e| protocol::validate_inbound(&e).map(|m| (m, e.id))) {
                    Ok((m, id)) => r.on_message(m, &id),
                    Err(e) => {
                        let _ = ws.send(Message::text(protocol::error("invalid_message", &e, None))).await;
                        vec![Out::Send(protocol::make("pair.abort", json!({ "reason": "protocol" }), None)), Out::Fail("protocol")]
                    }
                };
            }
            d = async {
                match decision_rx.as_mut() {
                    Some(rx) => rx.await.unwrap_or(false),
                    None => std::future::pending().await,
                }
            } => {
                decision_rx = None;
                pending = r.user_decision(d);
            }
            _ = tokio::time::sleep_until(deadline) => {
                pending = vec![Out::Send(protocol::make("pair.abort", json!({ "reason": "timeout" }), None)), Out::Fail("timeout")];
            }
        }
    }
}

async fn session_auth(s: Arc<Shared>, ws: Ws, peer: String) -> Result<(), String> {
    let name = s
        .trust
        .lock()
        .unwrap()
        .name_of(&peer)
        .unwrap_or_else(|| "Phone".into());
    s.online.lock().unwrap().insert(peer.clone(), name.clone());
    s.emit(LinkEvent::Connected {
        fingerprint: peer.clone(),
        name: name.clone(),
    });
    let res = run_auth(&s, ws, &peer, &name).await;
    s.online.lock().unwrap().remove(&peer);
    s.emit(LinkEvent::Disconnected {
        fingerprint: peer,
        name,
    });
    res
}

async fn run_auth(s: &Arc<Shared>, ws: Ws, peer: &str, name: &str) -> Result<(), String> {
    let (mut sink, mut stream) = ws.split();
    let (out_tx, mut out_rx) = mpsc::channel::<Message>(64);
    let writer = tokio::spawn(async move {
        while let Some(m) = out_rx.recv().await {
            let is_close = matches!(m, Message::Close(_));
            if sink.send(m).await.is_err() || is_close {
                break;
            }
        }
    });

    let mut config_rx = s.config_tx.subscribe();
    let mut revoke_rx = s.revoke_tx.subscribe();
    let mut tick = tokio::time::interval(Duration::from_secs(1));
    tick.set_missed_tick_behavior(MissedTickBehavior::Skip);
    let started = Instant::now();
    let mut bucket = TokenBucket::new(20, 10.0, 0);
    let mut last_seen = Instant::now();
    let mut invalid: Vec<Instant> = Vec::new();

    let _ = out_tx
        .send(Message::text(protocol::make(
            "pc.config",
            s.host.config(),
            None,
        )))
        .await;

    loop {
        tokio::select! {
            _ = tick.tick() => {
                if last_seen.elapsed() > IDLE_TIMEOUT {
                    let _ = out_tx.send(close_msg(1001, "idle")).await;
                    break;
                }
                let host = s.host.clone();
                let m = tokio::task::spawn_blocking(move || host.metrics()).await.unwrap_or(Value::Null);
                if m.is_object() && out_tx.send(Message::text(protocol::make("pc.metrics", m, None))).await.is_err() {
                    break;
                }
            }
            r = config_rx.changed() => {
                if r.is_err() { break; }
                let _ = out_tx.send(Message::text(protocol::make("pc.config", s.host.config(), None))).await;
            }
            r = revoke_rx.recv() => {
                match r {
                    Ok(fp) if fp == peer => { let _ = out_tx.send(close_msg(4403, "revoked")).await; break; }
                    Err(broadcast::error::RecvError::Closed) => break,
                    _ => {}
                }
            }
            msg = stream.next() => {
                let Some(Ok(msg)) = msg else { break };
                last_seen = Instant::now();
                let text = match msg {
                    Message::Text(t) => t,
                    Message::Close(_) | Message::Binary(_) => break,
                    _ => continue,
                };
                let env = match protocol::parse(&text) {
                    Ok(e) => e,
                    Err(e) => {
                        invalid.retain(|t| t.elapsed() < Duration::from_secs(60));
                        invalid.push(Instant::now());
                        let _ = out_tx.send(Message::text(protocol::error("invalid_message", &e, None))).await;
                        if invalid.len() >= 20 { let _ = out_tx.send(close_msg(4429, "too many invalid messages")).await; break; }
                        continue;
                    }
                };
                if bucket.try_take(started.elapsed().as_millis() as u64).is_err() {
                    let _ = out_tx.send(Message::text(protocol::error("rate_limited", "Slow down", Some(&env.id)))).await;
                    continue;
                }
                match protocol::validate_inbound(&env) {
                    Ok(Inbound::Command(cmd)) => {
                        let (host, tx, id, s2, who) = (s.host.clone(), out_tx.clone(), env.id.clone(), s.clone(), name.to_string());
                        let desc = env.kind.clone();
                        tokio::spawn(async move {
                            let res = tokio::task::spawn_blocking(move || host.execute(cmd))
                                .await
                                .unwrap_or_else(|e| Err(HostError { code: "internal", message: e.to_string() }));
                            let reply = match &res {
                                Ok(()) => protocol::make("pc.ack", json!({}), Some(&id)),
                                Err(e) => protocol::error(e.code, &e.message, Some(&id)),
                            };
                            s2.emit(LinkEvent::CommandRan {
                                name: who,
                                command: desc,
                                ok: res.is_ok(),
                                detail: res.err().map(|e| e.message).unwrap_or_default(),
                            });
                            let _ = tx.send(Message::text(reply)).await;
                        });
                    }
                    Ok(_) => {
                        let _ = out_tx.send(Message::text(protocol::error("conflict", "already paired", Some(&env.id)))).await;
                    }
                    Err(e) => {
                        invalid.retain(|t| t.elapsed() < Duration::from_secs(60));
                        invalid.push(Instant::now());
                        let _ = out_tx.send(Message::text(protocol::error("invalid_message", &e, Some(&env.id)))).await;
                        if invalid.len() >= 20 { let _ = out_tx.send(close_msg(4429, "too many invalid messages")).await; break; }
                    }
                }
            }
        }
    }
    drop(out_tx);
    let _ = writer.await;
    Ok(())
}
