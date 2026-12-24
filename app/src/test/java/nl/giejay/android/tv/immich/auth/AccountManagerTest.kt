package nl.giejay.android.tv.immich.auth

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import nl.giejay.android.tv.immich.shared.prefs.API_KEY
import nl.giejay.android.tv.immich.shared.prefs.HOST_NAME
import nl.giejay.android.tv.immich.shared.prefs.PreferenceManager
import nl.giejay.android.tv.immich.shared.prefs.SCREENSAVER_ALBUMS
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountManagerTest {

    @Before
    fun setUp() {
        PreferenceManager.init(ApplicationProvider.getApplicationContext())
        PreferenceManager.sharedPreference.edit().clear().commit()
        PreferenceManager.removeApiSettings()
        PreferenceManager.save(SCREENSAVER_ALBUMS, emptySet())
    }

    @Test
    fun adoptsTheSignInMadeBeforeAccountsExisted() {
        PreferenceManager.save(HOST_NAME, "https://photos.example.com")
        PreferenceManager.save(API_KEY, "key-1")

        val account = AccountManager.accounts().single()

        assertThat(account.name).isEqualTo("photos.example.com")
        assertThat(account.apiKey).isEqualTo("key-1")
        assertThat(AccountManager.activeId()).isEqualTo(account.id)
    }

    @Test
    fun switchingRestoresEachAccountsCredentialsAndAlbums() {
        val alice = AccountManager.add("Alice", "alice@example.com", "https://a.example.com", "key-a")
        PreferenceManager.save(SCREENSAVER_ALBUMS, setOf("album-a"))
        AccountManager.add("Bob", "bob@example.com", "https://b.example.com", "key-b")
        assertThat(PreferenceManager.get(SCREENSAVER_ALBUMS)).isEmpty()

        AccountManager.activate(alice.id)

        assertThat(PreferenceManager.get(HOST_NAME)).isEqualTo("https://a.example.com")
        assertThat(PreferenceManager.get(API_KEY)).isEqualTo("key-a")
        assertThat(PreferenceManager.get(SCREENSAVER_ALBUMS)).containsExactly("album-a")
    }

    @Test
    fun removingTheLastAccountSignsOut() {
        val alice = AccountManager.add("Alice", "alice@example.com", "https://a.example.com", "key-a")
        AccountManager.remove(alice.id)
        assertThat(AccountManager.accounts()).isEmpty()
        assertThat(PreferenceManager.isLoggedId()).isFalse()
    }
}
