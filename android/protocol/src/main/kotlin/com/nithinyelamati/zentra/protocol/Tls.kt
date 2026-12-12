package com.nithinyelamati.zentra.protocol

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** Presents exactly one identity (the phone's) as the TLS client certificate. */
class SingleKeyManager(
    private val alias: String,
    private val key: PrivateKey,
    private val chain: Array<X509Certificate>,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(alias)
    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = alias
    override fun chooseEngineClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?) = alias
    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
    override fun getCertificateChain(alias: String?): Array<X509Certificate>? = if (alias == this.alias) chain else null
    override fun getPrivateKey(alias: String?): PrivateKey? = if (alias == this.alias) key else null
}

/**
 * Trust is by fingerprint pinning, not CA chains (ADR-002). With [expectedFp] null (pairing),
 * the PC certificate is only recorded; pairing then binds it into the code both users compare.
 * With [expectedFp] set, any other certificate fails the TLS handshake.
 */
class PinningTrustManager(private val expectedFp: String?) : X509TrustManager {
    @Volatile
    var seenFp: String? = null
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("The PC sent no certificate")
        val fp = ZentraCrypto.fingerprint(leaf.encoded)
        seenFp = fp
        if (expectedFp != null && fp != expectedFp) {
            throw CertificateException("This isn't the PC you paired with (certificate changed)")
        }
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("The phone never accepts incoming TLS connections")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
