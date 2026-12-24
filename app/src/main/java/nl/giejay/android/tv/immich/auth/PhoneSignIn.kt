package nl.giejay.android.tv.immich.auth

import android.os.Build
import androidx.annotation.StringRes
import nl.giejay.android.tv.immich.R
import nl.giejay.android.tv.immich.auth.LocalLoginServer.LoginResult
import nl.giejay.android.tv.immich.auth.LocalLoginServer.SsoStart
import nl.giejay.android.tv.immich.shared.prefs.PreferenceManager

/** Signs in to Immich with what the phone sent. Runs on the server thread, network calls included. */
internal class PhoneSignIn(
    private val string: (Int) -> String,
    private val onSignedIn: (hostName: String, account: SignedInAccount) -> Unit,
    private val client: ImmichLoginClient = ImmichLoginClient(),
) : LocalLoginServer.LocalSignIn {
    private data class PendingSso(val hostName: String, val state: String, val codeVerifier: String)

    @Volatile
    private var pendingSso: PendingSso? = null

    override fun withPassword(form: LocalLoginServer.LoginForm): LoginResult {
        val hostName = validHostName(form.hostName) ?: return failure(R.string.enter_valid_server_url)
        return signIn(hostName) { client.createApiKey(hostName, form.email.trim(), form.password, keyName()) }
    }

    override fun startSso(hostInput: String, redirectUri: String): SsoStart {
        val hostName = validHostName(hostInput) ?: return SsoStart(null, string(R.string.enter_valid_server_url))
        val pending = PendingSso(hostName, Pkce.newState(), Pkce.newCodeVerifier())
        return try {
            val challenge = Pkce.codeChallenge(pending.codeVerifier)
            val url = client.startOAuth(hostName, redirectUri, pending.state, challenge)
            pendingSso = pending
            SsoStart(url, null)
        } catch (e: LoginException) {
            SsoStart(null, e.message ?: string(R.string.local_sign_in_failed))
        }
    }

    override fun finishSso(callbackUrl: String, params: Map<String, String>): LoginResult {
        val pending = pendingSso?.takeIf { it.state == params["state"] }
            ?: return failure(R.string.local_sign_in_sso_not_started)
        // One attempt per SSO start: the authorization code can only be used once
        pendingSso = null
        val error = params["error"]
        return if (error != null) {
            LoginResult(false, params["error_description"] ?: error)
        } else {
            signIn(pending.hostName) {
                client.createApiKeyWithOAuth(
                    pending.hostName, callbackUrl, pending.state, pending.codeVerifier, keyName(),
                )
            }
        }
    }

    private fun signIn(hostName: String, createApiKey: () -> SignedInAccount): LoginResult = try {
        onSignedIn(hostName, createApiKey())
        LoginResult(true, string(R.string.local_sign_in_success))
    } catch (e: LoginException) {
        LoginResult(false, e.message ?: string(R.string.local_sign_in_failed))
    }

    private fun failure(@StringRes message: Int) = LoginResult(false, string(message))

    // The app appends /api itself
    private fun validHostName(input: String): String? =
        input.trim().removeSuffix("/").removeSuffix("/api").removeSuffix("/")
            .takeIf { PreferenceManager.isValid(it, "placeholder") }

    private fun keyName(): String = "Immich TV (${Build.MODEL})"
}
