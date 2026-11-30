package com.wanqara.posnative.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.theme.WqColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Web: `NotificationType` used by `useSnackbar().showSnackbar(text, type)`. */
enum class NoticeType { SUCCESS, ERROR, INFO, WARNING }

private class NoticeVisuals(
    override val message: String,
    val type: NoticeType,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = SnackbarDuration.Short
}

/** Web: `components/shared/SnackbarNotification.vue (showSnackbar)` — one shared snackbar that replaces its text. */
class Notifier(val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(message: String, type: NoticeType = NoticeType.SUCCESS) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(NoticeVisuals(message, type))
        }
    }
}

val LocalNotifier = staticCompositionLocalOf<Notifier> { error("Notifier not provided") }

@Composable
fun WqSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data: SnackbarData ->
        val type = (data.visuals as? NoticeVisuals)?.type ?: NoticeType.INFO
        val bg = when (type) {
            NoticeType.SUCCESS -> WqColors.Success
            NoticeType.ERROR -> WqColors.ErrorStrong
            NoticeType.INFO -> WqColors.Info
            NoticeType.WARNING -> WqColors.Warning
        }
        Box(
            Modifier
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(data.visuals.message, color = WqColors.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
