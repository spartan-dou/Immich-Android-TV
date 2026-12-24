package nl.giejay.android.tv.immich.auth

import com.google.common.truth.Truth.assertThat
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImmichLoginClientTest {

    private val server = MockWebServer()
    private val host get() = server.url("").toString().removeSuffix("/")

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setBody(body)

    private fun enqueueLogin() =
        server.enqueue(json(201, """{"accessToken":"session","name":"Alice","userEmail":"a@example.com"}"""))

    @Test
    fun createsARestrictedKeyThenClosesTheSession() {
        enqueueLogin()
        server.enqueue(json(201, """{"secret":"key-1"}"""))
        server.enqueue(json(200, "{}"))

        val account = ImmichLoginClient().createApiKey(host, "a@example.com", "pw", "TV")

        assertThat(account).isEqualTo(SignedInAccount("key-1", "Alice", "a@example.com"))
        server.takeRequest()
        val body = server.takeRequest().body.readUtf8()
        assertThat(body).contains("map.read")
        assertThat(body).doesNotContain("\"all\"")
        assertThat(server.takeRequest().path).isEqualTo("/api/auth/logout")
    }

    @Test
    fun rejectedKeyNeverFallsBackToFullAccess() {
        enqueueLogin()
        server.enqueue(json(400, """{"message":"bad permission"}"""))
        server.enqueue(json(200, "{}"))

        val error = assertThrows(LoginException::class.java) {
            ImmichLoginClient().createApiKey(host, "a@example.com", "pw", "TV")
        }

        assertThat(error).hasMessageThat().isEqualTo("bad permission")
        // login, one key request, logout
        assertThat(server.requestCount).isEqualTo(3)
    }

    @Test
    fun ssoUrlThatIsNotHttpIsRefused() {
        server.enqueue(json(201, """{"url":"javascript:alert(1)"}"""))
        assertThrows(LoginException::class.java) {
            ImmichLoginClient().startOAuth(host, "http://tv/oauth-callback", "state", "challenge")
        }
    }
}
