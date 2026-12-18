package com.sole.cinevault.library

import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

/** A show's TMDB ID is never an episode ID. Only read direct episode fields. */
internal fun episodeTitle(xml: String, expected: EpisodeInfo): String? {
    if (xml.length > 65536 || "<!" in xml) return null
    val fields = mutableMapOf<String, String>()
    val handler = object : DefaultHandler() {
        var depth = 0
        var key: String? = null
        val value = StringBuilder()
        override fun resolveEntity(publicId: String?, systemId: String?): org.xml.sax.InputSource =
            throw SAXException("External reference")
        override fun startElement(uri: String?, localName: String?, q: String, attributes: Attributes) {
            if (++depth > 24 || key != null || (depth == 1 && q != "episodedetails")) throw SAXException()
            if (depth == 2 && q in setOf("season", "episode", "title")) {
                if (q in fields) throw SAXException()
                key = q
                value.clear()
            }
        }
        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (key != null) value.append(ch, start, length)
        }
        override fun endElement(uri: String?, localName: String?, q: String) {
            key?.let { fields[it] = value.toString().trim() }
            key = null
            depth--
        }
    }
    try {
        javax.xml.parsers.SAXParserFactory.newInstance().newSAXParser()
            .parse(org.xml.sax.InputSource(java.io.StringReader(xml)), handler)
    } catch (_: SAXException) { return null }
      catch (_: javax.xml.parsers.ParserConfigurationException) { return null }
      catch (_: java.io.IOException) { return null }
    if (fields["season"]?.toIntOrNull() != expected.season ||
        fields["episode"]?.toIntOrNull() != expected.episode) return null
    return fields["title"]?.takeIf { it.length in 1..256 && it.none(Char::isISOControl) }
}

internal fun episodeNfo(info: EpisodeInfo, title: String): String {
    val safe = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return "<episodedetails><season>${info.season}</season><episode>${info.episode}</episode><title>$safe</title></episodedetails>"
}
