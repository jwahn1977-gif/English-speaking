package com.jwahn.englishspeaking.ui.common

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 정답·오답 효과음과 진동 */
class Feedback(private val haptic: androidx.compose.ui.hapticfeedback.HapticFeedback, private val sounds: Boolean) {
    private val tone: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60) }.getOrNull()

    fun correct() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (sounds) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 150) }
    }

    fun wrong() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (sounds) runCatching { tone?.startTone(ToneGenerator.TONE_PROP_NACK, 200) }
    }

    fun release() { runCatching { tone?.release() } }
}

@Composable
fun rememberFeedback(): Feedback {
    val haptic = LocalHapticFeedback.current
    val silent = LocalContainer.current.settings.current.silentMode
    val fb = remember { Feedback(haptic, sounds = !silent) }
    DisposableEffect(Unit) { onDispose { fb.release() } }
    return fb
}

/** 통통 튀며 나타나는 축하 문구 */
@Composable
fun Celebrate(emoji: String, title: String, sub: String = "", key: Any? = Unit) {
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { shown = true }
    val scale by animateFloatAsState(
        if (shown) 1f else 0.3f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "celebrate",
    )
    Column(Modifier.fillMaxWidth().padding(16.dp).scale(scale), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 56.sp)
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

/** 상단 진행 표시: 콤보와 이번 연습 XP */
@Composable
fun ComboBar(combo: Int, sessionXp: Int) {
    Text(
        (if (combo >= 2) "🔥 ${combo}연속 정답!  " else "") + "⭐ +$sessionXp XP",
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        color = if (combo >= 2) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
    )
}
