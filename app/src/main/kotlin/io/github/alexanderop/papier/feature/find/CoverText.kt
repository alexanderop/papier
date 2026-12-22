package io.github.alexanderop.papier.feature.find

/** A line of text on a photo, with how tall its letters are. */
data class PhotoLine(val text: String, val height: Int, val top: Int)

/**
 * The words to search for from a photo of a front cover: the largest lettering, which is the title and the author.
 * Praise, "New York Times Bestseller" and the publisher are small, and go.
 */
fun coverQuery(lines: List<PhotoLine>): String {
    val readable = lines.map { it.copy(text = it.text.replace(Regex("[^\\p{L}\\p{N}' -]"), " ").replace(Regex("\\s+"), " ").trim()) }
        .filter { line -> line.text.count(Char::isLetter) >= 2 && !BLURB.containsMatchIn(line.text) }
    val tallest = readable.maxOfOrNull { it.height } ?: return ""
    return readable.filter { it.height >= tallest * SMALLEST_SHARE }
        .sortedByDescending { it.height }.take(MAX_LINES).sortedBy { it.top }
        .joinToString(" ") { it.text }.split(' ').take(MAX_WORDS).joinToString(" ").take(MAX_QUERY)
}

private const val SMALLEST_SHARE = 0.38
private const val MAX_LINES = 5
private const val MAX_WORDS = 10
private val BLURB = Regex("bestsell|spiegel|million|copies|author of|winner|\\bprize\\b|now a|netflix|\\broman\\b|\\ba novel\\b", RegexOption.IGNORE_CASE)

/**
 * The text of a photographed page as one passage: a line break in a book is not a new line, and a word split at the end
 * of a line is one word again.
 */
fun quoteText(lines: List<PhotoLine>): String {
    val text = StringBuilder()
    for (line in lines.map { it.text.trim() }.filter { it.isNotEmpty() }) {
        val split = text.length > 1 && text.last() in "-­‐" && text[text.length - 2].isLetter() && line.first().isLowerCase()
        if (split) text.setLength(text.length - 1) else if (text.isNotEmpty()) text.append(' ')
        text.append(line)
    }
    return text.toString()
}
