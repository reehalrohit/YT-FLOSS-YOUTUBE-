package io.github.ytfloss.data.extractor

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpNewPipeDownloader(
    private val client: OkHttpClient = sharedClient,
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: NewPipeRequest): NewPipeResponse {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBody = dataToSend?.toRequestBody(null)
            ?: if (httpMethod.equals("POST", ignoreCase = true) || httpMethod.equals("PUT", ignoreCase = true)) {
                ByteArray(0).toRequestBody(null)
            } else {
                null
            }

        val okRequestBuilder = Request.Builder()
            .method(httpMethod, requestBody)
            .url(url)
            .addHeader("User-Agent", USER_AGENT)

        headers.forEach { (headerName, headerValues) ->
            okRequestBuilder.removeHeader(headerName)
            headerValues.forEach { value ->
                okRequestBuilder.addHeader(headerName, value)
            }
        }

        val hasCookieHeader = headers.keys.any { it.equals("Cookie", ignoreCase = true) && !headers[it].isNullOrEmpty() }
        if (!hasCookieHeader) {
            cookieHeaderProvider?.invoke(url)?.takeIf { it.isNotBlank() }?.let { cookieVal ->
                okRequestBuilder.addHeader("Cookie", cookieVal)
            }
        }

        client.newCall(okRequestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyString = response.body?.string()
            val latestUrl = response.request.url.toString()
            return NewPipeResponse(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyString,
                latestUrl,
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        @Volatile
        var cookieHeaderProvider: ((url: String) -> String?)? = null

        /**
         * Single shared OkHttpClient across extraction, API calls, Coil, and downloads
         * to maximize HTTP/2 multiplexing and TCP/TLS connection reuse.
         */
        val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = 64
                        maxRequestsPerHost = 12
                    },
                )
                .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        /**
         * Lightweight child client sharing the same connection pool and dispatcher,
         * tuned with a slightly longer read timeout for live HLS/DASH segments.
         */
        val sharedPlaybackClient: OkHttpClient by lazy {
            sharedClient.newBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
                .build()
        }

        val sharedDownloader: OkHttpNewPipeDownloader by lazy {
            OkHttpNewPipeDownloader(sharedClient)
        }

        @OptIn(UnstableApi::class)
        val sharedPlaybackDataSourceFactory: OkHttpDataSource.Factory by lazy {
            OkHttpDataSource.Factory(sharedPlaybackClient)
                .setUserAgent(USER_AGENT)
        }

        fun defaultClient(): OkHttpClient = sharedClient
    }
}
