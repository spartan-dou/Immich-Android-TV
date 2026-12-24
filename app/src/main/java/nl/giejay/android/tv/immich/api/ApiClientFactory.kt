package nl.giejay.android.tv.immich.api

import nl.giejay.android.tv.immich.api.interceptor.ResponseLoggingInterceptor
import nl.giejay.android.tv.immich.api.util.UnsafeOkHttpClient
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import timber.log.Timber

object ApiClientFactory {

    // Clients built from it share one connection pool and dispatcher (API calls, Glide, ...)
    // instead of each opening their own connections and threads
    private val baseClient: OkHttpClient by lazy { OkHttpClient() }

    fun getClient(disableSsl: Boolean, apiKey: String, debugMode: Boolean): OkHttpClient {
        val apiKeyInterceptor = interceptor(apiKey)
        val builder = if (disableSsl)
            UnsafeOkHttpClient.unsafeOkHttpClient()
        else baseClient.newBuilder()
        builder.addInterceptor(apiKeyInterceptor)
        return if(debugMode){
            builder.addInterceptor(ResponseLoggingInterceptor()).build()
        } else
            builder.build()
    }

    private fun interceptor(apiKey: String): Interceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
        try {
            request.header("x-api-key", apiKey.trim())
        } catch (e: IllegalArgumentException) {
            Timber.e(e, "The API key contains characters that can't be sent, sending the request without it")
        }
        // Outside the try: a network failure must not be retried, least of all without the key
        chain.proceed(request.build())
    }
}
