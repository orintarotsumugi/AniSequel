package com.anisequel

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import com.anisequel.ui.components.ProfileArtworkMemory
import java.io.File
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The profile avatar and banner's stability across tab switches and list recycling.
 *
 * ## Why the cache is tested directly and the wiring by source scan
 *
 * The bug is a composition-lifecycle one: the profile header is the first item
 * of a lazy list inside a tab `AnimatedContent`, so switching tabs or scrolling
 * the header away disposes it. Re-entering used to start Coil at its empty state
 * and fade the artwork in over 180ms with the global crossfade, which reads as
 * the avatar and banner loading again on every visit. The painter cache is pure
 * bookkeeping and can be pinned directly; whether the header, the backdrop and
 * the navigation avatar actually pass the cached painter and disable the
 * crossfade can only be seen by scanning their source.
 *
 * The Dantotsu attribution is checked on the raw file text because comments are
 * stripped from the wiring scans, and the attribution lives in the file header.
 */
class ProfileArtworkStabilityTest {

    private class FakePainter : Painter() {
        override val intrinsicSize: Size = Size(1f, 1f)
        override fun DrawScope.onDraw() = Unit
    }

    @Before
    fun setUp() {
        ProfileArtworkMemory.clear()
    }

    @After
    fun tearDown() {
        ProfileArtworkMemory.clear()
    }

    @Test
    fun `the remembered painter is returned for the same key`() {
        val painter = FakePainter()
        ProfileArtworkMemory.remember("profile-avatar:a", painter)

        assertSame(painter, ProfileArtworkMemory.painter("profile-avatar:a"))
        assertNull(ProfileArtworkMemory.painter("profile-banner:a"))
    }

    @Test
    fun `the cache is bounded and evicts the least recently used entry`() {
        val painters = (0..ProfileArtworkMemory.MAX_ENTRIES).map { index ->
            FakePainter().also {
                ProfileArtworkMemory.remember("key-$index", it)
            }
        }

        assertNull(
            "the oldest entry must be evicted so a process cannot pin every profile visited",
            ProfileArtworkMemory.painter("key-0")
        )
        assertSame(painters.last(), ProfileArtworkMemory.painter("key-${ProfileArtworkMemory.MAX_ENTRIES}"))
    }

    @Test
    fun `the header passes the remembered painters and disables the crossfade`() {
        val code = source("app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt")

        assertTrue(
            "the header avatar does not seed its placeholder from the painter cache",
            code.contains("ProfileArtworkMemory::painter") &&
                code.contains("placeholder = cachedAvatar")
        )
        assertTrue(
            "the header avatar does not record its successful painter",
            code.contains("ProfileArtworkMemory.remember(key, success.painter)")
        )
        assertTrue(
            "the banner does not seed itself with the remembered painter",
            code.contains("placeholder = cachedBanner") &&
                code.contains("ProfileArtworkMemory.remember(key, painter)")
        )
        assertTrue(
            "profile requests still fade on every re-entry through the global crossfade",
            Regex("""\.crossfade\(false\)""").findAll(code).count() >= 2
        )
        assertTrue(
            "a banner-less profile must fall back to the avatar as Dantotsu does",
            code.contains("val artwork = banner ?: avatar") &&
                code.contains("val avatarFallback = banner == null && artwork != null")
        )
    }

    @Test
    fun `the backdrop accepts a placeholder and an initial measured size`() {
        val code = source("app/src/main/java/com/anisequel/ui/components/PannableBackdrop.kt")

        assertTrue(
            "the backdrop cannot draw cached artwork until the request lands",
            code.contains("placeholder: Painter? = null") &&
                code.contains("placeholder = placeholder")
        )
        assertTrue(
            "a remembered banner size must initialize the first frame's transform",
            code.contains("initialImageSize: Size = Size.Zero") &&
                code.contains("mutableStateOf(initialImageSize)")
        )
        assertTrue(
            "the profile header cannot record the painter that succeeded",
            code.contains("onImageLoaded: ((Painter) -> Unit)? = null") &&
                code.contains("onImageLoaded?.invoke(state.painter)")
        )
    }

    @Test
    fun `the navigation avatar shares the stable request and painter behavior`() {
        val code = source("app/src/main/java/com/anisequel/ui/components/ProfileAvatarButton.kt")

        assertTrue(
            "the navigation avatar still passes a bare URL and fades on every recomposition",
            code.contains("profile-nav-avatar:") &&
                code.contains(".crossfade(false)") &&
                code.contains("ProfileArtworkMemory.painter(memoryKey)") &&
                code.contains("ProfileArtworkMemory.remember(memoryKey, success.painter)")
        )
    }

    @Test
    fun `the Dantotsu adaptation is attributed in the files and notices`() {
        val header = raw("app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt")
        val cache = raw("app/src/main/java/com/anisequel/ui/components/ProfileArtworkMemory.kt")
        val avatar = raw("app/src/main/java/com/anisequel/ui/components/ProfileAvatarButton.kt")
        val notices = raw("THIRD_PARTY_NOTICES.md")

        listOf(header, cache, avatar).forEach { text ->
            assertTrue(
                "an adapted file is missing the Dantotsu URL/author/licence header",
                text.contains("https://github.com/itsmechinmoy/Dantotsu") &&
                    text.contains("Unabandon Public License (UPL)") &&
                    text.contains("THIRD_PARTY_NOTICES.md")
            )
        }
        assertTrue(
            "the notices must name the upstream profile banner/avatar functions",
            notices.contains("profile/ProfileActivity.kt") &&
                notices.contains("ImageUtils.kt") &&
                notices.contains("ui/components/Components.kt") &&
                notices.contains("ProfileHeaderCard.kt") &&
                notices.contains("ProfileArtworkMemory.kt") &&
                notices.contains("ProfileAvatarButton.kt")
        )
    }

    private fun raw(path: String): String = File(findProjectRoot(), path).readText()

    private fun source(path: String): String = raw(path)
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
