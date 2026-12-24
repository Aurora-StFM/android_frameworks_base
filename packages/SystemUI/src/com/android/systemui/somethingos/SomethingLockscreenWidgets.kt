/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.PendingIntent
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.QSHost
import com.android.systemui.settings.UserTracker
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One widget on the SomethingOS lock screen grid: its cell, size and what it shows. */
data class SomethingLockscreenWidget(
    /** An app widget provider ([kind] [KIND_APP]) or a Quick Settings tile spec ([KIND_TILE]). */
    val kind: String,
    val target: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    /** For app widgets, the id from [AppWidgetHost.allocateAppWidgetId] once bound. */
    val appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
) {
    val key: String
        get() = "$kind:$target@$x,$y"

    companion object {
        const val KIND_APP = "app"
        const val KIND_TILE = "tile"
    }
}

/**
 * The SomethingOS lock screen widgets (docs/design/widgets.md in the vendor repo): a 4-column
 * grid under the clock, NothingOS style, with widgets at fixed cells.
 *
 * The layout is saved per user in the secure setting [SETTING] as text, one widget per entry,
 * entries separated by `;`:
 * ```
 * app:org.somethingos.widgets/.DotClockWidget@0,0,2,2;tile:flashlight@2,0,1,1
 * ```
 * `kind:target@column,row,width,height`. App widgets get `#id` after the provider once SystemUI
 * has bound them. Until the edit screen exists, widgets are placed with
 * `adb shell settings put secure somethingos_lockscreen_widgets '…'`.
 *
 * App widgets are hosted here (an [AppWidgetHost]); only SomethingOS's own widgets
 * ([ALLOWED_PACKAGE]) are allowed, as NothingOS only offers its own. Tapping one asks to unlock
 * first. Quick Settings widgets are real Quick Settings tiles ([QSHost.createTile]), so they work
 * without unlocking, as in NothingOS.
 */
