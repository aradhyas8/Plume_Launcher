package dev.plume.home

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.settings.restoreSettingsFocus
import dev.plume.theme.Component
import dev.plume.ui.SnapScrollView

/**
 * A focus target that survives a rebuild: the component's name and a key inside it (an app's tag, a card's
 * [cardKey], a top-bar icon's key, "title" or "cue"). Strings only, so a saved ref never holds a view.
 */
internal data class HomeRef(val group: String, val key: String)

/** The group of a theme's own control or list item; its key is the view's themePart tag. */
internal const val PART_GROUP = "part"

/** The scroll a layout keeps: a horizontal scroller keeps only X, a vertical one only Y (§2.6 isolation). */
internal fun restoredScroll(x: Int, y: Int, horizontal: Boolean): Pair<Int, Int> =
    if (horizontal) x.coerceAtLeast(0) to 0 else 0 to y.coerceAtLeast(0)

/** The component and key [v] belongs to, or null when it is not a Home view (a settings row, a dialog…). */
internal fun MainActivity.focusRef(v: View?): HomeRef? {
    v ?: return null
    if (parts != null) (v.getTag(R.id.themePart) as? String)?.let { return HomeRef(PART_GROUP, it) }
    var up: View? = v
    while (up != null) {
        if (up === isl.cue) return HomeRef(Component.CUE.storedName, "cue")
        up = up.parent as? View
    }
    if (v === homeCards.title) return HomeRef(Component.CARDS.storedName, "title")
    if (v.parent === homeApps.host) return focusKey(v)?.let { HomeRef(Component.APPS.storedName, it) }
    if (v.getTag(R.id.watchRow) is Prog) return focusKey(v)?.let { HomeRef(Component.CARDS.storedName, it) }
    if (v.parent === layout.topBar) return TopRow.TOP_KEYS[v.id]?.let { HomeRef(Component.TOP_BAR.storedName, it) }
    return null
}

/** The view [ref] names in this layout, building cards up to it; null when it left the rows. */
internal fun MainActivity.homeViewFor(ref: HomeRef?): View? = ref?.let {
    when (it.group) {
        Component.APPS.storedName -> homeApps.viewFor(it.key)
        Component.CARDS.storedName -> if (it.key == "title")
            homeCards.title?.takeIf { view -> view.isFocusable && view.isShown } else homeCards.viewFor(it.key)
        Component.TOP_BAR.storedName ->
            layout.topIcons.entries.firstOrNull { entry -> TopRow.TOP_KEYS[entry.key] == it.key }?.value
        Component.CUE.storedName -> isl.cue.takeIf { view -> view.isShown }
        PART_GROUP -> parts?.let { own -> partView(own, it.key) }
        else -> null
    }
}

/**
 * Applies the saved apps scroll, independently of focus: a recreate that saved no focus ref (focus was
 * in All apps, say) must not drop it. Waits until the tiles exist; AppRow calls it again from renderApps,
 * which is where a late (appsDirty) fill lands.
 */
internal fun MainActivity.restoreAppScroll() {
    if (!pendingAppScroll || (homeApps.host?.childCount ?: 0) == 0) return
    val scroll = layout.appScroll ?: return
    val horizontal = scroll is HorizontalScrollView
    // Before the first layout the scroller and its child are unmeasured, and both HorizontalScrollView
    // and ScrollView clamp scrollTo against that empty range, dropping the offset. Wait for a measured
    // viewport instead of clearing the pending flag.
    val child = (scroll as? ViewGroup)?.getChildAt(0)
    val measured = if (horizontal) scroll.width > 0 && (child?.width ?: 0) > 0
        else scroll.height > 0 && (child?.height ?: 0) > 0
    if (!measured) {
        scroll.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, left: Int, top: Int, right: Int, bottom: Int,
                oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int,
            ) {
                v.removeOnLayoutChangeListener(this)
                restoreAppScroll()
            }
        })
        return
    }
    pendingAppScroll = false
    val (appX, appY) = restoredScroll(pendingAppScrollX, pendingAppScrollY, horizontal)
    scroll.scrollTo(appX, appY)
    // A saved offset from another density, or one landing before the focused tile was reattached, can leave
    // the restored app outside the new viewport. Keep the saved offset when valid and only nudge it to reveal
    // the app that recreation is restoring focus to.
    val target = pendingHomeRef?.takeIf { it.group == Component.APPS.storedName }?.let { homeViewFor(it) }
    revealAppView(scroll, target)
}

