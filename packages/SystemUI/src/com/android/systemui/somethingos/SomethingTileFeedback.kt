/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.service.quicksettings.Tile
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.systemui.res.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * NothingOS's tile feedback: after a tap changes a Quick Settings tile, a short line such as
 * "Battery Saver On" or "Mute mode On" shows under the toolbar for a moment.
 *
 * Tiles report through [show]; [SomethingTileFeedbackLine] shows the latest one.
 */
object SomethingTileFeedback {

    /** One message; [id] tells two identical messages in a row apart. */
    data class Message(val text: String, val id: Long)

    private val _message = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = _message.asStateFlow()

    fun show(text: String) {
        _message.value = Message(text, SystemClock.uptimeMillis())
    }

    fun clear(message: Message) {
        _message.compareAndSet(message, null)
    }

    /** "<label> On" or "<label> Off" for a tile's state; the ringer tile names its mode. */
    fun showForTile(context: Context, spec: String, label: String, visualState: Int) {
        if (spec == SomethingRingerTile.TILE_SPEC) {
            val audioManager = context.getSystemService(AudioManager::class.java) ?: return
            showRinger(context, audioManager.getRingerModeInternal())
            return
        }
        val format =
            when (visualState) {
                Tile.STATE_ACTIVE -> R.string.somethingos_qs_feedback_on
                Tile.STATE_INACTIVE -> R.string.somethingos_qs_feedback_off
                else -> return
            }
        show(context.getString(format, label))
    }

    fun showRinger(context: Context, mode: Int) {
        show(
            context.getString(
                when (mode) {
                    AudioManager.RINGER_MODE_SILENT -> R.string.somethingos_qs_feedback_silent
                    AudioManager.RINGER_MODE_VIBRATE -> R.string.somethingos_qs_feedback_vibrate
                    else -> R.string.somethingos_qs_feedback_ring
                }
            )
        )
    }
}

/**
 * The line under the Quick Settings toolbar where [SomethingTileFeedback] messages appear, centred
 * in small grey text, fading in and out. It keeps its height when empty, so nothing moves.
 */
@Composable
fun SomethingTileFeedbackLine(modifier: Modifier = Modifier) {
    val message by SomethingTileFeedback.message.collectAsState()
    // Keep the last text while it fades out
    var shownText by remember { mutableStateOf("") }
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        shownText = current.text
        delay(SHOWN_MS)
        SomethingTileFeedback.clear(current)
    }
    Box(modifier.fillMaxWidth().height(LINE_HEIGHT), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(FADE_MS)),
            exit = fadeOut(tween(FADE_MS)),
            label = "SomethingTileFeedback",
        ) {
            Text(
                text = shownText,
                color = colorResource(R.color.somethingos_qs_tile_secondary_label),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val LINE_HEIGHT = 28.dp
private const val SHOWN_MS = 1500L
private const val FADE_MS = 200
