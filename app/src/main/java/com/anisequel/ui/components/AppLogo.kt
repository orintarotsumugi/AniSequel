package com.anisequel.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.anisequel.R
import com.anisequel.data.repository.CustomLogoStore
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.data.repository.LogoShape

@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    var custom by remember(refreshKey) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(refreshKey) { mutableStateOf(false) }
    val shape = remember(refreshKey) { CustomLogoStore.shape(context) }

    // Keyed on resumed as well as refreshKey: this composable can sit in
    // the back stack (the About screen under the logo editor) while the
    // logo changes on a later page, and a refreshKey-only effect never
    // re-runs on return — the About screen kept showing the default logo
    // after a custom one was saved. Reloading on resume is the fix: the
    // read is one small file, once per return.
    val resumed = rememberIsResumed()
    LaunchedEffect(refreshKey, resumed) {
        if (!resumed) return@LaunchedEffect
        // Deliberately not recycled: on a refreshKey change the previous
        // bitmap can still be the one the Image is uploading this frame,
        // and recycling under a live draw is a native crash. One 512px
        // bitmap per settings visit left to the GC is the cheaper failure.
        custom = CustomLogoStore.loadCustomBitmap(context)
        loaded = true
    }

    val clip = if (shape == LogoShape.CIRCLE) {
        CircleShape
    } else {
        RoundedCornerShape(ExpressiveShapes.MediumCorner)
    }
    Box(modifier = modifier.clip(clip)) {
        val bitmap = custom
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (loaded) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }
    }
}
