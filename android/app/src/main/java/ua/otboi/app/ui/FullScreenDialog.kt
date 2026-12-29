package ua.otboi.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import ua.otboi.app.R

/**
 * Окно на весь экран, включая место под строкой состояния. Стандартный Dialog из Compose
 * так не умеет: он всегда держится между строкой состояния и кнопками навигации.
 */
@Composable
fun FullScreenDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val parent = rememberCompositionContext()
    val body by rememberUpdatedState(content)
    val close by rememberUpdatedState(onClose)
    val dialog = remember { FullScreen(ctx, parent, { close() }) { body() } }
    DisposableEffect(dialog) {
        dialog.show()
        onDispose { dialog.release() }
    }
}

private class FullScreen(
    ctx: Context,
    parent: CompositionContext,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) : ComponentDialog(ctx, R.style.Theme_Otboi) {
    private val view = ComposeView(ctx)

    init {
        setCanceledOnTouchOutside(false)
        // «Назад» закрывает окно.
        setOnCancelListener { onClose() }
        window?.let { w ->
            WindowCompat.setDecorFitsSystemWindows(w, false)
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            w.setBackgroundDrawable(ColorDrawable(Th.p.bg.toInt()))
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(w, w.decorView).apply {
                isAppearanceLightStatusBars = Th.p.light
                isAppearanceLightNavigationBars = Th.p.light
            }
        }
        view.setParentCompositionContext(parent)
        view.setContent(content)
        setContentView(view)
    }

    fun release() {
        dismiss()
        view.disposeComposition()
    }
}
