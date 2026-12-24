/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.QSHost
import com.android.systemui.qs.tiles.base.shared.model.QSTileConfigProvider
import com.android.systemui.res.R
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

/** A widget size in grid cells. */
data class SomethingWidgetSize(val width: Int, val height: Int)

/** Shapes the AOD outline follows (SomethingWidgets' meta-data `org.somethingos.widget.shape`). */
enum class SomethingWidgetShape {
    SQUARE,
    CIRCLE,
}

/** One SomethingWidgets provider, as offered by the editor's Widgets sheet. */
data class SomethingWidgetProvider(
    val provider: ComponentName,
    val label: String,
    val description: String,
    val sizes: List<SomethingWidgetSize>,
    val shape: SomethingWidgetShape,
    val previewLayout: Int,
    /** The widget's set-up screen, opened when it's added (the weather widget's picker). */
    val configure: ComponentName?,
)

/** A Quick Settings tile the Quick settings widget can show. */
data class SomethingTileChoice(val spec: String, val label: String)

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
 * has bound them. The lock screen editor ([SomethingLockscreenEditorActivity]) writes it; it can
 * also be set with `adb shell settings put secure somethingos_lockscreen_widgets '…'`.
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
    private val tileConfigs: QSTileConfigProvider,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appWidgetManager: AppWidgetManager? =
        context.getSystemService(AppWidgetManager::class.java)
    private val host = AppWidgetHost(context, APP_WIDGET_HOST_ID)
    private var hostListening = false
    private val tiles = mutableMapOf<String, QSTile>()
    private val shapes = mutableMapOf<ComponentName, SomethingWidgetShape>()

    /**
     * True while the editor is open. Its draft can hold widgets that aren't saved yet, so loading
     * the saved layout mustn't delete app widget ids or tiles the setting doesn't mention.
     */
    var editing = false
        set(value) {
            field = value
            if (!value) reload()
        }

    private val userManager: UserManager? = context.getSystemService(UserManager::class.java)
    private val mutableUnlocked = MutableStateFlow(isUserUnlocked())
    /**
     * Whether the user has unlocked since boot. App widgets can't be shown before that (their
     * storage is still encrypted); the grid keys its app widget views on this, so they're
     * created once it becomes true.
     */
    val unlocked: StateFlow<Boolean> = mutableUnlocked.asStateFlow()

    private val mutableWidgets = MutableStateFlow<List<SomethingLockscreenWidget>>(emptyList())
    /** The widgets on the grid; empty means no grid (the lock screen looks as before). */
    val widgets: StateFlow<List<SomethingLockscreenWidget>> = mutableWidgets.asStateFlow()

    /**
     * Opens app widget actions after unlocking, as on NothingOS: the unlock prompt first, then
     * the action. (startPendingIntentDismissingKeyguard starts the activity first and dismisses
     * the lock screen after; the unlock prompt didn't appear, so the opened screen waited
     * behind the lock screen.)
     */
    private val interactionHandler =
        RemoteViews.InteractionHandler { view: View, pendingIntent: PendingIntent, response ->
            val fillIn = response.getLaunchOptions(view).first
            activityStarter.dismissKeyguardThenExecute(
                {
                    val options =
                        ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(
                                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            )
                    try {
                        pendingIntent.send(context, 0, fillIn, null, null, null, options.toBundle())
                    } catch (e: PendingIntent.CanceledException) {
                        Log.w(TAG, "Widget action no longer available", e)
                    }
                    false
                },
                null,
                /* afterKeyguardGone= */ true,
            )
            true
        }

    private val aodWidgets = mutableMapOf<Int, Boolean>()

    /**
     * Tells an app widget whether it's on the always-on display (the app widget option
     * [OPTION_AOD]), so widgets that can (SomethingWidgets' battery pies) draw an AOD look.
     * Only sent when it changes.
     */
    fun setAod(view: View, aod: Boolean) {
        val id = (view as? AppWidgetHostView)?.appWidgetId ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || aodWidgets[id] == aod) return
        aodWidgets[id] = aod
        try {
            appWidgetManager?.updateAppWidgetOptions(id, Bundle().apply { putBoolean(OPTION_AOD, aod) })
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't tell widget $id about the AOD", e)
        }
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
                    mutableUnlocked.value = isUserUnlocked()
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

    /**
     * Creates the view for an app widget; null if it isn't bound (yet), or before the first
     * unlock after boot, when the widget service refuses every call ([unlocked] then changes and
     * the grid creates the view again).
     */
    fun createAppWidgetView(viewContext: Context, widget: SomethingLockscreenWidget): View? {
        if (widget.appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        return try {
            val info = appWidgetManager?.getAppWidgetInfo(widget.appWidgetId) ?: return null
            val view: AppWidgetHostView = host.createView(viewContext, widget.appWidgetId, info)
            view.setInteractionHandler(interactionHandler)
            // AppWidgetHostView pads every widget by Android's default widget padding (8dp a
            // side); our cells already have their gap, so the widget fills its cell instead
            // (and lines up with the AOD outline drawn round the cell).
            view.setPadding(0, 0, 0, 0)
            view
        } catch (e: RuntimeException) {
            // IllegalStateException "User 0 must be unlocked for widgets to be available"
            Log.w(TAG, "Couldn't create the view for ${widget.target}", e)
            null
        }
    }

    /** Tells an app widget its size in dp, so it can lay itself out (SomethingWidget does). */
    fun setAppWidgetSize(view: View, widthDp: Float, heightDp: Float) {
        val hostView = view as? AppWidgetHostView ?: return
        // updateAppWidgetSize takes Android's default padding off the size it passes on; the
        // padding is removed in createAppWidgetView, so it's added back here.
        val padding = AppWidgetHostView.getDefaultPaddingForWidget(view.context, null, null)
        val density = view.resources.displayMetrics.density
        hostView.updateAppWidgetSize(
            Bundle(),
            listOf(
                SizeF(
                    widthDp + (padding.left + padding.right) / density,
                    heightDp + (padding.top + padding.bottom) / density,
                )
            ),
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

    private fun isUserUnlocked(): Boolean =
        try {
            userManager?.isUserUnlocked(userTracker.userHandle) ?: false
        } catch (e: RuntimeException) {
            false
        }

    private fun reload() {
        mutableUnlocked.value = isUserUnlocked()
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

        // Forget app widgets and tiles that are no longer on the grid (not while editing: the
        // editor's draft uses some that aren't saved yet).
        if (editing) {
            startListeningIfNeeded(bound)
            return
        }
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
        if (hasAppWidgets) {
            startListeningIfNeeded(bound)
        } else if (hostListening) {
            try {
                host.stopListening()
            } catch (e: IllegalStateException) {
                // Not unlocked yet
            }
            hostListening = false
        }
    }

    private fun startListeningIfNeeded(widgets: List<SomethingLockscreenWidget>) {
        if (hostListening) return
        if (!editing && widgets.none { it.kind == SomethingLockscreenWidget.KIND_APP }) return
        try {
            host.startListening()
            hostListening = true
        } catch (e: IllegalStateException) {
            // Not unlocked yet; started on the next load.
        }
    }

    // ---- For the editor -------------------------------------------------------------------

    /** The saved layout, as the editor starts from it. */
    fun savedWidgets(): List<SomethingLockscreenWidget> = mutableWidgets.value

    /** Saves the editor's layout (on Done); the lock screen picks it up from the setting. */
    fun save(widgets: List<SomethingLockscreenWidget>) {
        Settings.Secure.putStringForUser(
            context.contentResolver,
            SETTING,
            format(widgets),
            userTracker.userId,
        )
        mutableWidgets.value = widgets
    }

    /**
     * Binds a new app widget for [provider], so the editor can show it live. Returns its id, or
     * [AppWidgetManager.INVALID_APPWIDGET_ID] if it couldn't be bound.
     */
    fun bindNew(provider: ComponentName): Int {
        val manager = appWidgetManager ?: return AppWidgetManager.INVALID_APPWIDGET_ID
        return try {
            val id = host.allocateAppWidgetId()
            if (manager.bindAppWidgetIdIfAllowed(id, provider)) {
                startListeningIfNeeded(emptyList())
                id
            } else {
                host.deleteAppWidgetId(id)
                AppWidgetManager.INVALID_APPWIDGET_ID
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't bind $provider", e)
            AppWidgetManager.INVALID_APPWIDGET_ID
        }
    }

    /**
     * Opens an app widget's set-up screen (its provider's `configure` activity) for
     * [appWidgetId], from [activity]; does nothing if it has none.
     */
    fun configure(activity: android.app.Activity, appWidgetId: Int, requestCode: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (appWidgetManager?.getAppWidgetInfo(appWidgetId)?.configure == null) return
        try {
            host.startAppWidgetConfigureActivityForResult(activity, appWidgetId, 0, requestCode, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't open the set-up screen for widget $appWidgetId", e)
        }
    }

    /** Lets go of an app widget the editor bound but won't keep (removed, or Cancel). */
    fun release(appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            host.deleteAppWidgetId(appWidgetId)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't delete app widget $appWidgetId", e)
        }
    }

    /** SomethingWidgets' providers, for the Widgets sheet. */
    fun providers(): List<SomethingWidgetProvider> {
        val manager = appWidgetManager ?: return emptyList()
        val pm = context.packageManager
        return try {
            manager
                .getInstalledProvidersForPackage(ALLOWED_PACKAGE, userTracker.userHandle)
                .map { info ->
                    val meta = receiverMetaData(info.provider)
                    val sizes =
                        parseSizes(meta?.getString(META_SIZES))
                            ?: listOf(
                                SomethingWidgetSize(
                                    info.targetCellWidth.coerceIn(1, 2),
                                    info.targetCellHeight.coerceIn(1, 2),
                                )
                            )
                    SomethingWidgetProvider(
                        provider = info.provider,
                        label = info.loadLabel(pm),
                        description = info.loadDescription(context)?.toString().orEmpty(),
                        sizes = sizes,
                        shape = shapeOf(meta?.getString(META_SHAPE)),
                        previewLayout = info.previewLayout.takeIf { it != 0 } ?: info.initialLayout,
                        configure = info.configure,
                    )
                }
                .sortedBy { it.label }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't list the widgets", e)
            emptyList()
        }
    }

    /** The shape of a SomethingWidgets widget, for the AOD outline. */
    fun shape(provider: String): SomethingWidgetShape {
        val component = ComponentName.unflattenFromString(provider) ?: return SomethingWidgetShape.SQUARE
        shapes[component]?.let { return it }
        // Not cached until the meta-data could be read, so a miss (for example before the first
        // unlock) doesn't stick.
        val meta = receiverMetaData(component) ?: return SomethingWidgetShape.SQUARE
        return shapeOf(meta.getString(META_SHAPE)).also { shapes[component] = it }
    }

    private fun receiverMetaData(component: ComponentName): Bundle? =
        try {
            context.packageManager
                .getReceiverInfo(
                    component,
                    // SomethingWidgets isn't direct-boot aware: without these flags it can't be
                    // found before the user unlocks after boot, when the AOD first draws it.
                    PackageManager.ComponentInfoFlags.of(
                        (PackageManager.GET_META_DATA or
                                PackageManager.MATCH_DIRECT_BOOT_AWARE or
                                PackageManager.MATCH_DIRECT_BOOT_UNAWARE)
                            .toLong()
                    ),
                )
                .metaData
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    /**
     * Every Quick Settings tile a Quick settings widget can show, as in NothingOS: Android's own
     * tiles, the ones in Quick Settings now, and every app's tile service. Creating a tile to
     * read its label is cheap. (The sheet shows each one's icon with a tile of its own, from
     * [createTile], as icons are only known once a tile has refreshed its state.)
     */
    fun tileChoices(): List<SomethingTileChoice> {
        val host = qsHost.get()
        val specs = LinkedHashSet<String>()
        context.getString(R.string.quick_settings_tiles_stock)
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { specs.add(it) }
        try {
            specs.addAll(host.specs)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't read the Quick Settings tiles", e)
        }
        val pm = context.packageManager
        val services =
            try {
                pm.queryIntentServicesAsUser(
                    Intent(TileService.ACTION_QS_TILE),
                    PackageManager.ResolveInfoFlags.of(0),
                    userTracker.userId,
                )
            } catch (e: RuntimeException) {
                emptyList()
            }
        for (info in services) {
            val component = ComponentName(info.serviceInfo.packageName, info.serviceInfo.name)
            specs.add("custom(${component.flattenToShortString()})")
        }
        return specs.mapNotNull { spec ->
            val tile =
                try {
                    host.createTile(spec)
                } catch (e: RuntimeException) {
                    null
                } ?: return@mapNotNull null
            try {
                if (!tile.isAvailable) return@mapNotNull null
                // Some tiles (Auto-rotate) take their label from their state, which a new tile
                // hasn't worked out yet; then the tile's fixed name, as Quick Settings' edit
                // screen shows it
                val label = tile.tileLabel?.toString()?.takeUnless { it.isBlank() } ?: fixedLabel(spec)
                if (label.isNullOrBlank()) return@mapNotNull null
                SomethingTileChoice(spec, label)
            } catch (e: RuntimeException) {
                null
            } finally {
                tile.destroy()
            }
        }.sortedBy { it.label.lowercase() }
    }

    /** A built-in tile's fixed name (QSTileConfigProvider), or null. */
    private fun fixedLabel(spec: String): String? =
        try {
            if (!tileConfigs.hasConfig(spec)) {
                null
            } else {
                val res = tileConfigs.getConfig(spec).uiConfig.labelRes
                if (res == android.content.res.Resources.ID_NULL) null else context.getString(res)
            }
        } catch (e: RuntimeException) {
            null
        }

    /** A new tile of its own for [spec] (the caller destroys it), or null. */
    fun createTile(spec: String): QSTile? =
        try {
            qsHost.get().createTile(spec)
        } catch (e: RuntimeException) {
            null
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
        /** App widget option: true while on the always-on display (SomethingWidgets reads it). */
        const val OPTION_AOD = "org.somethingos.widget.AOD"
        const val COLUMNS = 4
        /** Rows shown without "Expand widget area": the NothingOS 4 x 2 grid. */
        const val ROWS = 2
        /** Rows with "Expand widget area" on (NothingOS: 4 x 4 under the small clock line). */
        const val ROWS_EXPANDED = 4
        /** The Quick settings widget's sizes, as in NothingOS. */
        val TILE_SIZES =
            listOf(
                SomethingWidgetSize(1, 1),
                SomethingWidgetSize(2, 1),
                SomethingWidgetSize(2, 2),
            )
        /** SomethingWidgets meta-data: sizes offered ("2x2,1x2") and the shape (AOD outline). */
        private const val META_SIZES = "org.somethingos.widget.sizes"
        private const val META_SHAPE = "org.somethingos.widget.shape"

        fun rows(expanded: Boolean) = if (expanded) ROWS_EXPANDED else ROWS

        private fun parseSizes(text: String?): List<SomethingWidgetSize>? =
            text
                ?.split(',')
                ?.mapNotNull { size ->
                    val parts = size.trim().split('x')
                    val width = parts.getOrNull(0)?.toIntOrNull()
                    val height = parts.getOrNull(1)?.toIntOrNull()
                    if (width in 1..2 && height in 1..2) SomethingWidgetSize(width!!, height!!)
                    else null
                }
                ?.takeIf { it.isNotEmpty() }

        private fun shapeOf(text: String?) =
            if (text == "circle") SomethingWidgetShape.CIRCLE else SomethingWidgetShape.SQUARE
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
