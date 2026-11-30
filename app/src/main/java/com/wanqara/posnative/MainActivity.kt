package com.wanqara.posnative

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanqara.posnative.core.network.ApiClient
import com.wanqara.posnative.core.theme.WanqaraTheme
import com.wanqara.posnative.core.theme.WqColors
import com.wanqara.posnative.core.ui.LocalNotifier
import com.wanqara.posnative.core.ui.NoticeType
import com.wanqara.posnative.core.ui.Notifier
import com.wanqara.posnative.core.ui.WqSnackbarHost
import com.wanqara.posnative.feature.auth.ui.LoginScreen
import com.wanqara.posnative.feature.auth.ui.SubsidiaryPickerScreen
import com.wanqara.posnative.feature.pos.ui.PosRoot

/**
 * Single activity. Routing is a plain `when` over the session state instead of
 * a navigation library: the web router guards (isAuthenticated,
 * isCashRegisterOpen) become simple conditions here.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as WanqaraPosApp).container
        setContent {
            WanqaraTheme { AppRoot(container) }
        }
    }
}

@Composable
private fun AppRoot(container: AppContainer) {
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notifier = remember { Notifier(host, scope) }
    val session by container.sessions.session.collectAsStateWithLifecycle()

    // Web: axios response interceptor (401 -> logout, 402 -> subscription error).
    LaunchedEffect(Unit) {
        container.api.events.collect { event ->
            when (event) {
                ApiClient.SessionEvent.Expired -> {
                    container.sessions.logout()
                    container.pos.clearCaches()
                    notifier.show("Sesión expirada. Por favor, inicia sesión nuevamente.", NoticeType.INFO)
                }
                ApiClient.SessionEvent.SubscriptionError ->
                    notifier.show("Tu suscripción no está activa. Revisa tu plan en Wanqara.", NoticeType.ERROR)
            }
        }
    }

    CompositionLocalProvider(LocalNotifier provides notifier) {
        Box(
            Modifier
                .fillMaxSize()
                .background(WqColors.Background)
                .safeDrawingPadding(),
        ) {
            val current = session
            when {
                current == null -> LoginScreen(container)
                current.selectedSubsidiary == null -> SubsidiaryPickerScreen(
                    session = current,
                    onPick = container.sessions::selectSubsidiary,
                    onLogout = {
                        container.auth.logout()
                        container.pos.clearCaches()
                    },
                )
                else -> key(current.selectedSubsidiaryId, current.token) {
                    PosRoot(container, current)
                }
            }
            WqSnackbarHost(host, Modifier.align(Alignment.BottomCenter).imePadding())
        }
    }
}
