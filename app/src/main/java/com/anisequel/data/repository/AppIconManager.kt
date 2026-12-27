/*
 * Adapted from AniSync (https://github.com/Marco-9456/AniSync) by Marco-9456 /
 * Mohammed.Aldakhil (https://github.com/Marco-9456), licensed under the GNU
 * General Public License v3.0 (GPLv3); see THIRD_PARTY_NOTICES.md.
 *
 * Upstream file: app/src/main/java/com/anisync/android/data/AppIconManager.kt.
 * Changes for AniSequel: the Hilt @Singleton was replaced by an Application-owned
 * instance, the alias names and icon variants are AniSequel's own, persistence uses
 * plain SharedPreferences, and the default alias is LauncherIconClassic. The
 * alias-swap order and the rule that the swap happens only when the app
 * backgrounds are kept from upstream.
 */
package com.anisequel.data.repository

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.anisequel.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The launcher icons the app ships, each backed by an `<activity-alias>` in the manifest. */
enum class AppIcon(
    val aliasName: String,
    val label: String
) {
    CLASSIC("LauncherIconClassic", "Classic"),
    INK("LauncherIconInk", "Ink"),
    PAPER("LauncherIconPaper", "Paper"),
    BLUE("LauncherIconBlue", "Blue")
}

/**
 * Switches the launcher icon by enabling one activity alias and disabling the rest.
 *
 * Disabling the alias the app was launched through finishes its task, so a choice is
 * only recorded here and the aliases are swapped once the whole app is in the
 * background. The choice is persisted, so one made just before the process dies is
 * still applied the next time the app is left.
 */
class AppIconManager(context: Context) : DefaultLifecycleObserver {
    private val context = context.applicationContext
    private val packageManager = context.packageManager
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // Looked up on first use: asking the package manager is a binder call, this class
    // is created during every cold start, and only Settings and the move to the
    // background read the icon.
    private val _current by lazy {
        MutableStateFlow(
            prefs.getString(KEY_ICON, null)
                ?.let { name -> AppIcon.entries.firstOrNull { it.name == name } }
                ?: enabledIcon()
        )
    }

    /** The icon the user chose, which the launcher shows once the app is backgrounded. */
    val current: StateFlow<AppIcon> by lazy { _current.asStateFlow() }

    fun bindTo(processLifecycle: Lifecycle) {
        processLifecycle.addObserver(this)
    }

    fun setIcon(icon: AppIcon) {
        prefs.edit().putString(KEY_ICON, icon.name).apply()
        _current.value = icon
    }

    override fun onStop(owner: LifecycleOwner) {
        val icon = _current.value
        if (icon == enabledIcon()) return
        // The new alias goes live before the old one is turned off, so there is never
        // a moment with no launcher entry at all.
        setEnabled(icon, true)
        AppIcon.entries.filter { it != icon }.forEach { setEnabled(it, false) }
    }

    private fun enabledIcon(): AppIcon =
        AppIcon.entries.firstOrNull { isEnabled(it) } ?: AppIcon.CLASSIC

    private fun isEnabled(icon: AppIcon): Boolean =
        when (packageManager.getComponentEnabledSetting(componentFor(icon))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.CLASSIC
            else -> false
        }

    private fun setEnabled(icon: AppIcon, enabled: Boolean) {
        runCatching {
            packageManager.setComponentEnabledSetting(
                componentFor(icon),
                if (enabled) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP
            )
        }
    }

    // The alias lives in the code namespace, which debug and preview builds do not
    // share with their application id, so the class name is built from MainActivity
    // rather than packageName.
    private fun componentFor(icon: AppIcon) = ComponentName(
        context.packageName,
        "${MainActivity::class.java.name.substringBeforeLast('.')}.${icon.aliasName}"
    )

    private companion object {
        const val PREFS_NAME = "app_icon"
        const val KEY_ICON = "icon"
    }
}
