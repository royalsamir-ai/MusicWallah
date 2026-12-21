package com.musicwallah.core.extractor

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

/**
 * Custom NewPipeExtractor Downloader reusing the shared OkHttp connection pool.
 */
class NewPipeDownloader(
    private val okHttpClient: OkHttpClient,
    private val userAgent: String = DEFAULT_UA,
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val body = dataToSend?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .method(method, body)
            .url(url)
            .header("User-Agent", userAgent)

        headers.forEach { (headerName, headerValues) ->
            when {
                headerValues.size > 1 -> {
                    builder.removeHeader(headerName)
                    headerValues.forEach { value -> builder.addHeader(headerName, value) }
                }
                headerValues.size == 1 -> builder.header(headerName, headerValues.first())
            }
        }

        val response = okHttpClient.newCall(builder.build()).execute()
        response.use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val responseBody = resp.body.string()
            val latestUrl = resp.request.url.toString()
            return Response(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                responseBody,
                latestUrl,
            )
        }
    }

    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
