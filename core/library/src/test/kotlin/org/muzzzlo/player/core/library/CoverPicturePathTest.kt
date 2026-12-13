package org.muzzzlo.player.core.library

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.GeneratedCover

/** Which picture a playlist kept from a generated set gets (task 2.9.2). */
class CoverPicturePathTest {
    private val albumCovers = mapOf(7L to "/cache/album-7.jpg")

    private suspend fun pathOf(cover: GeneratedCover) = coverPicturePath(cover) { albumCovers[it] }

    @Test
    fun `an artist photo is the picture`() =
        runBlocking { assertEquals("/files/photo.jpg", pathOf(GeneratedCover.Artist(1, "/files/photo.jpg"))) }

    @Test
    fun `an artist without a photo has no picture`() =
        runBlocking { assertNull(pathOf(GeneratedCover.Artist(1, null))) }

    @Test
    fun `an album cover is the picture`() =
        runBlocking { assertEquals("/cache/album-7.jpg", pathOf(GeneratedCover.Album(7))) }

    @Test
    fun `an album without a cover has no picture`() = runBlocking { assertNull(pathOf(GeneratedCover.Album(8))) }

    @Test
    fun `a gradient has no picture`() = runBlocking { assertNull(pathOf(GeneratedCover.Gradient)) }
}
