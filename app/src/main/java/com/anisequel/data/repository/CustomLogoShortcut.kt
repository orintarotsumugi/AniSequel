package com.anisequel.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import com.anisequel.MainActivity
import com.anisequel.R

object CustomLogoShortcut {

    private const val SHORTCUT_ID = "custom_logo_home_screen"

    fun addToHomeScreen(context: Context, iconBitmap: Bitmap): Boolean {
        return runCatching {
            val manager = shortcutManager(context) ?: return false
            if (!manager.isRequestPinShortcutSupported) return false
            manager.requestPinShortcut(build(context, iconBitmap), null)
        }.getOrDefault(false)
    }

    fun refresh(context: Context, iconBitmap: Bitmap) {
        runCatching {
            shortcutManager(context)?.updateShortcuts(listOf(build(context, iconBitmap)))
        }
    }

    private fun shortcutManager(context: Context): ShortcutManager? =
        context.getSystemService(ShortcutManager::class.java)

    private fun build(context: Context, iconBitmap: Bitmap): ShortcutInfo {
        val label = context.getString(R.string.app_name)
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return ShortcutInfo.Builder(context, SHORTCUT_ID)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithBitmap(iconBitmap))
            .setIntent(intent)
            .build()
    }
}
