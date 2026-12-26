package io.github.bluscream.displaytweaks.panic

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.bluscream.displaytweaks.automation.CommandReceiver

/** Lets apps and launchers that can only start activities panic. Shows nothing and hands over to the receiver. */
class PanicActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sendBroadcast(
            Intent(this, CommandReceiver::class.java).setAction(CommandReceiver.PANIC_ACTION)
                .putExtra("token", intent.getStringExtra("token")),
        )
        finish()
    }
}
