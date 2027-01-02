package io.github.bluscream.devicetweaks.ui

import io.github.bluscream.devicetweaks.privilege.BackendState
import org.junit.Assert.assertEquals
import org.junit.Test

class AccessStateTest {
    private fun AccessState.possible() = Right.entries.filter(::couldHave)
    private fun AccessState.given() = Right.entries.filter(::has)

    @Test
    fun `a device without anything offers nothing`() = assertEquals(emptyList<Right>(), AccessState().possible())

    @Test
    fun `a refused right is possible but not given`() {
        val access = AccessState(root = BackendState.NEEDS_PERMISSION, dhizuku = BackendState.NEEDS_PERMISSION)
        assertEquals(Right.entries, access.possible())
        assertEquals(emptyList<Right>(), access.given())
    }

    @Test
    fun `Shizuku that isn't running after a restart still counts as there`() {
        val access = AccessState(hasShizukuApp = true)
        assertEquals(listOf(Right.SHELL), access.possible())
        assertEquals(emptyList<Right>(), access.given())
    }

    @Test
    fun `Shizuku without root doesn't promise root`() =
        assertEquals(listOf(Right.SHELL), AccessState(shizuku = BackendState.READY).possible())

    @Test
    fun `Shizuku started as root gives both`() =
        assertEquals(listOf(Right.SHELL, Right.ROOT), AccessState(shizuku = BackendState.READY, shizukuIsRoot = true).given())

    @Test
    fun `a card only shows a lock for what can be allowed`() {
        val access = AccessState(shizuku = BackendState.READY, dhizuku = BackendState.NEEDS_PERMISSION)
        assertEquals(listOf(Right.OWNER), access.missing(Right.entries))
    }
}
