package com.anisequel.poster

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioNode
import com.anisequel.domain.poster.PosterCustomText
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the whole matrix to PNGs for a human to look at.
 *
 * Not an assertion: the geometry is pinned by the other tests, and this one exists
 * because "the numbers are right" and "the poster looks designed" are different
 * claims. It writes to [OUTPUT] so the files can be opened after a test run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PosterShowcaseTest {

    private val output = File("build/poster-showcase")

    private val titles = listOf(
        MediaNode(
            id = 1,
            type = "ANIME",
            title = MediaTitle(romaji = "Kono Subarashii Sekai ni Shukufuku wo!", english = "KONOSUBA"),
            format = "TV",
            status = "FINISHED",
            episodes = 10,
            averageScore = 82,
            genres = listOf("Adventure", "Comedy", "Fantasy"),
            description = "After a shut-in life ends in embarrassment, Kazuma wakes in an afterlife goddess's throne room, is granted one wish, and chooses Aqua. The pair descend on a beginner town with no money, no plan, and a talent for turning every quest into a disaster.",
            season = "WINTER",
            seasonYear = 2016,
            countryOfOrigin = "JP",
            studios = StudioConnection(nodes = listOf(StudioNode(name = "Studio Deen")))
        ),
        MediaNode(
            id = 2,
            type = "MANGA",
            title = MediaTitle(romaji = "Yotsuba to!", english = null),
            format = "MANGA",
            status = "RELEASING",
            chapters = 115,
            volumes = 15,
            description = "Yotsuba Koiwai is five years old, fearless, and brand new to the neighbourhood. Every ordinary day - a thunderstorm, a first trip to buy ice cream, an afternoon with a strange new neighbour - becomes an expedition worth reporting in full.",
            averageScore = 92,
            genres = listOf("Comedy", "Slice of Life", "Iyashikei")
        ),
        MediaNode(
            id = 3,
            type = "ANIME",
            title = MediaTitle(romaji = "Sousou no Frieren", english = "Frieren: Beyond Journey's End"),
            format = "TV",
            status = "FINISHED",
            episodes = 28,
            averageScore = 94,
            genres = listOf("Adventure", "Drama", "Fantasy", "Slice of Life", "Award Winning"),
            description = "Frieren, once part of the hero Himmel's party, outlived the man she meant to know better. A century later she sets out on the road again, collecting the years she slept through and the spells she never stopped to learn.",
            season = "FALL",
            seasonYear = 2023,
            studios = StudioConnection(nodes = listOf(StudioNode(name = "Madhouse")))
        )
    )

    @Test
    fun showcase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        output.mkdirs()
        val edits = PosterMediaEdits(
            customTexts = listOf(
                PosterCustomText(id = "a", text = "Watched with the family, twice.", visible = true),
                PosterCustomText(id = "b", text = "Adapted from the light novel of the same name.", visible = true)
            )
        )
        var index = 0
        PosterLayout.entries.forEach { layout ->
            PosterTheme.entries.forEach { theme ->
                val media = titles[index % titles.size]
                val design = PosterDesign(theme = theme, layout = layout)
                val content = resolvePosterContent(media, edits)
                val plan = PosterPlanner(PosterComposition(content, design, edits.customTexts)).plan()
                val bitmap = render(plan, design.outputSize().width, design.outputSize().height)
                val file = File(output, "${layout.name.lowercase()}-${theme.name.lowercase()}.png")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
                // A small preview at the size the dialog shows it, which is the one
                // that has to be legible on a phone.
                val small = render(plan, 540, (540 * plan.size.height / plan.size.width).toInt())
                File(output, "${layout.name.lowercase()}-${theme.name.lowercase()}-sm.png").outputStream()
                    .use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
                // The harness exists to be looked at, but it also has to prove the
                // renderer wrote pixels: under Robolectric's legacy graphics mode
                // a Compose canvas silently produced all-black bitmaps, and a
                // showcase of black rectangles "passed" while showing nothing.
                assertDrawn(bitmap, "$layout/$theme")
                assertDrawn(small, "$layout/$theme preview")
                index++
            }
        }
        println("showcase written to ${output.absolutePath}")
    }

    private fun assertDrawn(bitmap: Bitmap, name: String) {
        org.junit.Assert.assertTrue("$name: empty bitmap", bitmap.width > 0 && bitmap.height > 0)
        // Scale the stride to the bitmap: a fixed 37px stride sampled only ~270
        // points on the 540px preview, where a mostly flat paper poster could
        // show 8 distinct colours despite the image containing hundreds. A
        // harmless letter-spacing change then tripped the blank-canvas guard.
        val step = maxOf(1, minOf(bitmap.width, bitmap.height) / 32)
        val colours = HashSet<Int>()
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                colours += bitmap.getPixel(x, y)
                x += step
            }
            y += step
        }
        org.junit.Assert.assertTrue(
            "$name: only ${colours.size} sampled colour(s) - the canvas wrote nothing",
            colours.size > 8
        )
        org.junit.Assert.assertFalse(
            "$name: pixels are transparent black",
            colours.size == 1 && colours.single() == 0
        )
    }

    private fun render(
        plan: com.anisequel.ui.poster.render.PosterPlan,
        width: Int,
        height: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = ComposeCanvas(bitmap.asImageBitmap())
        CanvasDrawScope().draw(
            Density(1f, 1f),
            LayoutDirection.Ltr,
            canvas,
            Size(width.toFloat(), height.toFloat())
        ) {
            drawPoster(plan)
        }
        return bitmap
    }
}
