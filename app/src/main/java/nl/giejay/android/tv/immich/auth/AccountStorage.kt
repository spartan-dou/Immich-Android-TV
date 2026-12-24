package nl.giejay.android.tv.immich.auth

import nl.giejay.android.tv.immich.security.ApiKeyCipher
import nl.giejay.android.tv.immich.shared.prefs.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject

private const val ACCOUNTS_KEY = "accounts"

data class Account(
    val id: String,
    val name: String,
    val email: String?,
    val hostName: String,
    val apiKey: String,
    // Album and person ids only make sense for the account they come from
    val screensaverAlbums: Set<String> = emptySet(),
    val screensaverPeople: Set<String> = emptySet(),
    val channelAlbums: Set<String> = emptySet(),
    val excludedAlbums: Set<String> = emptySet()
)

/** The accounts known to this TV, as JSON in the app's preferences. */
internal object AccountStorage {
    private val prefs get() = PreferenceManager.sharedPreference

    fun read(): List<Account> {
        val array = JSONArray(prefs.getString(ACCOUNTS_KEY, null) ?: return emptyList())
        return (0 until array.length()).map { array.getJSONObject(it) }.mapNotNull { json ->
            // A key that can't be decrypted (keystore reset) leaves an unusable account: drop it
            val apiKey = ApiKeyCipher.decryptOrAdoptLegacy(json.optString("apiKey")).ifEmpty { return@mapNotNull null }
            Account(
                id = json.getString("id"),
                name = json.optString("name"),
                email = json.optString("email").ifEmpty { null },
                hostName = json.getString("hostName"),
                apiKey = apiKey,
                screensaverAlbums = json.stringSet("screensaverAlbums"),
                screensaverPeople = json.stringSet("screensaverPeople"),
                channelAlbums = json.stringSet("channelAlbums"),
                excludedAlbums = json.stringSet("excludedAlbums")
            )
        }
    }

    fun write(accounts: List<Account>) {
        val array = JSONArray(accounts.map { account ->
            JSONObject()
                .put("id", account.id)
                .put("name", account.name)
                .put("email", account.email.orEmpty())
                .put("hostName", account.hostName)
                // Encrypted at rest like the API_KEY pref
                .put("apiKey", ApiKeyCipher.encrypt(account.apiKey))
                .put("screensaverAlbums", JSONArray(account.screensaverAlbums.toList()))
                .put("screensaverPeople", JSONArray(account.screensaverPeople.toList()))
                .put("channelAlbums", JSONArray(account.channelAlbums.toList()))
                .put("excludedAlbums", JSONArray(account.excludedAlbums.toList()))
        })
        prefs.edit().putString(ACCOUNTS_KEY, array.toString()).apply()
    }

    private fun JSONObject.stringSet(key: String): Set<String> {
        val array = optJSONArray(key) ?: return emptySet()
        return (0 until array.length()).map { array.getString(it) }.toSet()
    }
}
