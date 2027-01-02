package io.github.bluscream.displaytweaks.dialog

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.overlay.HiddenEdges
import io.github.bluscream.displaytweaks.overlay.overlayParams
import io.github.bluscream.displaytweaks.ui.DisplayTweaksTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A window that appears under a finger must not take the touch that was meant for the app below. */
private const val IGNORE_TOUCHES_MILLIS = 600L
private const val SCRIM_ALPHA = 0.6f

/** One window over whatever is open. [onEnd] is called at most once. */
class DialogWindow(
    private val context: Context,
    private val request: DialogRequest,
    private val hidden: HiddenEdges,
    private val mayAnswer: Boolean,
    private val onUnlock: () -> Unit,
    private val onEnd: (DialogResult) -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val owner = Owner()
    private var view: Root? = null
    private var shownAt = 0L

    fun show() {
        shownAt = SystemClock.uptimeMillis()
        owner.start()
        val root = Root()
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)
        root.addView(ComposeView(context).apply { setContent { DisplayTweaksTheme { Dialog() } } })
        view = root
        // Focusable, or Back and a keyboard would still reach the app below.
        windows.addView(root, overlayParams(0).apply { title = context.getString(R.string.dialog_window) })
    }

    fun hide() {
        view?.let(windows::removeView)
        view = null
        owner.stop()
    }

    private fun end(result: DialogResult) {
        if (view == null || SystemClock.uptimeMillis() - shownAt < IGNORE_TOUCHES_MILLIS) return
        hide()
        onEnd(result)
    }

    private fun onBack() {
        if (request.dismissible) end(DialogResult.Dismissed)
    }

    private inner class Root : FrameLayout(context) {
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            // Newer versions of Android no longer send Back as a key.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::onBack)
            }
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP) onBack()
            return true
        }
    }

    /** Compose asks its window for these, and only an activity has them by itself. */
    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val state = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = state.savedStateRegistry

        fun start() {
            state.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    /** Not "Content": inside of a ComposeView that is its own function, which would call itself for ever. */
    @Composable
    private fun Dialog() {
        val screen = LocalWindowInfo.current.containerSize
        val visible = with(LocalDensity.current) {
            PaddingValues.Absolute(
                (screen.width * hidden.left).toDp(), (screen.height * hidden.top).toDp(),
                (screen.width * hidden.right).toDp(), (screen.height * hidden.bottom).toDp(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = SCRIM_ALPHA))
                .clickable(remember { MutableInteractionSource() }, indication = null) { onBack() }
                .padding(visible).systemBarsPadding().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                // Takes its own taps, so that they don't count as outside.
                Modifier.widthIn(max = 560.dp).clickable(remember { MutableInteractionSource() }, indication = null) {},
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) { Body() }
        }
    }

    @Composable
    private fun Body() = Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp)) {
        val image by produceState<ImageBitmap?>(null) {
            value = request.image?.let { url -> withContext(Dispatchers.IO) { Web.image(url) } }?.asImageBitmap()
        }
        // Everything but the buttons scrolls, so that no text can push them off the screen.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
            if (request.title.isNotEmpty()) Text(request.title, style = MaterialTheme.typography.headlineSmall)
            image?.let { Image(it, contentDescription = null, Modifier.fillMaxWidth().heightIn(max = 280.dp), contentScale = ContentScale.Fit) }
            if (request.message.isNotEmpty()) Text(request.message, style = MaterialTheme.typography.bodyLarge)
            val sender = request.from.ifEmpty { stringResource(R.string.dialog_unnamed) }
            Text(
                stringResource(R.string.dialog_from, sender),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!mayAnswer) {
            Button(onClick = { onUnlock() }, Modifier.align(Alignment.End)) { Text(stringResource(R.string.dialog_unlock)) }
            return@Column
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            // Without one of its own there is always a way out, whatever the sender wants.
            if (request.buttons.isEmpty()) Button(onClick = { end(DialogResult.Dismissed) }) { Text(stringResource(R.string.dialog_close)) }
            request.buttons.forEachIndexed { index, button ->
                val press = { end(DialogResult.Pressed(button)) }
                if (index == 0) Button(onClick = press) { Label(button) } else OutlinedButton(onClick = press) { Label(button) }
            }
        }
    }

    @Composable
    private fun Label(button: DialogButton) = Text(button.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
