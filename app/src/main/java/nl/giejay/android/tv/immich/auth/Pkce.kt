package nl.giejay.android.tv.immich.auth

import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom

private const val VERIFIER_BYTES = 32
private const val STATE_BYTES = 16

/** PKCE (RFC 7636): random verifier, S256 challenge sent to the identity provider. */
internal object Pkce {
    fun newCodeVerifier(): String = randomUrlSafe(VERIFIER_BYTES)

    fun newState(): String = randomUrlSafe(STATE_BYTES)

    fun codeChallenge(verifier: String): String =
        base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    private fun randomUrlSafe(bytes: Int): String =
        base64Url(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    // Unpadded, as RFC 7636 requires. Okio rather than java.util.Base64, which needs API 26
    internal fun base64Url(bytes: ByteArray): String = bytes.toByteString().base64Url().trimEnd('=')
}
