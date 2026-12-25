@file:JvmName("OkHttpUtils")

package org.zeravrix.cataloge.rs.util

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.internal.toLongOrDefault
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

public suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    val callback = ContinuationCallCallback(this, continuation)
    continuation.invokeOnCancellation(callback)
    enqueue(callback)
}

public val Response.mimeType: String?
    get() = header("content-type")?.substringBefore(';')?.trim()?.nullIfEmpty()?.lowercase()

public val HttpUrl.isHttpOrHttps: Boolean
    get() = scheme.equals("https", ignoreCase = true) || scheme.equals("http", ignoreCase = true)

public fun Headers.Builder.mergeWith(other: Headers, replaceExisting: Boolean): Headers.Builder {
    for ((name, value) in other) {
        if (replaceExisting || this[name] == null) {
            this[name] = value
        }
    }
    return this
}

private const val DEFAULT_COPY_LIMIT_BYTES = 2L * 1024L * 1024L

// Cap buffered copies to avoid OOM on oversized HTTP responses.
public fun Response.copy(): Response = newBuilder()
    .body(peekBody(DEFAULT_COPY_LIMIT_BYTES))
    .build()

public fun Response.Builder.setHeader(name: String, value: String?): Response.Builder = if (value == null) {
    removeHeader(name)
} else {
    header(name, value)
}

public inline fun Response.map(mapper: (ResponseBody) -> ResponseBody): Response {
    contract {
        callsInPlace(mapper, InvocationKind.AT_MOST_ONCE)
    }
    return body.use { responseBody ->
        newBuilder()
            .body(mapper(responseBody))
            .build()
    }
}

public fun Response.headersContentLength(
    defaultValue: Long = -1,
): Long = headers["Content-Length"]?.toLongOrDefault(defaultValue) ?: defaultValue
