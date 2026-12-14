package com.muteify.app.core.common

private val TITLE_EXTRAS = Regex("""\s*[(\[](?:part\.|feat\.?|ft\.?|with|com|ao vivo|live|remaster)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val TITLE_SUFFIX = Regex("""\s+-\s+(?:ao vivo|live|remaster).*$""", RegexOption.IGNORE_CASE)
private val ARTIST_SEPARATORS = Regex(""",|&| feat\.? | ft\.? """, RegexOption.IGNORE_CASE)

/** "Samurai (part. Stevie Wonder)" and "Um Amor Puro - Ao Vivo" become the plain song name. */
fun cleanTitle(title: String): String =
    title.replace(TITLE_EXTRAS, "").replace(TITLE_SUFFIX, "").trim().ifEmpty { title }

/** First name of "A, B & C" or "A feat. B"; duos such as "Jorge e Mateus" stay whole. */
fun firstArtist(artist: String): String =
    artist.split(ARTIST_SEPARATORS).first().trim().ifEmpty { artist }

/** The song's name alone, for telling apart versions of one song: "Halo (Ao Vivo)" is "halo". */
fun titleKey(title: String): String = textKey(cleanTitle(title))

/**
 * The same song whatever its source or version: "Halo (Ao Vivo)" by "Beyoncé, X" and "halo"
 * by "Beyonce" give one key. Used wherever songs are deduplicated.
 */
fun songKey(title: String, artist: String): String = titleKey(title) + "|" + textKey(firstArtist(artist))
