package dev.plume

import android.content.Intent
import android.content.pm.PackageManager

private const val URI_GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

/**
 * What a Continue watching card opens. Any app can put a card in the TV's list, and Plume starts its link as itself,
 * so the link must not reach Plume's own private screens or pass on Plume's access to files. Null when it would, or there is no link.
 */
internal fun cardIntent(uri: String?, pm: PackageManager, ownPackage: String): Intent? {
    val intent = Intent.parseUri(uri ?: return null, Intent.URI_INTENT_SCHEME)
    intent.removeFlags(URI_GRANTS)
    if (intent.resolveActivity(pm)?.packageName == ownPackage) return null
    return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
