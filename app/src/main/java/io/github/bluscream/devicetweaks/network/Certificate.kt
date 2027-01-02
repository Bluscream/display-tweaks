package io.github.bluscream.devicetweaks.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.security.auth.x500.X500Principal

/**
 * The certificate of this device, signed by itself, because nobody else could confirm an address at home. Android makes
 * the key where no app can read it, so it can't be copied off the device. It stays the same until the app is uninstalled.
 */
object Certificate {
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "network"
    private const val SERIAL_BITS = 120
    private val LIFETIME: Duration = Duration.ofDays(20 * 365)

    /** Blocks for a moment the first time. Throws when Android can't make or use the key. */
    fun sockets(): SSLSocketFactory {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store(), null) }
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }.socketFactory
    }

    /** What a browser shows as SHA-256 fingerprint, so that one can compare it. */
    fun fingerprint(): String =
        MessageDigest.getInstance("SHA-256").digest(store().getCertificate(ALIAS).encoded).joinToString(":") { "%02X".format(it) }

    private fun store(): KeyStore = synchronized(this) {
        KeyStore.getInstance(STORE).apply { load(null) }.also { if (!it.containsAlias(ALIAS)) create() }
    }

    private fun create() {
        val now = System.currentTimeMillis()
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            // NONE because TLS brings what it has hashed itself.
            .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
            // Says nothing about the device or the app to strangers.
            .setCertificateSubject(X500Principal("CN=localhost"))
            .setCertificateSerialNumber(BigInteger(SERIAL_BITS, SecureRandom()).add(BigInteger.ONE))
            // A day earlier, for other devices whose clock is behind.
            .setCertificateNotBefore(Date(now - Duration.ofDays(1).toMillis()))
            .setCertificateNotAfter(Date(now + LIFETIME.toMillis()))
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply { initialize(spec) }.generateKeyPair()
    }
}
