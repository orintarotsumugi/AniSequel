package com.anisequel

import com.anisequel.domain.usecase.MediaAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What may be attached to a comment, and what it turns into.
 *
 * The upload is a round trip to a third party, so a wrong decision here costs the
 * reader a spinner and then a sentence they cannot act on. The limits are the
 * host's published ones, and the type rules exist because a comment is read by
 * other people on other devices.
 */
class MediaAttachmentTest {

    @Test
    fun `the image types every reader can open are accepted`() {
        listOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif", "image/bmp")
            .forEach { type ->
                assertEquals(
                    "an $type image at a normal size must be accepted",
                    MediaAttachment.Verdict.Accept,
                    MediaAttachment.verdictFor(type, 1_000_000L)
                )
            }
    }

    @Test
    fun `a video, a document and an unknown type are refused`() {
        listOf("video/mp4", "application/pdf", "application/octet-stream", "", null)
            .forEach { type ->
                assertEquals(
                    MediaAttachment.Verdict.UnsupportedType,
                    MediaAttachment.verdictFor(type, 1_000L)
                )
            }
    }

    @Test
    fun `the gif ceiling is lower than the file ceiling`() {
        // The host's own rule, quoted in the client's documentation: an animation
        // over 20 MB is refused there, so refusing it here turns a rejection into a
        // sentence about the reader's file before ten seconds of upload.
        assertEquals(
            MediaAttachment.Verdict.Accept,
            MediaAttachment.verdictFor("image/gif", MediaAttachment.MAX_GIF_BYTES)
        )
        assertEquals(
            MediaAttachment.Verdict.TooLarge,
            MediaAttachment.verdictFor("image/gif", MediaAttachment.MAX_GIF_BYTES + 1)
        )
        assertEquals(
            MediaAttachment.Verdict.Accept,
            MediaAttachment.verdictFor("image/png", MediaAttachment.MAX_FILE_BYTES)
        )
        assertTrue(MediaAttachment.MAX_GIF_BYTES < MediaAttachment.MAX_FILE_BYTES)
    }

    @Test
    fun `a phone photo is accepted because it is converted before it leaves`() {
        // HEIC/HEIF are deliberately not in SUPPORTED_TYPES - no browser renders
        // them - but that set was checked *before* the recode branch, which made
        // the conversion unreachable and refused the one format an Android camera
        // writes with "only images can be attached".
        assertEquals(
            MediaAttachment.Verdict.Accept,
            MediaAttachment.verdictFor("image/heif", 5_000_000L)
        )
        assertEquals(
            MediaAttachment.Verdict.Accept,
            MediaAttachment.verdictFor("image/heic", MediaAttachment.MAX_FILE_BYTES)
        )
        assertEquals(
            MediaAttachment.Verdict.TooLarge,
            MediaAttachment.verdictFor("image/heic", MediaAttachment.MAX_FILE_BYTES + 1)
        )
    }

    @Test
    fun `an empty file is its own answer`() {
        assertEquals(MediaAttachment.Verdict.Empty, MediaAttachment.verdictFor("image/png", 0L))
        assertEquals(MediaAttachment.Verdict.Empty, MediaAttachment.verdictFor("image/png", -1L))
    }

    @Test
    fun `the reason lines are only written for refusals`() {
        assertEquals("", MediaAttachment.reasonFor(MediaAttachment.Verdict.Accept))
        assertNotNull(MediaAttachment.reasonFor(MediaAttachment.Verdict.TooLarge))
        assertTrue(MediaAttachment.reasonFor(MediaAttachment.Verdict.UnsupportedType).isNotEmpty())
    }

