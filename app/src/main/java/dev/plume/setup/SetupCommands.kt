package dev.plume.setup

internal fun appopsRestricted(pkg: String) = "adb shell appops set $pkg ACCESS_RESTRICTED_SETTINGS allow"
internal fun grantWriteSecure(pkg: String) = "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"
internal fun setupAdbLines(pkg: String) = listOf(appopsRestricted(pkg), grantWriteSecure(pkg))
