package nl.giejay.android.tv.immich.api

import com.google.common.truth.Truth.assertThat
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ApiClientFactoryTest {

    @Test
    fun failedRequestIsNotSentAgainWithoutTheApiKey() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(MockResponse().setBody("should not be reached"))
        val client = ApiClientFactory.getClient(disableSsl = false, apiKey = " key ", debugMode = false)

        assertThrows(IOException::class.java) {
            client.newCall(Request.Builder().url(server.url("/")).build()).execute()
        }

        assertThat(server.requestCount).isEqualTo(1)
        assertThat(server.takeRequest().getHeader("x-api-key")).isEqualTo("key")
        server.shutdown()
    }
}
