package io.github.bluscream.displaytweaks.color

/** What the user sets. 1.0 is neutral everywhere. */
data class ColorAdjustment(
    val gain: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val red: Float = 1f,
    val green: Float = 1f,
    val blue: Float = 1f,
)

// Rec. 709 luma weights: desaturating keeps perceived brightness.
private val LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

/**
 * The 4x4 matrix for [this], in column-major order: element `[input * 4 + output]`, with the constant
 * offsets in elements 12 to 14. Saturation is applied first, then contrast around mid-grey, then gain.
 */
fun ColorAdjustment.toMatrix(): FloatArray {
    val channel = floatArrayOf(red, green, blue)
    val matrix = FloatArray(16)
    for (output in 0..2) {
        val scale = contrast * gain * channel[output]
        for (input in 0..2) {
            val identity = if (input == output) saturation else 0f
            matrix[input * 4 + output] = scale * ((1 - saturation) * LUMA[input] + identity)
        }
        matrix[12 + output] = 0.5f * (1 - contrast) * gain * channel[output]
    }
    matrix[15] = 1f
    return matrix
}
