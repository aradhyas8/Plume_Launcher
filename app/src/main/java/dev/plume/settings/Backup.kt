package dev.plume.settings

import android.provider.Settings
import android.view.View
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.ui.label
import dev.plume.home.loadApps
import dev.plume.theme.themePacks

internal fun MainActivity.showBackup() {
    showPage(getString(R.string.backup), listOf(
        page(getString(R.string.save_settings), "") {
            unlock(back = { showBackup() }) {
                if (settingsScrim.visibility != View.VISIBLE) showPanel()
                transferSettings(false)
            }
        },
        page(getString(R.string.load_settings), "") { confirmLoadSettings() },
    ), top = label(getString(R.string.help_settings_transfer), 14f, look).apply { maxLines = 6; ellipsize = null }) {
        renderSettings(R.string.backup)
    }
}

internal fun MainActivity.confirmLoadSettings() = unlock(back = { showBackup() }) {
    if (settingsScrim.visibility != View.VISIBLE) showPanel()
    val path = try { SettingsTransfer.file(this).path } catch (e: Exception) {
        toast(getString(R.string.settings_transfer_failed), long = true)
        return@unlock
    }
    showPage(getString(R.string.load_settings), listOf(
        page(getString(R.string.load_settings), "") { transferSettings(true) },
        page(getString(R.string.cancel), "") { showBackup() },
    ), top = label(getString(R.string.settings_load_warning, path), 14f, look).apply { maxLines = 12; ellipsize = null }) {
        showBackup()
    }
}

internal fun MainActivity.transferSettings(load: Boolean) {
    if (transferringSettings) return
    transferringSettings = true
    val snapshot = prefs.all
    io.execute {
        val result = runCatching {
            val file = SettingsTransfer.file(this)
            val list = loadApps(packageManager, packageName)
            val extras = list.filter { it.extra }.map { it.pkg }.toSet()
            val packs = themePacks(assets.list("themes")?.toList().orEmpty()) { id ->
                assets.open("themes/$id/theme.json").use { it.readBytes() }
            }.filter { it.valid }.map { it.id }.toSet()
            if (load) SettingsTransfer.restore(prefs, SettingsTransfer.load(file), extras, packs)
            else SettingsTransfer.save(file, snapshot + mapOf("row_extras" to extras, "row_apps" to list.map { it.pkg }.toSet()))
            file.path
        }
        ui.post {
            transferringSettings = false
            if (isDestroyed) return@post
            result.onSuccess { path ->
                if (load) {
                    prefs.edit().remove("reopen_settings").remove("return_settings").remove("return_dream").apply()
                    rebuildHome()
                    closeLauncherSettings()
                } else showPage(getString(R.string.save_settings), listOf(
                    page(getString(R.string.done), "") { showBackup() },
                ), top = label(getString(R.string.settings_saved, path), 14f, look).apply { maxLines = 12; ellipsize = null }) {
                    showBackup()
                }
            }.onFailure { e ->
                android.util.Log.w("Plume", "Settings transfer failed", e)
                toast(getString(R.string.settings_transfer_failed), long = true)
            }
        }
    }
}
