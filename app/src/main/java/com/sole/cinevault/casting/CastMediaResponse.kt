package com.sole.cinevault.casting

import com.sole.cinevault.network.ShareableLibraryItem
import com.sole.cinevault.network.HttpByteRange
import com.sole.cinevault.network.parseHttpRange
import com.sole.cinevault.network.contentRangeHeader

/** Transport-independent response plan. No file is opened until authorization succeeds. */
data class CastMediaResponse(
    val status: Int,
    val headers: Map<String, String> = emptyMap(),
    val range: HttpByteRange? = null,
    val sendBody: Boolean = false,
)

fun planCastMediaResponse(
    authorization: CastMediaAuthorization,
    token: String?,
    item: ShareableLibraryItem,
    method: String,
    length: Long,
    mimeType: String,
    rangeHeader: String?,
): CastMediaResponse {
    if (!authorization.permits(token, item)) return CastMediaResponse(403)
    if (method != "GET" && method != "HEAD") return CastMediaResponse(405, mapOf("Allow" to "GET, HEAD"))
    if (length < 0) return CastMediaResponse(404)
    val requested = rangeHeader?.trim()
    // Reject malformed explicit ends before calling the existing Nearby parser.
    val validSyntax = requested == null || (Regex("bytes=[0-9]*-[0-9]*").matches(requested) &&
        requested.substringAfter('-').let { it.isEmpty() || it.toLongOrNull() != null })
    val range = if (validSyntax) parseHttpRange(requested, length) else null
    if (requested != null && range == null) return CastMediaResponse(
        416, mapOf("Content-Range" to "bytes */$length", "Content-Length" to "0"),
    )
    val bodyRange = range ?: if (length > 0) HttpByteRange(0, length - 1) else null
    val headers = linkedMapOf(
        "Content-Type" to mimeType.takeIf { it.matches(Regex("[A-Za-z0-9.+_-]+/[A-Za-z0-9.+_-]+")) }.orEmpty().ifEmpty { "application/octet-stream" },
        "Accept-Ranges" to "bytes",
        "Content-Length" to (bodyRange?.length ?: 0L).toString(),
        "Cache-Control" to "no-store",
    )
    if (range != null) headers["Content-Range"] = contentRangeHeader(range, length)
    return CastMediaResponse(if (range == null) 200 else 206, headers, bodyRange, method == "GET" && bodyRange != null)
}
