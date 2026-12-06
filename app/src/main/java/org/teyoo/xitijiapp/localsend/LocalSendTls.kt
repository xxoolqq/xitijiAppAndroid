package org.teyoo.xitijiapp.localsend

import android.content.Context
import org.teyoo.xitijiapp.R
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * LocalSend 在 HTTPS 模式下要求客户端证书（任何有效的自签名证书都会被接受）。
 * 这里使用内置的 PKCS#12 客户端证书，并信任对端自签名证书。
 */
object LocalSendTls {

    private const val PASSWORD = "localsend"

    @Volatile
    private var cached: SSLContext? = null

    @Volatile
    private var cachedFingerprint: String? = null

    fun sslContext(context: Context): SSLContext {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val keyStore = KeyStore.getInstance("PKCS12")
            context.resources.openRawResource(R.raw.ls_client).use { input ->
                keyStore.load(input, PASSWORD.toCharArray())
            }
            val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            kmf.init(keyStore, PASSWORD.toCharArray())

            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }

            val ctx = SSLContext.getInstance("TLS")
            ctx.init(kmf.keyManagers, arrayOf<TrustManager>(trustAll), SecureRandom())

            val alias = keyStore.aliases().toList().firstOrNull()
            val cert = alias?.let { keyStore.getCertificate(it) as? X509Certificate }
            if (cert != null) {
                cachedFingerprint = MessageDigest.getInstance("SHA-256")
                    .digest(cert.encoded)
                    .joinToString("") { "%02X".format(it) }
            }
            cached = ctx
            return ctx
        }
    }

    fun fingerprint(context: Context): String {
        sslContext(context)
        return cachedFingerprint ?: ""
    }
}
