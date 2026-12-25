package io.github.alexanderop.papier.feature.find

import io.github.alexanderop.papier.core.Edition

/** Exact print editions missing from both catalogues, verified against the publisher rather than another edition. */
private val publisherEditions = listOf(
    // https://www.panmacmillan.com/authors/matt-abrahams/think-faster-talk-smarter/9781037420894
    Candidate(
        title = "Think Faster, Talk Smarter",
        authors = listOf("Matt Abrahams"),
        edition = Edition(
            isbn = "9781037420894",
            length = 288,
            publisher = "Macmillan Business",
            published = "2026-11-05",
            language = "eng",
            cover = "https://ik.imagekit.io/panmac/tr:f-auto,di-placeholder_portrait_aMjPtD9YZ.jpg,w-640/edition/9781037420894.jpg",
        ),
    ),
)

fun publisherEdition(isbn: String): Candidate? = publisherEditions.firstOrNull { it.edition.isbn == isbn }
