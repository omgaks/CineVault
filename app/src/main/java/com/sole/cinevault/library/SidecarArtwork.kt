package com.sole.cinevault.library

/**
 * Pure rules for finding artwork and NFO files that sit next to a video
 * (Kodi / Jellyfin / Plex naming). No Android calls in here, so it is testable.
 */
object SidecarNames {
    val imageExtensions = listOf("jpg", "jpeg", "png", "webp")

    private fun base(videoName: String) = videoName.substringBeforeLast('.')

    /** Names (without extension) to try, best first. Folder-wide names only when [allowGeneric]. */
    fun posterNames(videoName: String, allowGeneric: Boolean): List<String> {
        val b = base(videoName)
        val specific = listOf("$b-poster", "$b.poster", b)
        return if (allowGeneric) specific + listOf("poster", "folder", "cover", "movie") else specific
    }

    fun backdropNames(videoName: String, allowGeneric: Boolean): List<String> {
        val b = base(videoName)
        val specific = listOf("$b-fanart", "$b-backdrop", "$b-background", "$b.fanart")
        return if (allowGeneric) specific + listOf("fanart", "backdrop", "background") else specific
    }

    fun nfoNames(videoName: String, allowGeneric: Boolean): List<String> {
        val b = base(videoName)
        return if (allowGeneric) listOf(b, "movie") else listOf(b)
    }

    /** First file in [files] matching a wanted name + any of [extensions], case-insensitive. */
    fun pick(files: List<String>, wantedNames: List<String>, extensions: List<String> = imageExtensions): String? {
        val byLower = files.associateBy { it.lowercase() }
        for (name in wantedNames) for (ext in extensions) {
            byLower["${name.lowercase()}.$ext"]?.let { return it }
        }
        return null
    }
}

data class SafLocation(val volume: String, val dir: String, val fileName: String) {
    val parentDir: String? get() = if (dir.isEmpty()) null else dir.substringBeforeLast('/', "")
}

/** Maps a real filesystem path to its Storage Access Framework volume + folder. Null for URIs/streams. */
fun safLocationOf(videoPath: String): SafLocation? {
    val path = videoPath.trim()
    val rest: String
    val volume: String
    when {
        path.startsWith("/storage/emulated/0/") -> { volume = "primary"; rest = path.removePrefix("/storage/emulated/0/") }
        path.startsWith("/storage/self/primary/") -> { volume = "primary"; rest = path.removePrefix("/storage/self/primary/") }
        path.startsWith("/sdcard/") -> { volume = "primary"; rest = path.removePrefix("/sdcard/") }
        path.startsWith("/storage/") -> {
            val after = path.removePrefix("/storage/")
            val id = after.substringBefore('/')
            if (id.isBlank() || id == "emulated" || id == "self" || !after.contains('/')) return null
            volume = id; rest = after.substringAfter('/')
        }
        else -> return null
    }
    if (rest.isBlank()) return null
    val dir = rest.substringBeforeLast('/', "")
    return SafLocation(volume, dir, rest.substringAfterLast('/'))
}

fun safDocumentId(volume: String, dir: String): String = "$volume:$dir"

/** [treeDocId] is a picked folder's document id, e.g. "primary:Movies". */
fun treeCovers(treeDocId: String, volume: String, dir: String): Boolean {
    if (treeDocId.substringBefore(':') != volume) return false
    val rel = treeDocId.substringAfter(':', "").trim('/')
    return rel.isEmpty() || dir == rel || dir.startsWith("$rel/")
}

/** Bounded Kodi metadata only. No document types, entity declarations, network or file resolution. */
fun parseNfoTmdbId(text: String): Int? {
    if (text.length > 65536 || "<!" in text) return null
    val data = text.trim().removePrefix("\uFEFF").trim()
    val url = Regex("""https?://(?:www\.)?themoviedb\.org/movie/([0-9]{1,9})(?:[-/?#][^\s]*)?""",
        RegexOption.IGNORE_CASE).matchEntire(data)
    if (url != null) return url.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
    if (!data.startsWith('<')) return null
    val ids = mutableSetOf<Int>()
    val value = StringBuilder()
    val handler = object : org.xml.sax.helpers.DefaultHandler() {
        var depth = 0
        var reading = false
        override fun resolveEntity(publicId: String?, systemId: String?): org.xml.sax.InputSource =
            throw org.xml.sax.SAXException("External reference")
        override fun startElement(uri: String?, localName: String?, qName: String, attributes: org.xml.sax.Attributes) {
            if (++depth > 32 || reading) throw org.xml.sax.SAXException("Invalid nesting")
            val id = qName.equals("tmdbid", true) ||
                (qName.equals("uniqueid", true) && attributes.getValue("type").equals("tmdb", true))
            if (depth == 1 && !id && !qName.equals("movie", true)) throw org.xml.sax.SAXException("Not a movie")
            reading = id && depth <= 2
            value.setLength(0)
        }
        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (reading) value.append(ch, start, length)
        }
        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (reading) {
                val raw = value.toString().trim()
                if (!raw.matches(Regex("[0-9]{1,9}"))) throw org.xml.sax.SAXException("Invalid ID")
                ids.add(raw.toInt())
            }
            reading = false
            depth--
        }
    }
    return try {
        javax.xml.parsers.SAXParserFactory.newInstance().newSAXParser()
            .parse(org.xml.sax.InputSource(java.io.StringReader(data)), handler)
        ids.singleOrNull()?.takeIf { it > 0 }
    } catch (_: org.xml.sax.SAXException) {
        null
    } catch (_: javax.xml.parsers.ParserConfigurationException) {
        null
    } catch (_: java.io.IOException) {
        null
    }
}

/** Deliberately excludes title, source location, credentials, artwork URLs and viewing history. */
internal fun identityNfo(id: Int): String {
    require(id in 1..999999999)
    return """<movie><uniqueid type="tmdb" default="true">$id</uniqueid></movie>"""
}
