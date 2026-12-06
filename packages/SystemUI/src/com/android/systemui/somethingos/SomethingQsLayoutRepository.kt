/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.settings.UserTracker
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * What SomethingOS adds to Android's Quick Settings layout, saved per user in the secure setting
 * [SETTING] as JSON: which tiles are 2x2 cards, and where the two sliders go.
 *
 * Android already saves the tile order and which tiles are wide (2x1); a card is a tile listed
 * here. A slider's index is the position in the tile list it's placed before; -1 (or no value)
 * means "not moved yet", and the default position is used (see [somethingDefaultSliderIndex]);
 * -2 means removed.
 */
data class SomethingQsLayoutModel(
    val cards: Set<String> = emptySet(),
    val volumeIndex: Int = -1,
    val brightnessIndex: Int = -1,
    /** Whether brightness comes before volume when both have the same index. */
    val brightnessFirst: Boolean = false,
)

@SysUISingleton
class SomethingQsLayoutRepository
@Inject
constructor(@Application private val context: Context, private val userTracker: UserTracker) {

    private val mutableLayout = MutableStateFlow(read())
    val layout: StateFlow<SomethingQsLayoutModel> = mutableLayout.asStateFlow()

    init {
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(SETTING),
            false,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    mutableLayout.value = read()
                }
            },
            UserHandle.USER_ALL,
        )
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    mutableLayout.value = read()
                }
            },
            context.mainExecutor,
        )
    }

    fun setCard(spec: String, isCard: Boolean) {
        val current = mutableLayout.value
        write(current.copy(cards = if (isCard) current.cards + spec else current.cards - spec))
    }

    fun setSliderIndex(slider: Int, index: Int) {
        val current = mutableLayout.value
        write(
            if (slider == SomethingQsPiece.MEDIA_VOLUME) current.copy(volumeIndex = index)
            else current.copy(brightnessIndex = index)
        )
    }

    /** Both slider positions at once, e.g. after dragging in edit mode. */
    fun setSliderPositions(volumeIndex: Int, brightnessIndex: Int, brightnessFirst: Boolean) {
        write(
            mutableLayout.value.copy(
                volumeIndex = volumeIndex,
                brightnessIndex = brightnessIndex,
                brightnessFirst = brightnessFirst,
            )
        )
    }

    /** Back to Android's layout with the sliders in their default place (edit mode's reset). */
    fun reset() {
        write(SomethingQsLayoutModel())
    }

    private fun read(): SomethingQsLayoutModel {
        val json =
            Settings.Secure.getStringForUser(
                context.contentResolver,
                SETTING,
                userTracker.userId,
            ) ?: return SomethingQsLayoutModel()
        return try {
            val obj = JSONObject(json)
            val cards = obj.optJSONArray(KEY_CARDS)
            SomethingQsLayoutModel(
                cards =
                    if (cards == null) emptySet()
                    else (0 until cards.length()).map { cards.getString(it) }.toSet(),
                volumeIndex = obj.optInt(KEY_VOLUME, -1),
                brightnessIndex = obj.optInt(KEY_BRIGHTNESS, -1),
                brightnessFirst = obj.optBoolean(KEY_BRIGHTNESS_FIRST, false),
            )
        } catch (e: Exception) {
            SomethingQsLayoutModel()
        }
    }

    private fun write(model: SomethingQsLayoutModel) {
        mutableLayout.value = model
        val json =
            JSONObject()
                .put(KEY_CARDS, JSONArray(model.cards.sorted()))
                .put(KEY_VOLUME, model.volumeIndex)
                .put(KEY_BRIGHTNESS, model.brightnessIndex)
                .put(KEY_BRIGHTNESS_FIRST, model.brightnessFirst)
        Settings.Secure.putStringForUser(
            context.contentResolver,
            SETTING,
            json.toString(),
            userTracker.userId,
        )
    }

    companion object {
        const val SETTING = "somethingos_qs_layout"
        private const val KEY_CARDS = "cards"
        private const val KEY_VOLUME = "volume"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_BRIGHTNESS_FIRST = "brightnessFirst"
    }
}
