package nl.giejay.android.tv.immich.auth

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit

private const val TIMEOUT_SECONDS = 15L
private val REJECTED_CREDENTIALS = setOf(HttpURLConnection.HTTP_BAD_REQUEST, HttpURLConnection.HTTP_UNAUTHORIZED)

class LoginException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** API key created for the TV, with the account it belongs to (from Immich's login response). */
data class SignedInAccount(val apiKey: String, val name: String, val email: String)

/**
 * Exchanges Immich credentials (password or SSO) for an API key, directly against the user's own
 * server: login -> create an API key -> logout. The rest of the app keeps using API keys only.
 */
class ImmichLoginClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
) {

    fun createApiKey(hostName: String, email: String, password: String, keyName: String): SignedInAccount {
        val body = JSONObject().put("email", email).put("password", password)
        val login = execute(post("$hostName/api/auth/login", body)).use { response ->
            if (response.code in REJECTED_CREDENTIALS) {
                throw LoginException(errorMessage(response) ?: "Invalid email or password")
            }
            ensureSuccess(response)
            JSONObject(response.body?.string().orEmpty())
        }
        return createApiKeyWithSession(hostName, login, keyName)
    }

    /** Starts an SSO sign-in: returns the identity provider URL the phone must open. */
    fun startOAuth(hostName: String, redirectUri: String, state: String, codeChallenge: String): String {
        val body = JSONObject()
            .put("redirectUri", redirectUri)
            .put("state", state)
            .put("codeChallenge", codeChallenge)
        execute(post("$hostName/api/oauth/authorize", body)).use { response ->
            ensureSuccess(response)
            return JSONObject(response.body?.string().orEmpty()).optString("url").ifEmpty {
                throw LoginException("No SSO URL returned by the server")
            }
        }
    }

    /** Finishes an SSO sign-in from the URL the identity provider redirected the phone to. */
    fun createApiKeyWithOAuth(
        hostName: String,
        callbackUrl: String,
        state: String,
        codeVerifier: String,
        keyName: String,
    ): SignedInAccount {
        val body = JSONObject()
            .put("url", callbackUrl)
            .put("state", state)
            .put("codeVerifier", codeVerifier)
        val login = execute(post("$hostName/api/oauth/callback", body)).use { response ->
            ensureSuccess(response)
            JSONObject(response.body?.string().orEmpty())
        }
        return createApiKeyWithSession(hostName, login, keyName)
    }

    // login: Immich's LoginResponseDto (password and SSO sign-ins return the same thing)
    private fun createApiKeyWithSession(hostName: String, login: JSONObject, keyName: String): SignedInAccount {
        val accessToken = login.optString("accessToken").ifEmpty {
            throw LoginException("No access token returned by the server")
        }
        try {
            val apiKey = try {
                createKey(hostName, accessToken, keyName, PERMISSIONS)
            } catch (e: UnknownPermissionException) {
                // Older servers don't know every permission listed below
                Timber.w(e, "Server rejected the permission list, falling back to 'all'")
                createKey(hostName, accessToken, keyName, listOf("all"))
            }
            val email = login.optString("userEmail")
            return SignedInAccount(apiKey, login.optString("name").ifEmpty { email }, email)
        } finally {
            // The session is only needed to create the key
            logout(hostName, accessToken)
        }
    }

    private fun createKey(hostName: String, accessToken: String, keyName: String, permissions: List<String>): String {
        val body = JSONObject().put("name", keyName).put("permissions", JSONArray(permissions))
        execute(post("$hostName/api/api-keys", body, accessToken)).use { response ->
            if (response.code == HttpURLConnection.HTTP_BAD_REQUEST && permissions != listOf("all")) {
                throw UnknownPermissionException(errorMessage(response))
            }
            ensureSuccess(response)
            return JSONObject(response.body?.string().orEmpty()).optString("secret").ifEmpty {
                throw LoginException("No API key returned by the server")
            }
        }
    }

    private fun logout(hostName: String, accessToken: String) {
        try {
            execute(post("$hostName/api/auth/logout", JSONObject(), accessToken)).close()
        } catch (e: LoginException) {
            Timber.w(e, "Could not log out the temporary session")
        }
    }

    private fun post(url: String, body: JSONObject, accessToken: String? = null): Request =
        Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON))
            .apply { if (accessToken != null) header("Authorization", "Bearer $accessToken") }
            .build()

    private fun execute(request: Request): Response = try {
        client.newCall(request).execute()
    } catch (e: IOException) {
        throw LoginException("Could not reach the Immich server: ${e.message}", e)
    }

    private fun ensureSuccess(response: Response) {
        if (!response.isSuccessful) {
            throw LoginException(errorMessage(response) ?: "Unexpected server response (HTTP ${response.code})")
        }
    }

    private fun errorMessage(response: Response): String? = try {
        JSONObject(response.body?.string().orEmpty()).optString("message").ifEmpty { null }
    } catch (e: JSONException) {
        Timber.d(e, "Error response without a JSON message")
        null
    }

    private class UnknownPermissionException(message: String?) : Exception(message)

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        // Same list as "Required API Permissions" in the README
        val PERMISSIONS = listOf(
            "activity.read", "album.download", "album.read", "archive.read", "asset.download",
            "asset.read", "asset.update", "asset.view", "face.read", "folder.read", "library.read",
            "map.read", "memory.read",
            "partner.read", "person.read", "person.statistics", "session.read", "tag.asset", "tag.read",
            "timeline.read"
        )
    }
}
