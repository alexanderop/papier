package io.github.alexanderop.papier.feature.find

import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.MAX_TITLE
import io.github.alexanderop.papier.core.clean

/*
 * The German National Library's catalogue, asked when Open Library does not know an ISBN: every book published in
 * Germany has to be there. It needs no key and its data is free (CC0). The answer is Dublin Core in XML, flat enough
 * for a few patterns.
 */

private val TAG = Regex("<dc:(\\w+)[^>]*>([^<]*)</dc:\\1>")
private val ROLE = Regex("\\s*\\[([^\\]]*)]")
private val PAGES = Regex("(\\d+)\\s*(S\\.|Seiten)")

private fun unescaped(text: String): String =
    text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        // The catalogue marks the part of a title that does not sort ("\u0098Der\u009C Prozess").
        .filterNot { it == '\u0098' || it == '\u009c' }

fun dnbAnswer(status: Int, body: String?, isbn: String): LookupAnswer {
    if (status == 0) return LookupAnswer.Offline
    if (status != 200 || body == null || "searchRetrieveResponse" !in body) return LookupAnswer.Failed
    val record = body.substringAfter("<recordData>", "").substringBefore("</recordData>")
    if (record.isEmpty()) return LookupAnswer.Unknown
    val fields = TAG.findAll(record).groupBy({ it.groupValues[1] }, { unescaped(it.groupValues[2]).trim() })
    val title = title(fields["title"]?.firstOrNull().orEmpty()).ifEmpty { return LookupAnswer.Unknown }
    val creators = fields["creator"].orEmpty()
    // Translators and illustrators are creators too. A record that names no author keeps the first name it has.
    val authors = creators.filter { "Verfasser" in it }.ifEmpty { creators.take(1) }.map(::name).filter { it.isNotEmpty() }
    return LookupAnswer.Found(
        Candidate(
            title = title,
            authors = authors.distinct(),
            edition = Edition(
                isbn = isbn,
                length = fields["format"]?.firstNotNullOfOrNull { PAGES.find(it) }?.groupValues?.get(1)?.toIntOrNull().let(::sensibleLength),
                publisher = fields["publisher"]?.firstOrNull()?.substringAfter(" : ")?.ifEmpty { null },
                published = fields["date"]?.firstOrNull()?.ifEmpty { null },
                language = fields["language"]?.firstOrNull()?.ifEmpty { null },
                cover = coverByIsbn(isbn),
            ),
        ),
    )
}

/** "[Herbert] ; Der Wüstenplanet : Roman / Frank Herbert ; aus dem …" is "Der Wüstenplanet". */
private fun title(raw: String): String =
    clean(raw.replace(Regex("^\\[[^\\]]*]\\s*;\\s*"), "").substringBefore(" / ").substringBefore(" : "), MAX_TITLE)

/** "Herbert, Frank [Verfasser]" is "Frank Herbert". */
private fun name(raw: String): String {
    val plain = raw.replace(ROLE, "").trim()
    return if (", " in plain) "${plain.substringAfter(", ")} ${plain.substringBefore(", ")}" else plain
}
