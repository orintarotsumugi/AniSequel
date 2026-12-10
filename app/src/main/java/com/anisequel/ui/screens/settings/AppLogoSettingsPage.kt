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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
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
            SettingsScrollColumn {
                SectionCard(
                    title = "Your logo",
                    icon = AppVectorIcons.PhotoUpload,
                    subtitle = "Used in the app right away. The home-screen button adds a second icon with the same picture."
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
                    Button(
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("app_logo_pick")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.PhotoUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (hasCustom) "Choose a different image" else "Choose an image")
                    }
                    if (hasCustom) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                CustomLogoStore.reset(context)
                                refreshKey++
                                show("Default logo restored.")
                            },
                            modifier = Modifier.fillMaxWidth().testTag("app_logo_reset")
                        ) {
                            Text("Use the default logo")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val bitmap = CustomLogoStore.currentLogoBitmap(context)
                                if (bitmap == null) {
                                    show("Couldn't read the current logo, so no shortcut was added. Your logo is unchanged.")
                                } else {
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
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("app_logo_shortcut")
                    ) {
                        Text("Add home-screen shortcut")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Android keeps the original icon as well. The shortcut is a second icon " +
                            "showing your picture — on some launchers the original can be hidden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(24.dp))
                SectionCard(
                    title = "How it works",
                    icon = AppVectorIcons.SectionAbout
                ) {
                    Text(
                        text = "Your picture is cropped here and kept only on this device. " +
                            "The in-app logo changes saved, with no restart. If anything goes wrong " +
                            "while reading or saving, the previous logo stays — and the default " +
                            "AniSequel logo is always one tap away above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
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
                                scope.launch {
                                    val bitmap = CustomLogoStore.loadCustomBitmap(context)
                                    if (bitmap != null) {
                                        CustomLogoShortcut.refresh(context, bitmap)
                                        if (!bitmap.isRecycled) bitmap.recycle()
                                    }
                                }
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
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .aspectRatio(1f)
                .clip(if (shape == LogoShape.CIRCLE) CircleShape else MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .onSizeChanged { containerPx = it.width.toFloat() }
                .pointerInput(bitmap, containerPx, initialised) {
                    if (!initialised || containerPx <= 0f) return@pointerInput
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(baseScale, baseScale * 4f)
                        val factor = newScale / scale
                        var newTx = centroid.x - (centroid.x - tx) * factor + pan.x
                        var newTy = centroid.y - (centroid.y - ty) * factor + pan.y
                        val clamped = LogoCropMath.clampTranslation(
                            newTx, newTy,
                            bitmap.width * newScale, bitmap.height * newScale,
                            containerPx
                        )
                        newTx = clamped.first
                        newTy = clamped.second
                        scale = newScale
                        tx = newTx
                        ty = newTy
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
            }
        }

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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onCancel,
                enabled = !isSaving,
                modifier = Modifier.testTag("app_logo_cancel")
            ) {
                Text("Cancel")
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (initialised && containerPx > 0f) {
                        onSave(scale, tx, ty, containerPx, shape)
                    }
                },
                enabled = initialised && !isSaving,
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
}