    @Test
    fun `magic numbers beat whatever the provider claimed the type was`() {
        // A cloud document reports `application/octet-stream` for a JPEG; a gallery
        // labels a PNG `.jpg`. The bytes are the only witness that matters, because
        // the URL that goes into the comment is served by extension.
        assertTrue(MediaAttachment.sniffMimeType(jpeg()) == "image/jpeg")
        assertTrue(MediaAttachment.sniffMimeType(png()) == "image/png")
        assertEquals(
            "an APNG shares the PNG signature; only the acTL chunk tells it apart",
            "image/apng",
            MediaAttachment.sniffMimeType(apng())
        )
        assertTrue(MediaAttachment.sniffMimeType(gif()) == "image/gif")
        assertTrue(MediaAttachment.sniffMimeType(webp()) == "image/webp")
        assertTrue(MediaAttachment.sniffMimeType(avif()) == "image/avif")
        assertTrue(MediaAttachment.sniffMimeType(heic()) == "image/heif")
        assertNull("a text file is not an image", MediaAttachment.sniffMimeType("hello, world".toByteArray()))
    }

    @Test
    fun `each image signature is sniffed at its own length`() {
        assertEquals(
            "a short JPEG is still a JPEG",
            "image/jpeg",
            MediaAttachment.sniffMimeType(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        )
        assertEquals(
            "the eight-byte PNG signature is enough to identify it",
            "image/png",
            MediaAttachment.sniffMimeType(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            )
        )
        assertEquals(
            "a six-byte GIF header is still a GIF",
            "image/gif",
            MediaAttachment.sniffMimeType("GIF89a".toByteArray())
        )
        assertEquals(
            "a RIFF WEBP header is twelve bytes and must not need more",
            "image/webp",
            MediaAttachment.sniffMimeType("RIFF".toByteArray() + ByteArray(4) + "WEBP".toByteArray())
        )
    }

    @Test
    fun `heif brands include hevx and heif`() {
        listOf("hevx", "heif").forEach { brand ->
            assertEquals(
                "a $brand ftyp box is HEIF even though the brand table used to miss it",
                "image/heif",
                MediaAttachment.sniffMimeType(ByteArray(4) + "ftyp$brand".toByteArray() + ByteArray(4))
            )
        }
    }

    @Test
    fun `a declared type is trusted for handled images including phone formats`() {
        listOf("image/png", "image/gif", "image/webp", "image/heic", "image/heif")
            .forEach { assertTrue(it, MediaAttachment.trustsDeclaredType(it)) }
        listOf("image/svg+xml", "video/mp4", "application/octet-stream", "", null)
            .forEach { assertFalse(it.orEmpty(), MediaAttachment.trustsDeclaredType(it)) }
    }

    @Test
    fun `only the phone formats need re-encoding`() {
        assertTrue(MediaAttachment.needsRecode("image/heic"))
        assertTrue(MediaAttachment.needsRecode("image/heif"))
        assertFalse("a GIF must never be re-encoded - it would lose its animation", MediaAttachment.needsRecode("image/gif"))
        assertFalse(MediaAttachment.needsRecode("image/jpeg"))
        assertFalse(MediaAttachment.needsRecode(null))
    }

    @Test
    fun `an embed carries the width the reader chose, and nothing else`() {
        // Original has no width, so it uses Dantotsu's markdown image spelling.
        assertEquals("![image](https://x/a.gif)", MediaAttachment.embedMarkdown("https://x/a.gif"))
        // A chosen width has to use AniList's img<width> tag: markdown has no width.
        assertEquals("img220(https://x/a.gif)", MediaAttachment.embedMarkdown("https://x/a.gif", "220"))
        assertEquals("img100%(https://x/a.gif)", MediaAttachment.embedMarkdown("https://x/a.gif", "100%"))
        // A width the parser would not read back is dropped rather than written:
        // `imgwibble(url)` is not an image, it is a line of text in somebody's
        // comment, and the author sees it only after posting.
        assertEquals("![image](https://x/a.gif)", MediaAttachment.embedMarkdown("https://x/a.gif", "wibble"))
        assertEquals("![image](https://x/a.gif)", MediaAttachment.embedMarkdown("https://x/a.gif", "-20"))
    }

    @Test
    fun `a picked GIF uses Dantotsu's gif label when it is unsized`() {
        assertEquals(
            "![gif](https://x/a.gif)",
            MediaAttachment.embedMarkdown("https://x/a.gif", alt = "gif")
        )
        assertEquals(
            "~~~\n![gif](https://x/a.gif)\n~~~",
            MediaAttachment.embedMarkdown(
                "https://x/a.gif",
                framing = MediaAttachment.EmbedFraming.Centred,
                alt = "gif"
            )
        )
        // The gif label travels only on the markdown form; a sized embed keeps the
        // site's tag, which has no alt slot.
        assertEquals(
            "img220(https://x/a.gif)",
            MediaAttachment.embedMarkdown("https://x/a.gif", "220", alt = "gif")
        )
    }

    /**
     * The three framings the GIF pane offers, as markup the parser reads back.
     *
     * A width the parser would not recognise is dropped rather than written, and
     * the same rule applies here: an unrecognised framing falls back to the bare
     * embed, because a comment is public the moment it is posted and a line of
     * literal `~~~` in front of everybody cannot be unposted.
     */
    @Test
    fun `an embed can go in centred or behind a spoiler`() {
        assertEquals(
            "img220(https://x/a.gif)",
            MediaAttachment.embedMarkdown(
                "https://x/a.gif", "220", MediaAttachment.EmbedFraming.Plain
            )
        )
        assertEquals(
            "~~~\nimg220(https://x/a.gif)\n~~~",
            MediaAttachment.embedMarkdown(
                "https://x/a.gif", "220", MediaAttachment.EmbedFraming.Centred
            )
        )
        assertEquals(
            "the block spoiler is matched whole-line, so it stays on one line",
            "~!![image](https://x/a.gif)!~",
            MediaAttachment.embedMarkdown(
                "https://x/a.gif", null, MediaAttachment.EmbedFraming.Spoiler
            )
        )
    }

    @Test
    fun `the stored name keeps an extension that matches the bytes`() {
        assertEquals("Screenshot.png", MediaAttachment.storageFileName("image/png", "Screenshot"))
        // The picker's name lies; the mime type the sniffer agreed with does not.
        assertEquals("photo.jpg", MediaAttachment.storageFileName("image/jpeg", "photo.png"))
        assertEquals("attachment.gif", MediaAttachment.storageFileName("image/gif", null))
        // A name is sent as a multipart part name: path separators and quotes would
        // change what the host stores, and the app has no reason to let a filename
        // decide anything.
        assertEquals(
            "etc-pass-wd.jpg",
            MediaAttachment.storageFileName("image/jpeg", "../../etc/pass wd.mp4")
        )
    }

    @Test
    fun `an unsized embed uses Dantotsu's markdown image spelling`() {
        assertEquals(
            "![image](https://files.catbox.moe/9k2p1f.gif)",
            MediaAttachment.embedMarkdown("https://files.catbox.moe/9k2p1f.gif")
        )
    }

    private fun jpeg(): ByteArray = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(9)
    private fun png(): ByteArray =
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(4)

    /**
     * PNG signature, then an `acTL` chunk of length 8 (two big-endian ints),
     * then its 4-byte CRC. The sniff must see the animation control chunk and
     * route the file through the APNG branch instead of treating it as a still.
     */
    private fun apng(): ByteArray =
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
            byteArrayOf(0, 0, 0, 8) +
            "acTL".toByteArray() +
            ByteArray(8) +
            ByteArray(4)
    private fun gif(): ByteArray = "GIF89a".toByteArray() + ByteArray(6)
    private fun webp(): ByteArray = "RIFF".toByteArray() + ByteArray(4) + "WEBPVP8 ".toByteArray()
    private fun avif(): ByteArray = ByteArray(4) + "ftypavif".toByteArray() + ByteArray(4)
    private fun heic(): ByteArray = ByteArray(4) + "ftypheic".toByteArray() + ByteArray(4)
}
