package dev.plume

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import dev.plume.cue.CueTimers

/** The backup alarm. The process can be new here, so [CueTimers.init] loads the state and ends what is due. */
// Keep the receiver name for pending alarms from earlier versions.
class IslandAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CueTimers.init(context)
        // Keep the process for a few seconds, so it is not killed while the timer's sound plays.
        val pending = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({ pending.finish() }, 5_000L)
    }
}
