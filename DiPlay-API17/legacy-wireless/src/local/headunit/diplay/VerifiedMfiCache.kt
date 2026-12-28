package local.headunit.diplay

import android.content.Context
import android.security.KeyChain
import java.security.cert.CertificateFactory
import java.util.Locale
import com.shilapi.xcertplay.mfi.LocalMfiAuthenticationClient

object VerifiedMfiCache {
    private var prepared: PreparedValue<LocalMfiAuthenticationClient>? = null

    private const val ALIAS = "hu_accessory_key_alias"
    private fun prefs(context: Context) =
        context.getSharedPreferences("hybrid_settings", Context.MODE_PRIVATE)

    @JvmStatic fun selected(context: Context) = prefs(context).contains(ALIAS)

    // Only an explicitly selected accessory certificate is eligible. Never export
    // a private key, read system credentials in bulk, or log a certificate or alias.
    private fun loadSelected(context: Context, alias: String): LocalMfiAuthenticationClient {
        val leaf = requireNotNull(KeyChain.getCertificateChain(context, alias)?.firstOrNull())
        leaf.checkValidity()
        val issuer = leaf.issuerX500Principal.name.lowercase(Locale.US)
        require(leaf.basicConstraints < 0 && leaf.publicKey.algorithm.equals("EC", true))
        require("apple" in issuer && ("accessor" in issuer || "mfi" in issuer || "iap" in issuer))
        require(leaf.keyUsage?.firstOrNull() != false)
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertPath(listOf(leaf)).getEncoded("PKCS7")
        val handle = requireNotNull(KeyChain.getPrivateKey(context, alias))
        return LocalMfiAuthenticationClient.fromProvider(handle, certificate)
    }

    /** Called off the UI thread after Android grants the selected alias. */
    @JvmStatic fun select(context: Context, alias: String) {
        loadSelected(context, alias)
        synchronized(this) {
            prefs(context).edit().putString(ALIAS, alias).apply()
            prepared = null
        }
    }

    @JvmStatic @Synchronized fun clearSelection(context: Context) {
        prefs(context).edit().remove(ALIAS).apply()
        prepared = null
    }

    @Synchronized private fun value(context: Context): PreparedValue<LocalMfiAuthenticationClient> {
        prepared?.let { return it }
        val app = context.applicationContext
        return PreparedValue {
            val alias = prefs(app).getString(ALIAS, null)
            if (alias == null) LocalMfiAuthenticationClient.load(PlatformSupport.prepareMfi(app))
            else loadSelected(app, alias)
        }.also { prepared = it }
    }

    @JvmStatic fun warm(context: Context) {
        runCatching { value(context).warm() }
    }

    @JvmStatic @Synchronized fun ready(): Boolean = prepared?.completedValue() != null

    fun get(
        context: Context,
        onSignature: (Int) -> Unit,
        onRetryFailure: (Throwable) -> Unit = {},
    ): LocalMfiAuthenticationClient {
        val alias = prefs(context).getString(ALIAS, null)
        val client = if (alias == null) value(context).getWithRetry(onRetryFailure)
                     else loadSelected(context, alias)
        return client.withSignatureObserver(onSignature)
    }
}
