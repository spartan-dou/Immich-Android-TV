package nl.giejay.android.tv.immich.auth

import timber.log.Timber
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Minimal HTTP server serving a sign-in page to a phone on the same network.
 * It only runs while the local sign-in screen is visible and the sign-in page only answers on a
 * random, unguessable path, so credentials never go through a third-party server.
 *
 * SSO: the identity provider redirects the phone back to [callbackUrl], which must be allowed as
 * a redirect URI for Immich's OAuth client. The port is fixed so that URI doesn't change.
 */
class LocalLoginServer(
    texts: LocalLoginPageTexts,
    private val defaultHostName: String,
    private val signIn: LocalSignIn,
) {
    data class LoginForm(val hostName: String, val email: String, val password: String)

    data class LoginResult(val success: Boolean, val message: String)

    data class SsoStart(val redirectUrl: String?, val error: String?)

    /** What the page can ask for. Called on the server thread. */
    interface LocalSignIn {
        fun withPassword(form: LoginForm): LoginResult
        fun startSso(hostInput: String, redirectUri: String): SsoStart
        fun finishSso(callbackUrl: String, params: Map<String, String>): LoginResult
    }

    internal val signInPath = "/${randomToken()}"
    private val pages = LocalLoginPages(texts, signInPath)
    private var serverSocket: ServerSocket? = null
    private var baseUrl = ""

    @Volatile
    private var attempts = 0

    private val callbackUrl: String get() = baseUrl + CALLBACK_PATH

    /** Returns the URL of the sign-in page, or null without a local network. */
    fun start(): String? {
        val address = localIpv4Address() ?: return null
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(PORT))
        }
        serverSocket = socket
        baseUrl = "http://$address:$PORT"
        thread(name = "local-login-server", isDaemon = true) {
            while (!socket.isClosed) serveNextClient(socket)
        }
        return baseUrl + signInPath
    }

    fun stop() {
        serverSocket?.close()
        serverSocket = null
    }

    // Anyone on the network can send garbage: no request may take the server (or the app) down
    @Suppress("TooGenericExceptionCaught")
    private fun serveNextClient(socket: ServerSocket) {
        try {
            socket.accept().use(::handle)
        } catch (e: Exception) {
            if (!socket.isClosed) Timber.w(e, "Local sign-in request failed")
        }
    }

    @Throws(IOException::class)
    private fun handle(client: Socket) {
        client.soTimeout = SOCKET_TIMEOUT_MS
        readHttpRequest(client.getInputStream())?.let { respondTo(it).writeTo(client.getOutputStream()) }
    }

    internal fun respondTo(request: HttpRequest): HttpResponse = when (request.path) {
        signInPath -> when (request.method) {
            "GET" -> HttpResponse.ok(pages.form(defaultHostName, callbackUrl, error = null))
            "POST" -> request.form?.let { limitAttempts { signInWithPassword(it) } } ?: HttpResponse.tooLarge()
            else -> HttpResponse.methodNotAllowed()
        }
        "$signInPath/sso" -> onGet(request) { limitAttempts { startSso(request.query["host"].orEmpty()) } }
        // Fixed path: only acts on the state of an SSO sign-in started from the secret path
        CALLBACK_PATH -> onGet(request) {
            resultPage(signIn.finishSso(baseUrl + request.target, request.query), defaultHostName)
        }
        else -> HttpResponse.notFound()
    }

    private fun signInWithPassword(form: Map<String, String>): HttpResponse {
        val login = LoginForm(form["host"].orEmpty(), form["email"].orEmpty(), form["password"].orEmpty())
        return resultPage(signIn.withPassword(login), login.hostName)
    }

    private fun startSso(hostName: String): HttpResponse {
        val start = signIn.startSso(hostName, callbackUrl)
        return start.redirectUrl?.let { HttpResponse.redirect(it) }
            ?: HttpResponse.ok(pages.form(hostName, callbackUrl, start.error.orEmpty()))
    }

    private fun resultPage(result: LoginResult, hostName: String): HttpResponse = HttpResponse.ok(
        if (result.success) pages.message(result.message) else pages.form(hostName, callbackUrl, result.message),
    )

    private fun limitAttempts(action: () -> HttpResponse): HttpResponse {
        if (++attempts <= MAX_ATTEMPTS) return action()
        stop()
        return HttpResponse.tooManyRequests(pages.tooManyAttempts())
    }

    companion object {
        const val PORT = 47913
        const val CALLBACK_PATH = "/oauth-callback"
        internal const val MAX_ATTEMPTS = 10
        private const val SOCKET_TIMEOUT_MS = 10_000
    }
}

private const val TOKEN_BYTES = 16

private fun onGet(request: HttpRequest, action: () -> HttpResponse): HttpResponse =
    if (request.method == "GET") action() else HttpResponse.methodNotAllowed()

private fun randomToken(): String =
    ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

// Ethernet or Wi-Fi address the phone can reach on the local network
private fun localIpv4Address(): String? = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
    .flatMap { it.inetAddresses.toList() }
    .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
    ?.hostAddress
