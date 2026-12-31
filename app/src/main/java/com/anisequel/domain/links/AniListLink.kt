package com.anisequel.domain.links

/**
 * An AniList URL the app can open on its own page.
 *
 * AniList Markdown is full of links to its own entity pages, and those used to
 * leave the app for the browser even though every one of them has an in-app
 * destination. Parsing the URL here keeps the routing decision pure and testable:
 * a host that is not AniList, an unknown path, a non-positive id and a malformed
 * username all fall through to the ordinary external-link path instead of
 * navigating nowhere.
 *
 * Only the forms AniList itself writes are accepted:
 *   - `https://anilist.co/anime/123` and the `www.` host
 *   - `/anime/123` relative links that appear in Markdown
 *   - an optional trailing slash, slug, query or fragment
 */
sealed interface AniListLink {
    data class Media(val id: Int, val type: String) : AniListLink
    data class Staff(val id: Int) : AniListLink
    data class Character(val id: Int) : AniListLink
    data class Studio(val id: Int) : AniListLink
    data class User(val name: String) : AniListLink

    companion object {
        private val USERNAME = Regex("""[A-Za-z0-9_-]{1,64}""")

        fun parse(raw: String): AniListLink? {
            val value = raw.trim()
            if (value.isEmpty()) return null

            // Query and fragment do not affect which entity the path names.
            val withoutSuffix = value.substringBefore('#').substringBefore('?')
            val path: String = if (withoutSuffix.startsWith("/")) {
                withoutSuffix
            } else {
                val schemeEnd = withoutSuffix.indexOf("://")
                val rest = if (schemeEnd > 0) {
                    val scheme = withoutSuffix.substring(0, schemeEnd).lowercase()
                    if (scheme != "http" && scheme != "https") return null
                    withoutSuffix.substring(schemeEnd + 3)
                } else {
                    // Markdown authors routinely write anilist.co/anime/123 without
                    // a scheme; that is still an AniList entity link.
                    withoutSuffix
                }
                val slash = rest.indexOf('/')
                if (slash < 0) return null
                val authority = rest.substring(0, slash).lowercase()
                val host = authority.substringAfter('@').substringBefore(':')
                if (host != "anilist.co" && host != "www.anilist.co") return null
                rest.substring(slash)
            }

            val segments = path.split('/').filter { it.isNotEmpty() }
            if (segments.size < 2) return null
            val kind = segments[0].lowercase()
            val target = segments[1]
            return when (kind) {
                "anime" -> parseId(target)?.let { Media(it, "ANIME") }
                "manga" -> parseId(target)?.let { Media(it, "MANGA") }
                "staff" -> parseId(target)?.let { Staff(it) }
                "character" -> parseId(target)?.let { Character(it) }
                "studio" -> parseId(target)?.let { Studio(it) }
                "user" -> target
                    .takeIf { segments.size == 2 && USERNAME.matches(it) }
                    ?.let { User(it) }
                else -> null
            }
        }

        private fun parseId(value: String): Int? =
            value.toIntOrNull()?.takeIf { it > 0 }
    }
}
