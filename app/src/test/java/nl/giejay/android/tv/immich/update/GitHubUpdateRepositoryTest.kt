package nl.giejay.android.tv.immich.update

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import nl.giejay.android.tv.immich.api.serializer.ApiJson
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

private const val APK = "pretend this is an apk"

class GitHubUpdateRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun repository(currentTag: String) =
        GitHubUpdateRepository(ApiJson, temp.root.resolve("updates"), currentTag, server.url("/latest").toString())

    private fun enqueueRelease(sha256: String = APK.encodeUtf8().sha256().hex()) = server.enqueue(
        MockResponse().setBody(
            """{"tag_name":"spartan-new","name":"Immich TV 8.2.0","published_at":"2026-12-24T01:30:33Z","draft":false,
            "assets":[{"name":"ImmichTV.apk","size":${APK.length},"digest":"sha256:$sha256",
            "browser_download_url":"${server.url("/apk")}"}]}""",
        ),
    )

    @Test
    fun offersAReleaseWithAnotherTag() = runTest {
        enqueueRelease()
        val release = repository("spartan-old").findUpdate().getOrNull()
        assertThat(release?.name).isEqualTo("Immich TV 8.2.0")
        assertThat(release?.publishedAt).isEqualTo(Instant.parse("2026-12-24T01:30:33Z"))
        assertThat(server.takeRequest().getHeader("x-api-key")).isNull()
    }

    @Test
    fun findsNothingWhenRunningTheLatestRelease() = runTest {
        enqueueRelease()
        val result = repository("spartan-new").findUpdate()
        assertThat(result.isRight()).isTrue()
        assertThat(result.getOrNull()).isNull()
    }

    @Test
    fun localBuildsNeverContactGitHub() = runTest {
        assertThat(repository("").findUpdate().getOrNull()).isNull()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun serverErrorIsReportedAsAFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        assertThat(repository("spartan-old").findUpdate().isLeft()).isTrue()
    }

    @Test
    fun downloadsTheApkAndReportsProgress() = runTest {
        enqueueRelease()
        server.enqueue(MockResponse().setBody(APK))
        val repository = repository("spartan-old")
        val progress = mutableListOf<Int>()

        val apk = repository.download(repository.findUpdate().getOrNull()!!) { progress += it }.getOrNull()

        assertThat(apk?.readText()).isEqualTo(APK)
        assertThat(progress.last()).isEqualTo(100)
    }

    @Test
    fun corruptDownloadIsRefusedAndDeleted() = runTest {
        enqueueRelease(sha256 = "0".repeat(64))
        server.enqueue(MockResponse().setBody(APK))
        val repository = repository("spartan-old")

        val result = repository.download(repository.findUpdate().getOrNull()!!) { }

        assertThat(result.isLeft()).isTrue()
        assertThat(temp.root.walk().filter { it.isFile }.toList()).isEmpty()
    }
}