@SysUISingleton
class SomethingLockscreenWidgets
@Inject
constructor(
    @Application private val context: Context,
    private val userTracker: UserTracker,
    private val activityStarter: ActivityStarter,
    private val qsHost: Lazy<QSHost>,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appWidgetManager: AppWidgetManager? =
        context.getSystemService(AppWidgetManager::class.java)
    private val host = AppWidgetHost(context, APP_WIDGET_HOST_ID)
    private var hostListening = false
    private val tiles = mutableMapOf<String, QSTile>()

    private val mutableWidgets = MutableStateFlow<List<SomethingLockscreenWidget>>(emptyList())
    /** The widgets on the grid; empty means no grid (the lock screen looks as before). */
    val widgets: StateFlow<List<SomethingLockscreenWidget>> = mutableWidgets.asStateFlow()

    /** Opens app widget actions after unlocking. */
    private val interactionHandler =
        RemoteViews.InteractionHandler { _: View, pendingIntent: PendingIntent, _ ->
            activityStarter.startPendingIntentDismissingKeyguard(pendingIntent)
            true
        }

    init {
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(SETTING),
            false,
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    reload()
                }
            },
            UserHandle.USER_ALL,
        )
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    reload()
                }
            },
            context.mainExecutor,
        )
        // App widgets can only be attached once the user has unlocked after boot (storage is
        // encrypted until then): load again at that point.
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    reload()
                }
            },
            IntentFilter(Intent.ACTION_USER_UNLOCKED),
            null,
            mainHandler,
            Context.RECEIVER_EXPORTED,
        )
        mainHandler.post { reload() }
    }

    /**
     * Loads the layout again. The grid calls this whenever it appears, so changes to the setting
     * are picked up even if the change notification was missed.
     */
    fun refresh() {
        reload()
    }

    /** Creates the view for an app widget; null if it isn't bound (yet). */
    fun createAppWidgetView(viewContext: Context, widget: SomethingLockscreenWidget): View? {
        if (widget.appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val info = appWidgetManager?.getAppWidgetInfo(widget.appWidgetId) ?: return null
        return try {
            val view: AppWidgetHostView = host.createView(viewContext, widget.appWidgetId, info)
            view.setInteractionHandler(interactionHandler)
            view
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't create the view for ${widget.target}", e)
            null
        }
    }

    /** Tells an app widget its size in dp, so it can lay itself out (SomethingWidget does). */
    fun setAppWidgetSize(view: View, widthDp: Float, heightDp: Float) {
        (view as? AppWidgetHostView)?.updateAppWidgetSize(
            Bundle(),
            listOf(SizeF(widthDp, heightDp)),
        )
    }

    /** The Quick Settings tile behind a tile widget, created on first use. */
    fun tile(spec: String): QSTile? =
        tiles[spec]
            ?: try {
                qsHost.get().createTile(spec)?.also { tiles[spec] = it }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Couldn't create the tile $spec", e)
                null
            }

    private fun reload() {
        // This runs when the lock screen starts: never let a bad layout or a widget service
        // problem (for example before the first unlock) crash SystemUI.
        try {
            reloadUnsafe()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't load the lock screen widgets", e)
            mutableWidgets.value = emptyList()
        }
    }

    private fun reloadUnsafe() {
        val text =
            Settings.Secure.getStringForUser(context.contentResolver, SETTING, userTracker.userId)
        val parsed = parse(text)
        val bound = parsed.map { bindIfNeeded(it) }
        mutableWidgets.value = bound

        // Save the new app widget ids, so the same widgets are used after a restart.
        if (bound != parsed) {
            Settings.Secure.putStringForUser(
                context.contentResolver,
                SETTING,
                format(bound),
                userTracker.userId,
            )
        }

        // Forget app widgets and tiles that are no longer on the grid.
        val usedIds = bound.map { it.appWidgetId }.toSet()
        try {
            host.appWidgetIds.filter { it !in usedIds }.forEach { host.deleteAppWidgetId(it) }
        } catch (e: IllegalStateException) {
            // Not unlocked yet; cleaned up on the next load.
        }
        val usedSpecs =
            bound.filter { it.kind == SomethingLockscreenWidget.KIND_TILE }.map { it.target }
        tiles.keys.filter { it !in usedSpecs }.forEach { spec -> tiles.remove(spec)?.destroy() }

        val hasAppWidgets =
            bound.any {
                it.kind == SomethingLockscreenWidget.KIND_APP &&
                    it.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
            }
        try {
            if (hasAppWidgets && !hostListening) {
                host.startListening()
                hostListening = true
            } else if (!hasAppWidgets && hostListening) {
                host.stopListening()
                hostListening = false
            }
        } catch (e: IllegalStateException) {
            // Not unlocked yet; started on the next load.
        }
    }

    private fun bindIfNeeded(widget: SomethingLockscreenWidget): SomethingLockscreenWidget {
        if (widget.kind != SomethingLockscreenWidget.KIND_APP) return widget
        val manager = appWidgetManager ?: return widget
        val provider = ComponentName.unflattenFromString(widget.target) ?: return widget
        if (widget.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val info =
                try {
                    manager.getAppWidgetInfo(widget.appWidgetId)
                } catch (e: IllegalStateException) {
                    return widget // not unlocked yet: keep the saved id
                }
            if (info != null && info.provider == provider) return widget
        }
        return try {
            val id = host.allocateAppWidgetId()
            if (manager.bindAppWidgetIdIfAllowed(id, provider)) {
                widget.copy(appWidgetId = id)
            } else {
                Log.w(TAG, "Couldn't bind ${widget.target}")
                host.deleteAppWidgetId(id)
                widget.copy(appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
            }
        } catch (e: IllegalStateException) {
            // Not unlocked since boot yet: try again after ACTION_USER_UNLOCKED. The rest of the
            // grid (Quick Settings widgets) still shows.
            Log.i(TAG, "Can't attach ${widget.target} until the user unlocks")
            widget
        }
    }

    companion object {
        private const val TAG = "SomethingLockscreenWidgets"
        const val SETTING = "somethingos_lockscreen_widgets"
        const val COLUMNS = 4
        /** Rows shown without "Expand widget area": the NothingOS 4 x 2 grid. */
        const val ROWS = 2
        /** Only SomethingOS's own widgets, as NothingOS only offers its own. */
        const val ALLOWED_PACKAGE = "org.somethingos.widgets"
        /** Not the glanceable hub's (116). */
        private const val APP_WIDGET_HOST_ID = 0x534f

        fun parse(text: String?): List<SomethingLockscreenWidget> {
            if (text.isNullOrBlank()) return emptyList()
            return text.split(';').mapNotNull { entry -> parseEntry(entry.trim()) }
        }

        private fun parseEntry(entry: String): SomethingLockscreenWidget? {
            val kind = entry.substringBefore(':', "")
            val rest = entry.substringAfter(':', "")
            val target = rest.substringBeforeLast('@', "")
            val cells = rest.substringAfterLast('@', "").split(',').map { it.trim().toIntOrNull() }
            if (target.isEmpty() || cells.size != 4 || cells.any { it == null }) return null
            val (x, y, width, height) = cells.map { it!! }
            if (x < 0 || y < 0 || width !in 1..2 || height !in 1..2 || x + width > COLUMNS) {
                return null
            }
            return when (kind) {
                SomethingLockscreenWidget.KIND_APP -> {
                    val provider = target.substringBefore('#')
                    if (ComponentName.unflattenFromString(provider)?.packageName != ALLOWED_PACKAGE) {
                        return null
                    }
                    val id =
                        target.substringAfter('#', "").toIntOrNull()
                            ?: AppWidgetManager.INVALID_APPWIDGET_ID
                    SomethingLockscreenWidget(kind, provider, x, y, width, height, id)
                }
                SomethingLockscreenWidget.KIND_TILE ->
                    SomethingLockscreenWidget(kind, target, x, y, width, height)
                else -> null
            }
        }

        fun format(widgets: List<SomethingLockscreenWidget>): String =
            widgets.joinToString(";") {
                val target =
                    if (it.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        "${it.target}#${it.appWidgetId}"
                    } else {
                        it.target
                    }
                "${it.kind}:$target@${it.x},${it.y},${it.width},${it.height}"
            }
    }
}
