package io.github.bluscream.displaytweaks.apps

import io.github.bluscream.displaytweaks.privilege.ExecResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An Android with one app. */
class FakeAccess(override var hasShell: Boolean = true, override var hasOwner: Boolean = false) : FreezeAccess {
    var disabled = false
    var hidden = false
    override fun isDisabled(app: String) = disabled
    override fun isHidden(app: String) = hidden
    override fun disable(app: String, on: Boolean) = ExecResult(if (hasShell) 0 else -1, "").also { if (hasShell) disabled = on }
    override fun hide(app: String, on: Boolean) {
        if (hasOwner) hidden = on
    }
}

class FreezerTest {
    @Test
    fun `icons only follow when the change worked`() {
        val changed = mutableListOf<String>()
        Freezer(FakeAccess(hasShell = true), onChange = changed::add).run {
            set("a", true)
            set("a", false)
        }
        Freezer(FakeAccess(hasShell = false), onChange = changed::add).set("b", true)
        assertEquals(listOf("a", "a"), changed)
    }

    @Test
    fun `the shell comes first and the owner stands in for it`() {
        val shell = FakeAccess(hasShell = true, hasOwner = true)
        assertNull(Freezer(shell).set("a", true))
        assertEquals(true to false, shell.disabled to shell.hidden)
        val owner = FakeAccess(hasShell = false, hasOwner = true)
        assertNull(Freezer(owner).set("a", true))
        assertEquals(false to true, owner.disabled to owner.hidden)
        assertNull(Freezer(owner).set("a", false))
        assertEquals(false, owner.hidden)
    }

    @Test
    fun `an app that is disabled and hidden needs both undone`() {
        val access = FakeAccess(hasShell = true, hasOwner = true).apply {
            disabled = true
            hidden = true
        }
        assertNull(Freezer(access).set("a", false))
        assertEquals(false to false, access.disabled to access.hidden)
    }

    @Test
    fun `what the current access can't undo is an error`() {
        val disabled = FakeAccess(hasShell = false, hasOwner = true).apply { disabled = true }
        assertNotNull(Freezer(disabled).set("a", false))
        val hidden = FakeAccess(hasShell = true, hasOwner = false).apply { hidden = true }
        assertNotNull(Freezer(hidden).set("a", false))
        assertNotNull(Freezer(FakeAccess(hasShell = false)).set("a", true))
    }

    @Test
    fun `what the device needs is never frozen but can be thawed`() {
        val access = FakeAccess()
        val freezer = Freezer(access, mayFreeze = { false })
        assertNotNull(freezer.set("a", true))
        assertEquals(false, access.disabled)
        access.disabled = true
        assertNull(freezer.set("a", false))
        assertEquals(false, access.disabled)
    }

    @Test
    fun `parts of Android are core and ordinary apps aren't`() {
        assertTrue(isCore("com.android.networkstack", 1073, isSystem = true, isPersistent = false))
        assertTrue(isCore("com.android.networkstack", 1_001_073, isSystem = true, isPersistent = false))
        assertTrue(isCore("com.oculus.systemdriver", 10_050, isSystem = true, isPersistent = true))
        assertTrue(isCore("com.android.providers.media", 10_060, isSystem = true, isPersistent = false))
        assertFalse(isCore("com.oculus.tv", 10_070, isSystem = true, isPersistent = false))
        assertFalse(isCore("a.game", 10_200, isSystem = false, isPersistent = true))
    }
}
