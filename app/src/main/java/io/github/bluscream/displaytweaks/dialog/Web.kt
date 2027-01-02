package io.github.bluscream.displaytweaks.dialog

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

private const val TAG = "DialogWeb"
private const val TIMEOUT_MILLIS = 10_000
private const val MAX_IMAGE_BYTES = 5_000_000
private const val MAX_IMAGE_PIXELS = 1200

/** Null when there is more than [most], instead of a part of it. */
fun InputStream.readAtMost(most: Int): ByteArray? {
    val all = ByteArrayOutputStream()
    val part = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(part)
        if (count < 0) return all.toByteArray()
        if (all.size() + count > most) return null
        all.write(part, 0, count)
    }
}

/** Requests to hosts that the user allowed. Redirects aren't followed, because they could lead anywhere else. Blocks. */
object Web {
    private fun <T> open(url: String, use: (HttpURLConnection) -> T): T {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        return try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            use(connection)
        } finally {
            connection.disconnect()
        }
    }

    /** Returns an error, or null on success. */
    fun post(url: String, json: String): String? = try {
        open(url) { connection ->
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(json.toByteArray()) }
            if (connection.responseCode in 200..299) null else "HTTP ${connection.responseCode}"
        }
    } catch (e: Exception) {
        // Whatever it is, it must not end the app. Without the address, which may be as good as a password.
        e.javaClass.simpleName
    }

    /** Null when it can't be loaded; the window is useful without it. */
    fun image(url: String): Bitmap? = try {
        open(url) { connection ->
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@open null
            connection.inputStream.use { it.readAtMost(MAX_IMAGE_BYTES) }?.let(::decode)
        }
    } catch (e: Exception) {
        Log.i(TAG, "No picture: ${e.javaClass.simpleName}")
        null
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var step = 1
        while (maxOf(size.outWidth, size.outHeight) / step > MAX_IMAGE_PIXELS) step *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = step })
    }
}
