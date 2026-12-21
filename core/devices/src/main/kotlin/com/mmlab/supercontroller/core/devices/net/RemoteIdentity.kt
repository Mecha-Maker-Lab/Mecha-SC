package com.mmlab.supercontroller.core.devices.net

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.KeyManager
import javax.net.ssl.X509KeyManager
import javax.security.auth.x500.X500Principal

/** هوية التطبيق أمام التلفاز (شهادة عميل) وأمام ADB (مفتاح RSA). */
interface RemoteIdentity {
    val publicKey: RSAPublicKey
    fun keyManagers(): Array<KeyManager>

    /** توقيع RSA PKCS#1 لبيانات جاهزة (ADB يوقّع رمزه كأنه بصمة SHA-1). */
    fun signRaw(data: ByteArray): ByteArray
}

/**
 * المفتاح الخاص مولَّد داخل Android Keystore ولا يغادره أبدًا (لا يُنسخ ولا يُزامَن).
 * الشهادة موقّعة ذاتيًا يولّدها Keystore نفسه.
 */
@Singleton
class KeystoreIdentity @Inject constructor() : RemoteIdentity {
    private val store: KeyStore by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    private fun ensure() {
        if (store.containsAlias(ALIAS)) return
        val start = Calendar.getInstance()
        val end = Calendar.getInstance().apply { add(Calendar.YEAR, VALID_YEARS) }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setKeySize(KEY_BITS)
            .setDigests(
                KeyProperties.DIGEST_NONE,
                KeyProperties.DIGEST_SHA1,
                KeyProperties.DIGEST_SHA256,
                KeyProperties.DIGEST_SHA384,
                KeyProperties.DIGEST_SHA512,
            )
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
            .setCertificateSubject(X500Principal("CN=Super Controller"))
            .setCertificateSerialNumber(BigInteger.ONE)
            .setCertificateNotBefore(start.time)
            .setCertificateNotAfter(end.time)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, PROVIDER).apply { initialize(spec) }.generateKeyPair()
    }

    private val certificate: X509Certificate get() = ensure().let { store.getCertificate(ALIAS) as X509Certificate }
    private val privateKey: PrivateKey get() = ensure().let { store.getKey(ALIAS, null) as PrivateKey }

    override val publicKey: RSAPublicKey get() = certificate.publicKey as RSAPublicKey

    override fun signRaw(data: ByteArray): ByteArray = Signature.getInstance("NONEwithRSA").run {
        initSign(privateKey)
        update(data)
        sign()
    }

    override fun keyManagers(): Array<KeyManager> = arrayOf(
        object : X509KeyManager {
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
            override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(certificate)
            override fun getPrivateKey(alias: String?): PrivateKey = privateKey
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = emptyArray()
            override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        },
    )

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "sc-remote-identity"
        const val KEY_BITS = 2048
        const val VALID_YEARS = 20
    }
}
