package dev.plume.calendar

import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.settings.showPage
import dev.plume.ui.dp
import dev.plume.wallpaper.lanAddress
import dev.plume.wallpaper.qrBitmap
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

/** Opens the QR code screen on the TV so the user can paste Google Calendar secret .ics URL(s) from their phone/laptop. */
internal fun MainActivity.calendarFromPhone(back: () -> Unit = { renderSettings(R.string.cal_connect) }) {
    val ip = lanAddress() ?: return toast(getString(R.string.connect_network))
    val address = InetAddress.getByName(ip)
    if (!address.isSiteLocalAddress) return toast(getString(R.string.connect_network))
    val active = AtomicBoolean(true)
    val transfer = try {
        CalendarTransfer(address, CalendarStore.urls(prefs)) { urls ->
            ui.post {
                if (!isDestroyed && active.get()) {
                    CalendarStore.saveUrls(prefs, urls)
                    CalendarStore.refresh(this, prefs, force = true)
                    toast(getString(R.string.cal_saved, urls.size))
                    back()
                }
            }
        }
    } catch (_: IOException) {
        return toast(getString(R.string.tmdb_phone_unavailable))
    }

    val top = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(context).apply {
            setImageBitmap(qrBitmap(transfer.url, dp(190), rounded = true))
            contentDescription = getString(R.string.cal_connect)
        }, LinearLayout.LayoutParams(dp(190), dp(190)))
        addView(label(getString(R.string.cal_scan, transfer.url), 13f).apply {
            maxLines = 5
            setPadding(dp(14), dp(10), dp(14), dp(6))
        })
    }
    showPage(
        getString(R.string.cal_connect),
        listOf(page(getString(R.string.cancel), action = back)),
        top = top,
        crumb = getString(R.string.cal_section),
        back = back,
    )
    pageExit = {
        active.set(false)
        transfer.stop()
    }
}

internal fun MainActivity.calendarReminderLabel(minutes: Int): String = when (minutes) {
    0 -> getString(R.string.off)
    30 -> getString(R.string.cal_rem_30m)
    60 -> getString(R.string.cal_rem_1h)
    120 -> getString(R.string.cal_rem_2h)
    1440 -> getString(R.string.cal_rem_24h)
    else -> getString(R.string.cal_in_min, minutes)
}
