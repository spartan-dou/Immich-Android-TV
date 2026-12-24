package nl.giejay.android.tv.immich.auth

import com.google.common.truth.Truth.assertThat
import nl.giejay.android.tv.immich.auth.LocalLoginServer.LoginForm
import nl.giejay.android.tv.immich.auth.LocalLoginServer.LoginResult
import nl.giejay.android.tv.immich.auth.LocalLoginServer.SsoStart
import org.junit.Test

class LocalLoginServerTest {

    private class FakeSignIn(var result: LoginResult = LoginResult(true, "Signed in")) : LocalLoginServer.LocalSignIn {
        val forms = mutableListOf<LoginForm>()
        var ssoStart = SsoStart("https://sso.example.com/auth", null)

        override fun withPassword(form: LoginForm): LoginResult = result.also { forms += form }
        override fun startSso(hostInput: String, redirectUri: String): SsoStart = ssoStart
        override fun finishSso(callbackUrl: String, params: Map<String, String>): LoginResult = result
    }

    private val signIn = FakeSignIn()
    private val texts = LocalLoginPageTexts(
        "Immich", "Server", "SSO", "or", "Email", "Password", "Submit", "notice", "redirect", "Too many attempts",
    )
    private val server = LocalLoginServer(texts, "https://photos.example.com", signIn)

    private fun parse(raw: String): HttpRequest? = readHttpRequest(raw.byteInputStream())

    @Test
    fun signInPageOnlyAnswersOnItsSecretPath() {
        assertThat(server.respondTo(HttpRequest("GET", "/")).status).isEqualTo(404)
        val page = server.respondTo(HttpRequest("GET", server.signInPath))
        assertThat(page.status).isEqualTo(200)
        assertThat(page.body).contains("https://photos.example.com")
    }

    @Test
    fun postedFormIsDecodedAndSignedIn() {
        val body = "host=https%3A%2F%2Fa.example.com&email=me%40example.com&password=p%26w+d"
        val request = parse("POST ${server.signInPath} HTTP/1.1\r\nContent-Length: ${body.length}\r\n\r\n$body")

        val response = server.respondTo(requireNotNull(request))

        assertThat(signIn.forms).containsExactly(LoginForm("https://a.example.com", "me@example.com", "p&w d"))
        assertThat(response.body).contains("Signed in")
    }

    @Test
    fun oversizedBodyIsRefusedWithoutSigningIn() {
        val request = parse("POST ${server.signInPath} HTTP/1.1\r\nContent-Length: 999999\r\n\r\n")
        assertThat(server.respondTo(requireNotNull(request)).status).isEqualTo(413)
        assertThat(signIn.forms).isEmpty()
    }

    @Test
    fun errorsShownOnThePageAreEscaped() {
        signIn.result = LoginResult(false, "<script>alert(1)</script>")
        val response = server.respondTo(HttpRequest("GET", LocalLoginServer.CALLBACK_PATH + "?state=x"))
        assertThat(response.body).doesNotContain("<script>")
        assertThat(response.body).contains("&lt;script&gt;")
    }

    @Test
    fun ssoRedirectsThePhoneToTheIdentityProvider() {
        val response = server.respondTo(HttpRequest("GET", server.signInPath + "/sso?host=https%3A%2F%2Fa.example.com"))
        assertThat(response.status).isEqualTo(302)
        assertThat(response.location).isEqualTo("https://sso.example.com/auth")
    }

    @Test
    fun stopsAnsweringSignInsAfterTooManyAttempts() {
        val post = HttpRequest("POST", server.signInPath)
        repeat(LocalLoginServer.MAX_ATTEMPTS) { assertThat(server.respondTo(post).status).isEqualTo(200) }
        assertThat(server.respondTo(post).status).isEqualTo(429)
        assertThat(signIn.forms).hasSize(LocalLoginServer.MAX_ATTEMPTS)
    }

    @Test
    fun emptyConnectionIsIgnored() {
        assertThat(parse("")).isNull()
    }
}
