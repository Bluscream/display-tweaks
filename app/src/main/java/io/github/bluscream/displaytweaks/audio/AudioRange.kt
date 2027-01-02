package io.github.bluscream.displaytweaks.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.bluscream.displaytweaks.privilege.Privileges
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** In decibels, added to whatever volume is set. */
const val QUIETEST_GAIN = -40
const val USUAL_BOOST = 6
const val LOUDEST_BOOST = 12

/** Alarms could be missed below this. */
const val VERY_QUIET = -20

fun gainFactor(decibels: Int): Float = 10f.pow(decibels / 20f)

/** The number in the answer of `service call`, which prints the bits of a float: "Parcel(00000000 3f800000 '...')". */
fun parseVolume(answer: String): Float? =
    Regex("""Parcel\(\s*(?:0x[0-9a-f]+:\s*)?0{8} ([0-9a-f]{8})""").find(answer)?.groupValues?.get(1)?.let { Float.fromBits(it.toLong(16).toInt()) }

/** The decibels that a master volume of [factor] takes away. */
fun gainOf(factor: Float): Int = if (factor <= 0f) QUIETEST_GAIN else (20 * log10(factor)).roundToInt().coerceIn(QUIETEST_GAIN, 0)

/**
 * Goes beyond Android's volume in both directions. Quieter is the master volume of Android's mixer, which only a shell may
 * change and which covers all sound. Louder is an effect on everything that is mixed, with a limiter against the worst
 * distortion; it belongs to this process and ends with it. Never both, because they get in each other's way. Blocks.
 */
class AudioRange private constructor(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var effect: DynamicsProcessing? = null
    private val mutableProblem = MutableStateFlow<String?>(null)

    /** Why the boost may do nothing, or null. */
    val problem = mutableProblem.asStateFlow()

    private val outputs = object : AudioDeviceCallback() {
        /** What was fine on the speaker can hurt on headphones. */
        override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) {
            if (added.any { it.isSink && it.type !in BUILT_IN }) synchronized(this@AudioRange) { release() }
        }
    }

    /** What is set now, also by others, or null when it can't be read. */
    fun read(): Int? = synchronized(this) {
        effect?.let { return it.getInputGainByChannelIndex(0).roundToInt() }
        masterVolume()?.let(::gainOf)
    }

    /** Returns an error, or null on success. */
    fun set(decibels: Int): String? = synchronized(this) {
        val master = setMaster(gainFactor(decibels.coerceIn(QUIETEST_GAIN, 0)))
        if (decibels <= 0) {
            release()
            return master
        }
        // Without a shell the master volume can't have been changed by this app either.
        boost(decibels.coerceAtMost(LOUDEST_BOOST))
    }

    private fun boost(decibels: Int): String? = try {
        val running = effect ?: create().also {
            effect = it
            // Once registered, it reports everything that is there already.
            known = false
            audio.registerAudioDeviceCallback(skipFirst, Handler(Looper.getMainLooper()))
        }
        running.setInputGainAllChannelsTo(decibels.toFloat())
        running.enabled = true
        mutableProblem.value = if (running.hasControl()) null else "Another equaliser is in control, so the boost may not work."
        null
    } catch (e: RuntimeException) {
        Log.w("AudioRange", "No effect on the mixed sound", e)
        release()
        "This device doesn't allow a boost: ${e.message}"
    }

    private var known = false
    private val skipFirst = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) {
            if (known) outputs.onAudioDevicesAdded(added)
            known = true
        }
    }

    private fun create() = DynamicsProcessing(
        0, ALL_SOUND,
        DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, CHANNELS, false, 0, false, 0, false, 0, true)
            .setPreferredFrameDuration(FRAME_MILLIS)
            .setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, ATTACK_MILLIS, RELEASE_MILLIS, RATIO, THRESHOLD, 0f))
            .build(),
    )

    private fun release() {
        effect?.let {
            audio.unregisterAudioDeviceCallback(skipFirst)
            it.release()
        }
        effect = null
        mutableProblem.value = null
    }

    private fun masterVolume(): Float? = parseVolume(Privileges.exec("service", "call", MIXER, READ).output)

    private fun setMaster(factor: Float): String? {
        if (factor == 1f && (Privileges.active() == null || masterVolume() == 1f)) return null
        Privileges.exec("service", "call", MIXER, WRITE, "f", factor.toString())
        val now = masterVolume() ?: return "The volume can't be read."
        return if (gainOf(now) == gainOf(factor)) null else "Android didn't accept the volume."
    }

    companion object {
        /** The session that stands for everything that is mixed together. */
        private const val ALL_SOUND = 0
        private const val CHANNELS = 2
        private const val FRAME_MILLIS = 10f
        private const val ATTACK_MILLIS = 1f
        private const val RELEASE_MILLIS = 60f
        private const val RATIO = 10f

        /** Early, because the limiter looks at the average and not at single peaks. */
        private const val THRESHOLD = -10f
        private const val MIXER = "media.audio_flinger"

        // The numbers of masterVolume() and setMasterVolume() in Android's IAudioFlingerService, the same from 14 to 17.
        private const val READ = "9"
        private const val WRITE = "7"
        private val BUILT_IN = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_REMOTE_SUBMIX,
        )

        @Volatile
        private var instance: AudioRange? = null

        fun of(context: Context): AudioRange = instance ?: synchronized(this) {
            instance ?: AudioRange(context.applicationContext).also { instance = it }
        }
    }
}