/** Scrolls [target] inside the padded viewport of [scroll], the same way focus scrolling would. */
private fun revealAppView(scroll: View, target: View?) {
    val content = (scroll as? ViewGroup)?.getChildAt(0) as? ViewGroup ?: return
    target ?: return
    var node: View? = target
    while (node != null && node !== content) node = node.parent as? View
    if (node !== content) return
    val rect = Rect()
    target.getDrawingRect(rect)
    content.offsetDescendantRectToMyCoords(target, rect)
    scroll.requestChildRectangleOnScreen(content, rect, true)
}

/**
 * Applies the saved cards scroll, independently of focus: the cards load asynchronously, so this waits
 * until they have been populated and posts the scroll past their layout instead of clamping it to zero
 * against an empty row. WatchRow calls it again from showWatchNext.
 */
internal fun MainActivity.restoreCardScroll() {
    if (!pendingCardScroll || homeCards.watchKey == null) return
    pendingCardScroll = false
    if ((layout.watchScroll as? SnapScrollView)?.follow == false) return // the carousel and layers place themselves from the selection
    val (cardX, cardY) = restoredScroll(pendingCardScrollX, pendingCardScrollY, layout.watchScroll is HorizontalScrollView)
    layout.watchScroll?.post { layout.watchScroll?.scrollTo(cardX, cardY) }
}

/**
 * Applies the pending [pendingHomeRef] and the apps scroll, then clears it. A cards ref waits until the
 * cards have loaded (WatchRow calls this again from showWatchNext); every other ref resolves at once.
 * While an overlay owns focus, the resolved view becomes the panel's way back instead of stealing focus.
 */
internal fun MainActivity.restoreHomeRef() {
    restoreAppScroll()
    restoreCardScroll()
    if (settingsScrim.visibility == View.VISIBLE) restoreSettingsFocus()
    val ref = pendingHomeRef ?: return if (startFocus()) Unit else firstPartFocus()
    if (ref.group == Component.CARDS.storedName && homeCards.watchKey == null) return
    pendingHomeRef = null
    // A revealed "down" cards row is hidden again in a fresh layout: show it before its card can take focus.
    if (ref.group == Component.CARDS.storedName && homeCards.overlay && homeCards.rowShow() == "down") {
        homeCards.rowOut = true
        homeCards.placeRow(animate = false)
    }
    val view = homeViewFor(ref)
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE) {
        if (view != null) panelFrom = view
        return
    }
    val target = homeFallback(view)
    val focused = target?.requestFocus() ?: false
    if (!focused) pendingHomeRef = ref // views not attached/shown yet: retry at the next hook
    else if (ref.group == Component.APPS.storedName) layout.appScroll?.let { revealAppView(it, target) }
}

/**
 * A theme with only its own controls has no tile that takes the first focus, and Android's pick is the first view it
 * finds: with nothing focused on Home, put focus on the theme's first control (or list item). Only for themes with parts.
 */
private fun MainActivity.firstPartFocus() {
    if (parts == null || currentFocus != null || settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE) return
    homeFallback(null)?.requestFocus()
}

/** What the first focus does about the `start` a theme names. */
internal enum class StartStep {
    /** Focus goes there. */
    GO,
    /** It is not there yet (shows and apps load late): the usual order for now, and it is asked again. */
    WAIT,
    /** No such wish, or the user already moved: the usual order. */
    USUAL,
}

/** [there]: whether the start has a view to focus. [keyed]: whether a key was pressed since Home started. */
internal fun startStep(start: String?, there: Boolean, keyed: Boolean): StartStep = when {
    start == null || keyed -> StartStep.USUAL
    there -> StartStep.GO
    else -> StartStep.WAIT
}

/** The first view of what the theme's `start` names; null when it is missing, hidden or empty. */
internal fun MainActivity.startView(): View? {
    val id = homePack.start ?: return null
    val v = when (id) {
        component(Component.APPS)?.name -> homeApps.first()
        // The row is asked first: it knows whether its shows are on Home at all.
        component(Component.CARDS)?.name -> homeCards.first()?.let { homeCards.watchList.firstOrNull() }?.let { homeCards.viewFor(cardKey(it)) }
        component(Component.TOP_BAR)?.name -> homeTop.first()
        component(Component.CUE)?.name -> isl.cue
        else -> parts?.let { own -> partView(own, id) ?: own.lists.firstOrNull { it.key == id }?.first() }
    }
    return v?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable && parts?.takesFocus(it) != false }
}

/** Puts the first focus where the theme wants it, as soon as that is there; false when it did not. */
internal fun MainActivity.startFocus(): Boolean {
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE) return false
    val v = if (startWaits) startView() else null
    if (startStep(homePack.start, v != null, keyed = !startWaits) != StartStep.GO || !v!!.requestFocus()) return false
    startWaits = false
    return true
}
