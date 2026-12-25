package dev.plume

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.plume.update.dropSessions
import java.io.File

/** Allowed to start an activity from the background because the Home button service is bound. */
class Updated : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        File(c.cacheDir, ApkProvider.NAME).delete() // the downloaded update (see installUpdate)
        c.startActivity(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        dropSessions(c)
    }
}
