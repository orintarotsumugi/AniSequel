@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.screens.settings

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.CustomLogoShortcut
import com.anisequel.data.repository.CustomLogoStore
import com.anisequel.data.repository.GifLogoNotSupportedException
import com.anisequel.data.repository.LogoShape
import com.anisequel.domain.logo.LogoCropMath
import com.anisequel.ui.components.AppLogo
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AppLogoSettingsPage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var refreshKey by remember { mutableIntStateOf(0) }
    var hasCustom by remember(refreshKey) { mutableStateOf(CustomLogoStore.hasCustomLogo(context)) }
    var customShape by remember(refreshKey) { mutableStateOf(CustomLogoStore.shape(context)) }
    var editorBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    fun show(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            CustomLogoStore.decodePicked(context, uri).fold(
                onSuccess = { bitmap -> editorBitmap = bitmap },
                onFailure = { failure ->
                    show(
                        if (failure is GifLogoNotSupportedException) {
                            "GIFs aren't supported for the logo — pick a still image."
                        } else {
                            "That image couldn't be read. Your logo is unchanged."
                        }
                    )
                }
            )
        }
    }

    Box(modifier = modifier.testTag("app_logo_page")) {
        val editing = editorBitmap
        if (editing == null) {
            LogoLandingColumn(
                hasCustom = hasCustom,
                customShape = customShape,
                refreshKey = refreshKey,
                onPick = {
                    runCatching {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }.onFailure {
                        show("No photo picker is available on this device. Your logo is unchanged.")
                    }
                },
                onReset = {
                    scope.launch {
                        withContext(Dispatchers.IO) { CustomLogoStore.reset(context) }
                        refreshKey++
                        // The pinned home-screen shortcut holds its own copy
                        // of the old picture; reset re-pins the default there
                        // too, or the shortcut keeps showing a logo the app
                        // no longer has. Awaited in this coroutine so two
                        // refreshes cannot race over the launcher shortcut.
                        refreshShortcutWithSavedLogo(context)
                        show("Default logo restored.")
                    }
                },
                onAddShortcut = {
                    scope.launch { addLogoShortcut(context, ::show) }
                }
            )
        } else {
            LogoCropEditor(
                bitmap = editing,
                isSaving = isSaving,
                onCancel = { editorBitmap = null },
                onSave = { scale, tx, ty, containerPx, shape ->
                    isSaving = true
                    scope.launch {
                        val result = CustomLogoStore.save(
                            context = context,
                            source = editing,
                            effectiveScale = scale,
                            tx = tx,
                            ty = ty,
                            containerPx = containerPx,
                            shape = shape
                        )
                        isSaving = false
                        result.fold(
                            onSuccess = {
                                editorBitmap = null
                                refreshKey++
                                // Same coroutine as the save, not a nested
                                // launch: the old nested launch raced a reset
                                // or a second save and refreshed the shortcut
                                // with the wrong bitmap.
                                refreshShortcutWithSavedLogo(context)
                                show("Logo saved.")
                            },
                            onFailure = {
                                show("Couldn't save that logo. Nothing was changed — your previous logo is still there.")
                            }
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun LogoLandingColumn(
    hasCustom: Boolean,
    customShape: LogoShape,
    refreshKey: Int,
    onPick: () -> Unit,
    onReset: () -> Unit,
    onAddShortcut: () -> Unit
) {
    SettingsScrollColumn {
        SectionCard(
            title = "Your logo",
            icon = AppVectorIcons.PhotoUpload,
            subtitle = "Used everywhere inside AniSequel right away. The home-screen shortcut carries the same picture outside the app."
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AppLogo(modifier = Modifier.size(128.dp), refreshKey = refreshKey)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (hasCustom) {
                    "Custom logo · ${if (customShape == LogoShape.CIRCLE) "Circle" else "Square"}"
                } else {
                    "Default AniSequel logo"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            SettingsButton(
                text = if (hasCustom) "Choose a different image" else "Choose an image",
                onClick = onPick,
                icon = AppVectorIcons.PhotoUpload,
                fillWidth = true,
                modifier = Modifier.testTag("app_logo_pick")
            )
            if (hasCustom) {
                Spacer(Modifier.height(8.dp))
                SettingsButton(
                    text = "Use the default logo",
                    variant = SettingsButtonVariant.Tonal,
                    onClick = onReset,
                    fillWidth = true,
                    modifier = Modifier.testTag("app_logo_reset")
                )
            }
            Spacer(Modifier.height(8.dp))
            SettingsButton(
                text = "Add home-screen shortcut",
                variant = SettingsButtonVariant.Tonal,
                onClick = onAddShortcut,
                fillWidth = true,
                modifier = Modifier.testTag("app_logo_shortcut")
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Android keeps the original icon as well. The shortcut is a second icon " +
                    "showing your picture — on some launchers the original can be hidden.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SectionCard(
            title = "How it works",
            icon = AppVectorIcons.SectionAbout
        ) {
            Text(
                text = "Your picture is cropped here and kept only on this device. " +
                    "The logo AniSequel shows inside the app changes saved, with no " +
                    "restart — here, on the About screen, and anywhere the app " +
                    "signs its name. One honest limit: Android does not let an " +
                    "app redraw its own home-screen icon, so the launcher icon " +
                    "stays the default no matter what you pick. The shortcut " +
                    "above is how your picture reaches the home screen instead. " +
                    "If anything goes wrong while reading or saving, the " +
                    "previous logo stays — and the default AniSequel logo is " +
                    "always one tap away above.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private suspend fun addLogoShortcut(context: android.content.Context, show: (String) -> Unit) {
    val bitmap = CustomLogoStore.currentLogoBitmap(context)
    if (bitmap == null) {
        show("Couldn't read the current logo, so no shortcut was added. Your logo is unchanged.")
        return
    }
    val added = CustomLogoShortcut.addToHomeScreen(context, bitmap)
    if (!bitmap.isRecycled) bitmap.recycle()
    show(
        if (added) {
            "Follow the system dialog to place the shortcut."
        } else {
            "This launcher wouldn't add a shortcut. Your in-app logo is unchanged."
        }
    )
}

private suspend fun refreshShortcutWithSavedLogo(context: android.content.Context) {
    // currentLogoBitmap, not loadCustomBitmap: after a reset there is no
    // custom file, and the shortcut must be re-pinned to the default
    // picture rather than left showing the removed one.
    val bitmap = CustomLogoStore.currentLogoBitmap(context) ?: return
    CustomLogoShortcut.refresh(context, bitmap)
    if (!bitmap.isRecycled) bitmap.recycle()
}

@Composable
private fun LogoCropEditor(
    bitmap: Bitmap,
    isSaving: Boolean,
    onCancel: () -> Unit,
    onSave: (scale: Float, tx: Float, ty: Float, containerPx: Float, shape: LogoShape) -> Unit,
    modifier: Modifier = Modifier
) {
    var shape by remember(bitmap) { mutableStateOf(LogoShape.CIRCLE) }
    var containerPx by remember(bitmap) { mutableFloatStateOf(0f) }
    var baseScale by remember(bitmap) { mutableFloatStateOf(1f) }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var tx by remember(bitmap) { mutableFloatStateOf(0f) }
    var ty by remember(bitmap) { mutableFloatStateOf(0f) }
    var initialised by remember(bitmap) { mutableStateOf(false) }

    DisposableEffect(bitmap) {
        onDispose {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    LaunchedEffect(containerPx, bitmap) {
        if (containerPx > 0f && !initialised) {
            val cover = LogoCropMath.coverScale(bitmap.width, bitmap.height, containerPx)
            baseScale = cover
            scale = cover
            tx = (containerPx - bitmap.width * cover) / 2f
            ty = (containerPx - bitmap.height * cover) / 2f
            initialised = true
        }
    }

    BackHandler(enabled = !isSaving) { onCancel() }

    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            text = "Position your logo",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Drag to move · pinch to zoom",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
        val ringColor = MaterialTheme.colorScheme.primary
        val scrimColor = Color.Black.copy(alpha = 0.45f)
        LogoCropCanvasArea(
            imageBitmap = imageBitmap,
            initialised = initialised,
            shape = shape,
            scale = scale,
            tx = tx,
            ty = ty,
            ringColor = ringColor,
            scrimColor = scrimColor,
            containerPx = containerPx,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            onSizeChanged = { containerPx = it },
            onTransform = { centroid, pan, zoom ->
                val next = LogoCropMath.transform(
                    scale = scale,
                    baseScale = baseScale,
                    zoom = zoom,
                    centroidX = centroid.x,
                    centroidY = centroid.y,
                    panX = pan.x,
                    panY = pan.y,
                    tx = tx,
                    ty = ty,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                    containerPx = containerPx
                )
                scale = next.scale
                tx = next.tx
                ty = next.ty
            }
        )

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsChoiceChip(
                label = "Circle",
                selected = shape == LogoShape.CIRCLE,
                onClick = { shape = LogoShape.CIRCLE },
                testTag = "app_logo_shape_circle",
                enabled = !isSaving
            )
            SettingsChoiceChip(
                label = "Square",
                selected = shape == LogoShape.SQUARE,
                onClick = { shape = LogoShape.SQUARE },
                testTag = "app_logo_shape_square",
                enabled = !isSaving
            )
        }
        Spacer(Modifier.weight(1f))
        LogoCropActionsRow(
            initialised = initialised,
            containerPx = containerPx,
            isSaving = isSaving,
            onCancel = onCancel,
            onSave = { onSave(scale, tx, ty, containerPx, shape) }
        )
    }
}

@Composable
private fun LogoCropCanvasArea(
    imageBitmap: ImageBitmap,
    initialised: Boolean,
    shape: LogoShape,
    scale: Float,
    tx: Float,
    ty: Float,
    ringColor: Color,
    scrimColor: Color,
    containerPx: Float,
    onSizeChanged: (Float) -> Unit,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .aspectRatio(1f)
            .clip(if (shape == LogoShape.CIRCLE) CircleShape else MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .onSizeChanged { onSizeChanged(it.width.toFloat()) }
            .pointerInput(imageBitmap, containerPx, initialised) {
                if (!initialised || containerPx <= 0f) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    onTransform(centroid, pan, zoom)
                }
            }
            .testTag("app_logo_crop_area")
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (initialised) {
                withTransform({
                    translate(tx, ty)
                    scale(scale, scale, Offset.Zero)
                }) {
                    drawImage(imageBitmap, Offset.Zero)
                }
                drawCropGuide(shape, ringColor, scrimColor)
            }
        }
    }
}

private fun DrawScope.drawCropGuide(shape: LogoShape, ringColor: Color, scrimColor: Color) {
    val side = size.minDimension
    val strokePx = 3.dp.toPx()
    if (shape == LogoShape.CIRCLE) {
        val circleRect = Rect(
            Offset((size.width - side) / 2f, (size.height - side) / 2f),
            Size(side, side)
        )
        val scrim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addOval(circleRect)
        }
        drawPath(scrim, color = scrimColor)
        drawCircle(
            color = ringColor,
            radius = side / 2f - strokePx / 2f,
            center = center,
            style = Stroke(width = strokePx)
        )
    } else {
        drawRect(
            color = ringColor,
            topLeft = Offset(strokePx / 2f, strokePx / 2f),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx)
        )
    }
}

@Composable
private fun LogoCropActionsRow(
    initialised: Boolean,
    containerPx: Float,
    isSaving: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsButton(
            text = "Cancel",
            variant = SettingsButtonVariant.Text,
            onClick = onCancel,
            enabled = !isSaving,
            modifier = Modifier.testTag("app_logo_cancel")
        )
        Spacer(Modifier.weight(1f))
        // Raw Button, deliberately: Save carries a loading indicator beside
        // its label while saving, and the shared SettingsButton's label-only
        // content has no slot for it. It keeps the same 48dp floor by hand.
        Button(
            onClick = {
                if (initialised && containerPx > 0f) onSave()
            },
            enabled = initialised && !isSaving,
            shapes = settingsButtonShapes(),
            modifier = Modifier.testTag("app_logo_save")
        ) {
            if (isSaving) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(if (isSaving) "Saving…" else "Save logo")
        }
    }
}
