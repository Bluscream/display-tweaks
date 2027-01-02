package io.github.bluscream.devicetweaks.remote

import androidx.annotation.StringRes
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.power.PowerAction
import io.github.bluscream.devicetweaks.tweaks.GESTURE_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.SOUND_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.TWEAK_SECTIONS
import io.github.bluscream.devicetweaks.tweaks.Tweak

/** The pages of the dashboard: those of the app, and one for what only makes sense from afar. */
enum class RemotePage(@param:StringRes val title: Int) {
    DISPLAY(R.string.page_display),
    LOCK(R.string.page_lock),
    PRIVACY(R.string.page_privacy),
    TWEAKS(R.string.page_tweaks),
    AUDIO(R.string.page_audio),
    APPS(R.string.page_apps),
    VR(R.string.page_vr),
    REMOTE(R.string.page_remote),
    SETTINGS(R.string.page_settings),
}

/** The card that a control is on. */
data class Place(val page: RemotePage, @param:StringRes val card: Int)

/** A control with its [place]. Home Assistant sorts by itself, so the [entity] knows nothing of it. */
class Placed<S>(
    val entity: Entity<S>,
    val place: Place,
    /** What several switches in a row choose together, such as the icons to hide. */
    val group: String? = null,
)

fun <S> List<Entity<S>>.on(page: RemotePage, @StringRes card: Int, group: String? = null): List<Placed<S>> = map { Placed(it, Place(page, card), group) }

/** Every tweak that can be changed from afar, on the card where the app has it. */
val PLACED_TWEAKS: List<Pair<Tweak, Place>> =
    PRIVACY_TWEAKS.map { it to Place(RemotePage.PRIVACY, R.string.privacy_more) } +
        TWEAK_SECTIONS.flatMap { (title, tweaks) -> tweaks.map { it to Place(RemotePage.TWEAKS, title) } } +
        SOUND_TWEAKS.map { it to Place(RemotePage.AUDIO, R.string.tweaks_sound) } +
        GESTURE_TWEAKS.map { it to Place(RemotePage.TWEAKS, R.string.tweaks_touch) }

val RemoteAction.place: Place
    get() = when (this) {
        RemoteAction.WAKE, RemoteAction.SLEEP, RemoteAction.UNLOCK, RemoteAction.LOCK, RemoteAction.SCREENSHOT ->
            Place(RemotePage.REMOTE, R.string.remote_card_screen)
        RemoteAction.HOME, RemoteAction.BACK, RemoteAction.NOTIFICATIONS, RemoteAction.CLOSE_PANELS ->
            Place(RemotePage.REMOTE, R.string.remote_card_navigation)
        RemoteAction.PLAY_PAUSE, RemoteAction.NEXT, RemoteAction.PREVIOUS, RemoteAction.VOLUME_UP, RemoteAction.VOLUME_DOWN -> MEDIA
        RemoteAction.END_BACKGROUND, RemoteAction.REFREEZE -> Place(RemotePage.APPS, R.string.remote_card_apps)
    }

val MEDIA = Place(RemotePage.AUDIO, R.string.remote_card_media)

/** Every [PowerAction] is on the same card, as in the app. */
val POWER = Place(RemotePage.TWEAKS, R.string.power_menu)
