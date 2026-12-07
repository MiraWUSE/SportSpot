package com.mirawuse.sportspot.domain.model.spot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SpotPhotoTest {
    private val sourceUrl = "https://commons.wikimedia.org/wiki/File:Court.jpg"
    private val thumbnailPath = "/wikipedia/commons/thumb/a/ab/Court.jpg/250px-Court.jpg"
    private val uploadUrl = "https://upload.wikimedia.org$thumbnailPath"

    @Test
    fun acceptsBothWikimediaThumbnailHostsWithMatchingLicenseLinks() {
        val attributed = photo()
        val shareAlike =
            photo(
                url = "https://thumb.wikimedia.org$thumbnailPath",
                license = "CC BY-SA 4.0",
                licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            )
        assertEquals(sourceUrl, attributed.sourceUrl)
        assertEquals("Fixture author", shareAlike.author)
        assertEquals("CC BY-SA 4.0", shareAlike.license)
    }

    @Test
    fun rejectsInvalidThumbnailOrSourceLinks() {
        val invalidUrls =
            listOf(
                "http://upload.wikimedia.org$thumbnailPath",
                "https://example.test$thumbnailPath",
                "https://upload.wikimedia.org/wikipedia/commons/thumb/",
                "https://upload.wikimedia.org/wikipedia/commons/thumb/a/../Court.jpg",
                "$uploadUrl?size=250",
                "$uploadUrl#preview",
                "$uploadUrl ",
                "$uploadUrl%xy",
            )
        for (url in invalidUrls) {
            assertThrows(IllegalArgumentException::class.java) { photo(url = url) }
        }
        assertThrows(IllegalArgumentException::class.java) { photo(source = "https://commons.wikimedia.org/wiki/Court") }
    }

    @Test
    fun rejectsMissingOrMisleadingAttribution() {
        for (author in listOf(" ", "<b>Author</b>", "https://example.test", "Line\nBreak", "a".repeat(301))) {
            assertThrows(IllegalArgumentException::class.java) { photo(author = author) }
        }
        assertThrows(IllegalArgumentException::class.java) { photo(license = "Unknown") }
        assertThrows(IllegalArgumentException::class.java) {
            photo(licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/")
        }
    }

    private fun photo(
        url: String = uploadUrl,
        source: String = sourceUrl,
        author: String = "Fixture author",
        license: String = "CC BY 4.0",
        licenseUrl: String = "https://creativecommons.org/licenses/by/4.0/",
    ) = SpotPhoto(url, source, author, license, licenseUrl)
}
