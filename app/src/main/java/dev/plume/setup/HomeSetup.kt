package dev.plume.setup

import android.content.pm.PackageManager

/** Whether the Google TV launcher package is active (not debloated or disabled). */
internal fun isGoogleTvLauncher(enabled: Boolean, setting: Int): Boolean =
    enabled && (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || setting == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
