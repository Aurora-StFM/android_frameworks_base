/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.android.compose.theme.PlatformTheme
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.keyguard.domain.interactor.KeyguardQuickAffordanceInteractor
import com.android.systemui.res.R
import com.android.systemui.shared.clocks.ClockRegistry
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The SomethingOS lock screen editor, in the NothingOS style (docs/design/widgets.md in the
 * vendor repo). Long-pressing the lock screen opens it after unlocking
 * (KeyguardTouchHandlingInteractor, KeyguardSettingsViewBinder).
 *
 * It draws the lock screen's wallpaper with the clock and widget grid in frames over it:
 * **Cancel** and **Done** at the top; tap the clock for the Clock face sheet, the widget area for
 * the Widgets sheet, the corner buttons for Shortcuts, the wallpaper thumbnail for the Wallpaper
 * gallery and the layers button for wallpaper effects. Nothing is saved until Done
 * ([SomethingLockscreenEditorModel]).
 */
class SomethingLockscreenEditorActivity
@Inject
constructor(
    private val widgets: SomethingLockscreenWidgets,
    private val layout: SomethingLockscreenLayout,
    private val clockRegistry: ClockRegistry,
    private val affordances: KeyguardQuickAffordanceInteractor,
    @Background private val bgDispatcher: CoroutineDispatcher,
) : ComponentActivity() {

    private lateinit var model: SomethingLockscreenEditorModel
    private var finishing = false

    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) loadPhoto(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.attributes =
            window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        widgets.editing = true
        // Back is Cancel
        onBackPressedDispatcher.addCallback(this) { cancel() }
        model =
            SomethingLockscreenEditorModel(
                widgets,
                layout,
                clockRegistry,
                affordances,
                getSystemService(WallpaperManager::class.java),
            )
        lifecycleScope.launch {
            val screen = resources.displayMetrics
            val target = max(screen.widthPixels, screen.heightPixels)
            val bitmap = withContext(bgDispatcher) { loadLockWallpaper(target) }
            model.showLoadedWallpaper(bitmap)
            model.loadShortcuts()
        }
        setContent {
            PlatformTheme {
                SomethingLockscreenEditor(
                    model = model,
                    clockRegistry = clockRegistry,
                    onCancel = ::cancel,
                    onDone = ::done,
                    onPickPhoto = {
                        pickPhoto.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onConfigure = { appWidgetId ->
                        widgets.configure(this, appWidgetId, REQUEST_CONFIGURE)
                    },
                    onNoSpace = {
                        Toast.makeText(
                                this,
                                R.string.somethingos_ls_editor_no_space,
                                Toast.LENGTH_SHORT,
                            )
                            .show()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!finishing && !isChangingConfigurations) {
            // Closed some other way (home, back from the system): like Cancel.
            model.cancel()
        }
        if (!isChangingConfigurations) widgets.editing = false
    }

    private fun cancel() {
        if (finishing) return
        finishing = true
        model.cancel()
        finish()
    }

    private fun done() {
        if (finishing) return
        finishing = true
        lifecycleScope.launch {
            withContext(bgDispatcher) {
                try {
                    model.apply()
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Couldn't save the lock screen", e)
                }
            }
            finish()
        }
    }

    /** The lock screen's wallpaper (its own, or the home screen's when it has none). */
    private fun loadLockWallpaper(targetSize: Int): Bitmap? {
        val manager = getSystemService(WallpaperManager::class.java) ?: return null
        return try {
            val drawable =
                manager.getDrawable(WallpaperManager.FLAG_LOCK)
                    ?: manager.getDrawable(WallpaperManager.FLAG_SYSTEM)
                    ?: return null
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                scaleDown(drawable.bitmap, targetSize)
            } else {
                val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetSize
                val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetSize
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, width, height)
                drawable.draw(canvas)
                scaleDown(bitmap, targetSize)
            }
        } catch (e: RuntimeException) {
            // A live wallpaper has no picture: the editor shows black instead.
            Log.w(TAG, "Couldn't read the lock screen wallpaper", e)
            null
        }
    }

    /** "My photos": decodes the picked photo at about screen size. */
    private fun loadPhoto(uri: Uri) {
        val screen = resources.displayMetrics
        val target = max(screen.widthPixels, screen.heightPixels)
        lifecycleScope.launch {
            val bitmap =
                withContext(bgDispatcher) {
                    try {
                        val source = ImageDecoder.createSource(contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            val longest = max(info.size.width, info.size.height)
                            if (longest > target) {
                                val scale = target.toFloat() / longest
                                decoder.setTargetSize(
                                    (info.size.width * scale).toInt().coerceAtLeast(1),
                                    (info.size.height * scale).toInt().coerceAtLeast(1),
                                )
                            }
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Couldn't open the photo", e)
                        null
                    }
                }
            if (bitmap != null) model.pickWallpaper(bitmap)
        }
    }

    companion object {
        private const val TAG = "SomethingLsEditor"
        private const val REQUEST_CONFIGURE = 1

        fun intent(context: Context): Intent =
            Intent(context, SomethingLockscreenEditorActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        private fun scaleDown(bitmap: Bitmap, target: Int): Bitmap {
            val longest = max(bitmap.width, bitmap.height)
            if (longest <= target) return bitmap
            val scale = target.toFloat() / longest
            return Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }
    }
}
