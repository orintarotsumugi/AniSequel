package com.anisequel.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/**
 * The Activity behind a Compose [Context].
 *
 * A composable's context is usually a theme wrapper, not the Activity itself, and a
 * dialog's is a wrapper around a wrapper. Orientation is an Activity property, so going
 * one level deep is not enough. The chain is walked rather than cast once because the
 * depth is not this app's to choose: the platform and the theme both insert wrappers.
 */
internal fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
