package com.sole.cinevault.profiles

/** US age ratings on one ladder, so films (G, PG...) and TV (TV-Y, TV-14...) compare with each other. */
object ParentalLogic {
    /** Highest rating a Kids profile may allow, in the order an adult picks them. */
    val ceilings: List<Pair<String, Int>> = listOf("G" to 0, "PG" to 1, "PG-13" to 2, "R" to 3)
    const val DEFAULT_CEILING = 1 // PG

    /** Null means the rating is missing or not understood; such titles are hidden unless approved. */
    fun rank(cert: String?): Int? = when (cert?.trim()?.uppercase()) {
        "G", "TV-Y", "TV-G" -> 0
        "PG", "TV-Y7", "TV-Y7-FV", "TV-PG" -> 1
        "PG-13", "TV-14" -> 2
        "R", "TV-MA" -> 3
        "NC-17" -> 4
        else -> null
    }

    fun ratingAllowed(cert: String?, ceiling: Int): Boolean = rank(cert)?.let { it <= ceiling } ?: false

    fun folderKey(folderPath: String) = "f:$folderPath"
    fun showKey(showTitle: String) = "s:" + showTitle.lowercase().filter { it.isLetterOrDigit() }
    fun filmKey(path: String) = "v:$path"

    /** A title shows when an adult approved it (file, series or folder) OR its rating passes. */
    fun allowed(
        path: String,
        folderPath: String,
        isTv: Boolean,
        title: String,
        cert: String?,
        ceiling: Int,
        approved: Set<String>
    ): Boolean {
        if (approved.isEmpty() && cert == null) return false
        if (filmKey(path) in approved) return true
        if (isTv && showKey(title) in approved) return true
        if (folderPath.isNotEmpty() && approved.any { it.startsWith("f:") && isInside(folderPath, it.removePrefix("f:")) }) return true
        return ratingAllowed(cert, ceiling)
    }

    /** True when [folderPath] is the approved folder or somewhere below it. */
    fun isInside(folderPath: String, approvedFolder: String): Boolean {
        if (approvedFolder.isEmpty()) return false
        val a = approvedFolder.trimEnd('/')
        val f = folderPath.trimEnd('/')
        return f == a || f.startsWith("$a/")
    }

    /** Picks the US certification out of TMDB's per-country list. Blank answers are skipped. */
    fun usMovieCertification(results: List<Pair<String, List<String>>>): String? =
        results.firstOrNull { it.first == "US" }?.second?.firstOrNull { it.isNotBlank() }?.trim()

    fun usTvRating(results: List<Pair<String, String>>): String? =
        results.firstOrNull { it.first == "US" && it.second.isNotBlank() }?.second?.trim()

    /** Recovery code shown once when an adult PIN is set. Readable, no look-alike characters. */
    fun newRecoveryCode(random: java.util.Random = java.security.SecureRandom()): String {
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        return (0 until 10).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
            .let { it.substring(0, 5) + "-" + it.substring(5) }
    }

    fun normaliseRecovery(input: String): String = input.uppercase().filter { it.isLetterOrDigit() }
}
