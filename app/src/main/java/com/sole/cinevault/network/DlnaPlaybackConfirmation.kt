package com.sole.cinevault.network

import com.sole.cinevault.casting.CastReceiverMedia
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun parseDlnaCurrentUri(xml: String, service: String): String? = runCatching {
    if (!validateDlnaCommandResponse(xml, service, "GetMediaInfo")) return null
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val doc = builder.parse(InputSource(StringReader(xml)))
    val response = doc.getElementsByTagNameNS(service, "GetMediaInfoResponse")
    if (response.length != 1) return null
    val children = response.item(0).childNodes
    val uris = (0 until children.length).mapNotNull { children.item(it) as? org.w3c.dom.Element }
        .filter { it.localName == "CurrentURI" }
    uris.singleOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() && it.length <= 4096 }
}.getOrNull()

internal fun confirmsDlnaPlayback(expected: String, before: String?, state: String?, after: String?): Boolean =
    expected.isNotBlank() && before == expected && after == expected && state == "PLAYING"

internal suspend fun awaitDlnaPlayback(
    renderer: DiscoveredDlnaRenderer,
    media: CastReceiverMedia,
): Boolean = withTimeoutOrNull(20000L) {
    val commands = DlnaTransportCommands(renderer)
    while (true) {
        val before = commands.currentUri()
        if (before == media.url) {
            val state = withContext(Dispatchers.IO) { probeRendererTransport(renderer) }
            if (state == "PLAYING" && confirmsDlnaPlayback(media.url, before, state, commands.currentUri())) {
                return@withTimeoutOrNull true
            }
        }
        delay(750L)
    }
    @Suppress("UNREACHABLE_CODE")
    false
} ?: false
