package dev.plume.settings

import android.view.View
import dev.plume.MainActivity
import dev.plume.MainActivity.RowStyle
import dev.plume.R
import dev.plume.ui.dp
import dev.plume.ui.label
import dev.plume.update.readingRow

/** The licence texts in assets/licences, each with what it covers. CREDITS.md has the full list of sources. */
internal val LICENCES = listOf(
    Triple("gpl-3.0", "GNU GPL 3.0", R.string.licence_gpl),
    Triple("apache-2.0", "Apache 2.0", R.string.licence_apache),
    Triple("ofl-1.1", "SIL Open Font License 1.1", R.string.licence_ofl),
)

/** Plume's licence, where its source is, and the licences of the parts other people made. [at]: the row to focus. */
internal fun MainActivity.showLicences(at: Int = 0) {
    showPage(getString(R.string.licences), LICENCES.mapIndexed { i, (_, name, _) -> page(name, "›") { showLicence(i) } }, at,
        styles = LICENCES.map { RowStyle(sub = getString(it.third)) },
        top = label(getString(R.string.licences_note, "github.com/${MainActivity.REPO}"), 14f, look).apply {
            maxLines = 8
            ellipsize = null
            setPadding(dp(16), 0, dp(16), dp(12)) // in line with the page title and the rows
        }) {
        renderSettings(R.string.licences)
    }
}

private fun MainActivity.showLicence(i: Int) {
    val (file, name, _) = LICENCES[i]
    val rows = licenceParagraphs(assets.open("licences/$file.txt").use { it.readBytes().decodeToString() }).map(::readingRow)
    showPage(name, emptyList()) { showLicences(i) }
    rows.forEach { it.id = View.generateViewId(); settingsList.addView(it) }
    rows.first().let { it.nextFocusUpId = it.id; it.requestFocus() }
    rows.last().let { it.nextFocusDownId = it.id }
}

/** The file breaks its lines for an 80-column screen: joins them again, one string for each paragraph. */
internal fun licenceParagraphs(text: String): List<String> =
    text.split(Regex("\\r?\\n\\s*\\n")).map { it.trim(' ', '\r', '\n', '-').replace(Regex("-{5,}"), "").replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
