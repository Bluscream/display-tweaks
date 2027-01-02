package io.github.bluscream.displaytweaks.safety

import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.display.Borders
import io.github.bluscream.displaytweaks.display.Overrides
import io.github.bluscream.displaytweaks.display.Rotation
import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.display.bordersCommand
import io.github.bluscream.displaytweaks.display.restoreCommand
import io.github.bluscream.displaytweaks.display.rotationCommand
import io.github.bluscream.displaytweaks.light.ColorCorrection
import io.github.bluscream.displaytweaks.light.LightState
import io.github.bluscream.displaytweaks.overlay.Effects
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.hueColor
import io.github.bluscream.displaytweaks.overlay.tintLayer
import io.github.bluscream.displaytweaks.overlay.visibleCentreOffset
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.vr.FakePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardedSettingsTest {
    private val dim = SettingKey("secure", "dim")
    private val level = SettingKey("secure", "level")
    private val light = LightState(
        brightness = 0.5f, auto = false, extraDim = false, extraDimLevel = 50, nightLight = false, nightLightKelvin = 3000,
        inverted = false, correction = ColorCorrection.OFF,
    )

    @Test
    fun `states survive being written down`() {
        listOf(Overrides(null, null), Overrides(ScreenSize(720, 1560), 280), Overrides(null, 300)).forEach {
            assertEquals(it, overridesFrom(it.toText()))
        }
        val rows = rowsToText(listOf(dim, level), mapOf(dim to "1"))
        assertEquals(mapOf(dim to "1", level to null), rowsFrom(rows))
        assertEquals("settings put secure dim \"1\"; settings delete secure level", rowsCommand(rows))
    }

    @Test
    fun `no command breaks out of the quotes of the timer`() {
        val commands = listOf(
            restoreCommand(Overrides(ScreenSize(720, 1560), null)),
            rotationCommand(Rotation(90, forced = true, ignoringApps = true)),
            bordersCommand(Borders(1, 2, 3, 4), ScreenSize(720, 1560)),
            rowsCommand("secure/dim=1"),
        )
        commands.forEach { assertFalse(it, '\'' in it) }
    }

    @Test
    fun `an overlay goes back to what was saved, not to where the finger passed`() {
        val prefs = FakePreferences()
        val store = EffectsStore(prefs)
        store.update { it.copy(darkPercent = 20, zoomPercent = 5) }
        val tint = GuardedEffects("tint", lazy { store }, { listOf(darkPercent.toFloat(), whitePercent.toFloat()) }, { (dark, white) ->
            copy(darkPercent = dark.toInt(), whitePercent = white.toInt())
        })
        store.preview { it.copy(darkPercent = 60) }
        val saved = tint.read()
        store.update { it.copy(darkPercent = 90) }
        assertEquals(90, EffectsStore(prefs).effects.value.darkPercent)
        tint.restore(saved)
        assertEquals(Effects(darkPercent = 20, zoomPercent = 5), EffectsStore(prefs).effects.value)
    }

    @Test
    fun `a slider that was never let go leaves nothing behind`() {
        val store = EffectsStore(FakePreferences())
        store.preview { it.copy(darkPercent = 90) }
        store.endPreview()
        assertEquals(0, store.effects.value.darkPercent)
    }

    @Test
    fun `everything that darkens counts together`() {
        fun dark(percent: Int) = Effects(darkPercent = percent)
        val normal = visibleLight(light, dark(0))
        assertFalse(isTooDark(normal, visibleLight(light, dark(70))))
        assertTrue(isTooDark(normal, visibleLight(light, dark(90))))
        assertTrue(isTooDark(normal, visibleLight(light.copy(extraDim = true, brightness = 0f), dark(50))))
        // Brighter than before is never a risk, however dark it still is.
        assertFalse(isTooDark(visibleLight(light, dark(90)), visibleLight(light, dark(85))))
        assertFalse(isTooDark(normal, visibleLight(light.copy(brightness = 0f), dark(0))))
    }

    @Test
    fun `only colours and turns that can hide something ask`() {
        assertFalse(isRisky(ColorAdjustment(saturation = 0f, contrast = 1.2f)))
        assertTrue(isRisky(ColorAdjustment(red = 0.2f)))
        assertTrue(isRisky(ColorAdjustment(contrast = 0.5f)))
        assertTrue(isRisky(Rotation(), Rotation(180)))
        assertFalse(isRisky(Rotation(180), Rotation()))
        // Some tablets do this from the start.
        assertFalse(isRisky(Rotation(90, ignoringApps = true), Rotation(ignoringApps = true)))
    }

    @Test
    fun `the question stands in the middle of what a zoom shows`() {
        assertEquals(0, visibleCentreOffset(1000, 0.1f, 0.1f))
        assertEquals(100, visibleCentreOffset(1000, 0.2f, 0f))
        assertEquals(-100, visibleCentreOffset(1000, 0f, 0.2f))
    }

    @Test
    fun `the lock button stays until the key has worked`() {
        val chosen = Effects(unlockKey = 24, floatingButton = false)
        assertTrue(chosen.showsButton)
        assertFalse(chosen.copy(provenKey = 24).showsButton)
        assertTrue(chosen.copy(provenKey = 24, unlockKey = 25).showsButton)
    }

    @Test
    fun `layers add up to one that looks the same`() {
        assertEquals(null, tintLayer(Effects(filterHue = 120)))
        assertEquals(listOf(0.5f, 0f, 0f, 0f), tintLayer(Effects(darkPercent = 50)))
        assertEquals(listOf(0.5f, 1f, 1f, 1f), tintLayer(Effects(whitePercent = 50)))
        assertEquals(listOf(0.4f, 0f, 1f, 0f), tintLayer(Effects(filterPercent = 40, filterHue = 120)))
        // A white pixel below both: half dark first, then half red on top.
        val (opacity, red, green) = tintLayer(Effects(darkPercent = 50, filterPercent = 50))!!
        assertEquals(0.75f, 1 - (1 - opacity) * 1f, 0.001f)
        assertEquals(0.5f + 0.25f, opacity * red + (1 - opacity), 0.001f)
        assertEquals(0.25f, opacity * green + (1 - opacity), 0.001f)
    }

    @Test
    fun `the colour wheel has red, yellow, green and blue where everyone expects them`() {
        assertEquals(listOf(1f, 0f, 0f), hueColor(0))
        assertEquals(listOf(1f, 1f, 0f), hueColor(60))
        assertEquals(listOf(0f, 1f, 0f), hueColor(120))
        assertEquals(listOf(0f, 0f, 1f), hueColor(240))
        assertEquals(listOf(1f, 0f, 0.5f), hueColor(330))
        assertTrue(isTooCovered(Effects(filterPercent = 70)))
        assertFalse(isTooCovered(Effects(filterPercent = 30)))
    }
}
