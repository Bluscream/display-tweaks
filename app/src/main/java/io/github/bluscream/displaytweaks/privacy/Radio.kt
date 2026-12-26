package io.github.bluscream.displaytweaks.privacy

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.nfc.NfcAdapter
import io.github.bluscream.displaytweaks.privilege.Privileges

/** What Android switches off together with a [Policy], and doesn't switch on again when the policy is lifted. */
enum class Radio(val policy: Policy, private vararg val enable: String) {
    LOCATION(Policy.LOCATION, "cmd", "location", "set-location-enabled", "true"),
    BLUETOOTH(Policy.BLUETOOTH, "svc", "bluetooth", "enable"),
    NFC(Policy.NFC, "svc", "nfc", "enable"),
    ;

    fun isOn(context: Context): Boolean = when (this) {
        LOCATION -> context.getSystemService(LocationManager::class.java).isLocationEnabled
        // Not the bluetooth_on setting: that stays at 1 while a policy keeps the radio off.
        BLUETOOTH -> context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        NFC -> NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
    }

    /** Returns an error, or null once it is on. */
    fun switchOn(context: Context): String? {
        // Android applies a lifted restriction a moment later and ignores the command until then.
        repeat(ATTEMPTS) {
            Privileges.exec(*enable)
            Thread.sleep(PAUSE_MS)
            if (isOn(context)) return null
        }
        return "The block is lifted, but ${name.lowercase()} is still off. Switch it on in Android's settings."
    }

    companion object {
        private const val ATTEMPTS = 5
        private const val PAUSE_MS = 400L

        fun of(policy: Policy) = entries.firstOrNull { it.policy == policy }
    }
}
