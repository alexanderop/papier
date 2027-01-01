package io.github.alexanderop.papier.feature.find

import io.github.alexanderop.papier.core.BookKind
import io.github.alexanderop.papier.core.subjectKind
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.MAX_TITLE
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.isbn13

// DNB's Dublin Core record for a series volume can contain only "1" as its title.
// MARC 21 keeps the series title, part number and part name together in field 245.
private val FIELD = Regex("""<datafield tag="(\d+)"([^>]*)>(.*?)</datafield>""", RegexOption.DOT_MATCHES_ALL)
private val SUBFIELD = Regex("""<subfield code="(.)">([^<]*)</subfield>""")
private val PAGES = Regex("""\[?(\d+)]?\s*(?:ungez(?:ä|a\u0308)hlte\s+)?(?:S\.|Seiten)""")

private data class Field(val tag: String, val attributes: String, val parts: List<Pair<String, String>>) {
    fun first(code: String) = parts.firstOrNull { it.first == code }?.second
}

private fun pages(extent: String?): Int? {
    var total = 0
    for (match in PAGES.findAll(extent.orEmpty())) {
        val count = sensibleLength(match.groupValues[1].toIntOrNull()) ?: return null
        total = sensibleLength(total + count) ?: return null
    }
    return sensibleLength(total)
}

private fun unescaped(text: String): String =
    text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        // The catalogue marks the part of a title that does not sort ("\u0098Der\u009C Prozess").
        .filterNot { it == '\u0098' || it == '\u009c' }

fun dnbAnswer(status: Int, body: String?, isbn: String): LookupAnswer {
    if (status == 0) return LookupAnswer.Offline
    if (status != 200 || body == null || "searchRetrieveResponse" !in body) return LookupAnswer.Failed
    val record = body.substringAfter("<recordData>", "").substringBefore("</recordData>")
    if (record.isEmpty()) return LookupAnswer.Unknown
    return marcBook(marcFields(record), isbn)
}

private fun marcFields(record: String): List<Field> =
    FIELD.findAll(record).map { field ->
        val parts = SUBFIELD.findAll(field.groupValues[3]).map { part ->
            part.groupValues[1] to unescaped(part.groupValues[2]).trim()
        }.filter { it.second.isNotEmpty() }.toList()
        Field(field.groupValues[1], field.groupValues[2], parts)
    }.toList()

private fun marcBook(fields: List<Field>, isbn: String): LookupAnswer {
    val heading = fields.firstOrNull { it.tag == "245" } ?: return LookupAnswer.Unknown
    val bookTitle = clean(volumeTitle(heading, fields), MAX_TITLE).ifEmpty { return LookupAnswer.Unknown }
    val publication = fields.firstOrNull { it.tag == "264" && "ind2=\"1\"" in it.attributes }
        ?: fields.firstOrNull { it.tag == "260" }
    val extent = fields.firstOrNull { it.tag == "300" }?.first("a")
    val length = pages(extent)
    // Keep the main creator (often an artist for manga) and additional authors, excluding translators.
    val authors = fields.filter { it.tag == "100" || it.tag == "700" && ("4" to "aut") in it.parts }
        .mapNotNull { it.first("a") }.map(::name).distinct()
        .ifEmpty { mangaCredits(heading.first("c")) }
    val genre = subjectKind(fields.filter { it.tag == "655" }.mapNotNull { it.first("a") })
    val graphic = genre == BookKind.COMIC || fields.any { it.tag == "082" && it.first("a") == "741.5" }
    val japanese = fields.any { it.tag == "041" && (it.first("h") == "jpn" || it.first("a") == "jpn") }
    val kind = when {
        genre == BookKind.MANGA || graphic && japanese -> BookKind.MANGA
        graphic -> BookKind.COMIC
        else -> null
    }
    return LookupAnswer.Found(
        Candidate(
            title = bookTitle,
            kind = kind,
            authors = authors,
            edition = Edition(
                isbn = isbn,
                length = length,
                rough = extent?.startsWith("circa ") == true && length != null,
                publisher = publication?.first("b"),
                published = publication?.first("c"),
                language = fields.firstOrNull { it.tag == "041" }?.first("a"),
                cover = if (isbn.startsWith("9783")) "https://portal.dnb.de/opac/mvb/cover?isbn=$isbn" else coverByIsbn(isbn),
            ),
        ),
    )
}

private fun name(plain: String): String =
    if (", " in plain) "${plain.substringAfter(", ")} ${plain.substringBefore(", ")}" else plain

private fun volumeTitle(heading: Field, fields: List<Field>): String {
    val title = heading.parts.mapNotNull { (code, text) ->
        when (code) {
            "a", "p" -> text
            "n" -> text.substringBefore(" / ").removeSuffix(".")
            else -> null
        }
    }.joinToString(" ")
    // Some comics file the individual story under 245 and the numbered series under 490.
    if (title.isEmpty() || heading.first("n") != null || fields.none { it.tag == "082" && it.first("a") == "741.5" }) return title
    val series = fields.firstOrNull { it.tag == "490" && it.first("v") != null } ?: return title
    val name = series.first("a") ?: return title
    if (title.startsWith(name, ignoreCase = true)) return title
    return "$name ${series.first("v")}: $title"
}

// Older records sometimes credit both creators only in the responsibility statement.
private val CREDITS = Regex("""Text ([^.]+)\. Zeichn\. ([^.]+)\.?""")

private fun mangaCredits(text: String?): List<String> =
    CREDITS.matchEntire(text.orEmpty())?.groupValues?.drop(1).orEmpty()

/** Only follow the catalogue's parent identifier, never a URL from a record. */
private val PARENT_ID = Regex("""\(DE-101\)([0-9]{7,10}[0-9X])""")

fun seriesParent(body: String?): String? {
    val record = body?.substringAfter("<recordData>", "")?.substringBefore("</recordData>") ?: return null
    return marcFields(record).filter { it.tag == "773" || it.tag == "800" || it.tag == "830" }
        .firstNotNullOfOrNull { field -> field.first("w")?.let { PARENT_ID.matchEntire(it)?.groupValues?.get(1) } }
}

fun seriesRecords(body: String?, parent: String, isbn: String): List<Candidate> {
    val books = body.orEmpty().split("<recordData>").drop(1).mapNotNull { part ->
        if ("</recordData>" !in part) return@mapNotNull null
        val record = part.substringBefore("</recordData>")
        val fields = marcFields(record)
        if (fields.none { it.tag in setOf("773", "800", "830") && it.first("w") == "(DE-101)$parent" }) return@mapNotNull null
        val code = fields.filter { it.tag == "020" }.firstNotNullOfOrNull { it.first("a")?.let(::isbn13) } ?: return@mapNotNull null
        (marcBook(fields, code) as? LookupAnswer.Found)?.book
    }.distinctBy { it.edition.isbn }
    val seed = books.firstOrNull { it.edition.isbn == isbn } ?: return emptyList()
    return books.filter { it.edition.language == seed.edition.language && it.edition.publisher == seed.edition.publisher }
}
