package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme player opens in the portrait sheet and rotates only on request.
 *
 * Three separate changes carry that, and losing any one of them makes the player
 * fail in a different way on a phone: without the manifest's `configChanges` the
 * landscape request recreates the Activity and closes the dialog the reader just
 * opened; without the restore the reader's own rotation lock is gone after the
 * dialog closes; without the theatre layout the picture lands in a 16:9 hole
 * inside a portrait sheet, which is what the explicit fullscreen control is for.
 */
class ThemeSongPlayerLandscapeTest {

 @Test
 fun `the activity keeps the player alive across its own rotation`() {
 val manifest = File(root, MANIFEST).readText()
 val activity = manifest.substringAfter("android:name=\".MainActivity\"")
 val declares = activity.substringBefore('>')

 listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize").forEach { change ->
 assertTrue(
 "MainActivity has to handle $change itself, or the request closes the dialog",
 declares.contains("android:configChanges=\"orientation|screenSize|screenLayout|smallestScreenSize\"")
 )
 }
 }

 @Test
 fun `the player starts portrait and rotates only on request`() {
 val dialog = codeOnly(File(root, DIALOG).readText())

 assertTrue("the theatre is the state", dialog.contains("var theater by remember(selection.themeLabel)"))
 assertTrue(
 "opening a video theme stays in the portrait sheet",
 dialog.contains("var theater by remember(selection.themeLabel) { mutableStateOf(false) }")
 )
 assertTrue(
 "the fullscreen control is the one that asks for landscape",
 dialog.contains("ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE")
 )
 assertTrue(
 "an audio-only theme has nothing to widen",
 dialog.contains("if (theater && video != null)")
 )

 val capture = dialog.indexOf("val initialOrientation = remember(activity, selection.themeLabel)")
 val restore = dialog.indexOf("onDispose { activity?.requestedOrientation = initialOrientation }")
 assertTrue("the orientation in force is captured before it is changed", capture in 0 until restore)
 assertTrue("and restored on the way out", restore > 0)
 }

 @Test
 fun `the theatre is a full-screen stage, and back leaves it before the player`() {
 val dialog = codeOnly(File(root, DIALOG).readText())

 assertTrue(
 "the dialog window itself goes immersive",
 dialog.contains("DialogImmersiveEffect(enabled = theater || LocalImmersiveMode.current)")
 )
 assertTrue(
 "the stage gives up its rounded clip only in the theatre",
 dialog.contains(".then(if (fullscreen) Modifier else Modifier.clip(RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)))")
 )
 val dismiss = dialog.substringAfter("onDismissRequest = {").substringBefore("},,")
 assertTrue(
 "back leaves the theatre first, so the fragment stays open",
 dismiss.trimStart().startsWith("if (theater) {") &&
 dismiss.contains("onTheaterChange(false)") &&
 dismiss.indexOf("onTheaterChange(false)") < dismiss.indexOf("onDismiss()")
 )
 }

 @Test
 fun `the controls say which way they go and which track they save`() {
 val dialog = codeOnly(File(root, DIALOG).readText())
 val header = dialog.substringAfter("private fun ThemeSongPlayerHeader(")

 assertTrue("the expand control names what it does", header.contains("\"Play in landscape\""))
 assertTrue("and so does the collapse control", header.contains("\"Exit fullscreen\""))
 assertTrue(
 "each state draws its own picture, not a turned one",
 header.contains("AppVectorIcons.FullscreenCollapse") &&
 header.contains("AppVectorIcons.FullscreenExpand")
 )
 assertTrue(
 "the download saves the track the reader is listening to",
 dialog.contains("val downloadPlan = selection.downloadPlan(useAudio)")
 )
 assertTrue(
 "and it is the platform downloader, into a folder the reader can find",
 dialog.contains("startThemeSongDownload(context, downloadPlan)")
 )
 val downloads = File(root, DOWNLOADS).readText()
 assertTrue(
 "and the helper is the platform downloader, into a folder the reader can find",
 downloads.contains("enqueueThemeSongDownload(context, resolved)")
 )
 }

 @Test
 fun `the collapse glyph points inward, not outward`() {
 val icons = codeOnly(File(root, ICONS).readText())
 val collapse = icons.substringAfter("val FullscreenCollapse: ImageVector by lazy {")
 .substringBefore("}.build()")
 val expand = icons.substringAfter("val FullscreenExpand: ImageVector by lazy {")
 .substringBefore("}.build()")
 val collapseCode = collapse.replace(Regex("\\s+"), " ")
 val collapseName = "name = \"FullscreenCollapse\""

 assertTrue(collapse.contains(collapseName))
 assertTrue(
 "a collapse glyph needs four arrows, two strokes each",
 collapse.split("moveTo(").size - 1 == 8
 )
 assertTrue(
 "and so does the expand glyph it answers",
 expand.split("moveTo(").size - 1 == 8
 )
 assertTrue(
 "the top-left head has to sit at the centre end of the shaft, or the glyph reads as expand",
 collapseCode.contains(
 "moveTo(4f, 4f) lineTo(9.5f, 9.5f) moveTo(9.5f, 9.5f) " +
 "lineTo(5.5f, 9.5f) lineTo(9.5f, 5.5f)"
 )
 )
 assertTrue(
 "the opposite arrow must mirror it, not point back out",
 collapseCode.contains(
 "moveTo(20f, 20f) lineTo(14.5f, 14.5f) moveTo(14.5f, 14.5f) " +
 "lineTo(18.5f, 14.5f) lineTo(14.5f, 18.5f)"
 )
 )
 assertFalse(
 "the outer-corner head is back: that is the expand picture with its brackets swapped",
 collapseCode.contains(
 "moveTo(9.5f, 4f) lineTo(4f, 4f) lineTo(4f, 9.5f)"
 )
 )
 }


 @Test
 fun `the theatre's picture fills the screen and the controls float over it`() {
 val stages = codeOnly(File(root, STAGES).readText())
 val video = stages.substringAfter("internal fun ThemeSongVideoStage(")
 .substringBefore("internal fun ThemeSongAudioStage(")

 assertTrue(
 "the stage has to measure the window it was given, because the sheet's " +
 "transport is placed under the picture rather than at the bottom",
 video.contains("BoxWithConstraints(")
 )
 assertTrue(
 "the theatre gives the picture the whole stage",
 video.contains("if (fullscreen) {") && video.contains("Modifier.fillMaxSize()")
 )
 assertFalse(
 "the old height-capped frame is what made a landscape picture smaller " +
 "than the screen and pushed the transport off the bottom edge",
 video.contains("matchHeightConstraintsFirst = true")
 )
 assertTrue(
 "the transport is an overlay on the picture, not a strip that takes its height",
 video.contains("AnimatedVisibility(") &&
 video.contains("Alignment.BottomCenter")
 )
 assertTrue(
 "the theatre's header rides over the picture instead of sitting above it",
 codeOnly(File(root, DIALOG).readText()).contains(".align(Alignment.TopCenter)")
 )
 }

 @Test
 fun `the theatre's controls hide while it plays and a tap brings them back`() {
 val dialog = codeOnly(File(root, DIALOG).readText())
 val stages = codeOnly(File(root, STAGES).readText())

 assertTrue("the chrome has a visibility", dialog.contains("var chromeVisible by remember"))
 assertTrue(
 "it hides only after the countdown, so a tap cannot make it blink away",
 dialog.contains("delay(THEME_SONG_CHROME_TIMEOUT_MILLIS)") &&
 dialog.contains("chromeVisible = false")
 )
 assertTrue(
 "pausing brings the controls back instead of leaving a picture nobody can restart",
 dialog.contains("if (!playing) chromeVisible = true")
 )
 assertTrue(
 "and a tap on the picture restores them",
 stages.contains("\"Show the controls\"") && stages.contains("onClick = onToggleChrome")
 )
 assertTrue(
 "touching the transport restarts the countdown rather than letting it expire mid-drag",
 stages.contains("onInteraction = onChromeInteraction")
 )
 }

 private fun codeOnly(text: String): String =
 text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

 private val root: File = findProjectRoot()

 private fun findProjectRoot(): File {
 var directory = File("").absoluteFile
 while (!File(directory, "app/src/main/AndroidManifest.xml").isFile) {
 directory = directory.parentFile
 ?: error("Could not find the project root from $directory")
 }
 return directory
 }

 private companion object {
 const val MANIFEST = "app/src/main/AndroidManifest.xml"
 const val DOWNLOADS =
 "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongDownloads.kt"
 const val DIALOG =
 "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlayerDialog.kt"
 const val STAGES =
 "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlaybackStages.kt"
 const val ICONS = "app/src/main/java/com/anisequel/ui/components/icons/AppCustomVectors.kt"
 }
}
