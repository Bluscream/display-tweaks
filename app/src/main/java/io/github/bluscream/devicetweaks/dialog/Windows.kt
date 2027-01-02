package io.github.bluscream.devicetweaks.dialog

import android.content.Context
import io.github.bluscream.devicetweaks.overlay.EffectsService
import io.github.bluscream.devicetweaks.vr.Headset
import java.util.UUID

/** Shows the window that [extra] describes, for anyone who has the key. */
@Throws(RefusedException::class)
fun showWindow(context: Context, extra: (String) -> String?) {
    val settings = allowed(context, extra)
    if (Headset.of(context) != null) throw RefusedException("Headsets can't show these windows.")
    if (!EffectsService.status.value.running) throw RefusedException("The overlay service isn't running.")
    val request = dialogRequest(settings.hosts, { UUID.randomUUID().toString() }, extra)
    DialogQueue.shared.add(request)?.let { throw RefusedException(it) }
}

@Throws(RefusedException::class)
fun closeWindow(context: Context, extra: (String) -> String?) {
    allowed(context, extra)
    if (!DialogQueue.shared.remove(extra("id").orEmpty())) throw RefusedException("There is no window with this id.")
}

/** First, so that nobody learns more without the key. */
private fun allowed(context: Context, extra: (String) -> String?): DialogSettings {
    val settings = DialogStore.of(context).settings.value
    settings.refusal(extra("key"))?.let { throw WrongKeyException(it) }
    return settings
}
