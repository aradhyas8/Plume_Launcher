package dev.plume.setup

import android.widget.FrameLayout
import dev.plume.MainActivity

internal enum class SetupAction {
    BEGIN, PREV_PHOTO, NEXT_PHOTO, CONTINUE, AGREE, NOT_NOW,
    OPEN_ACCESSIBILITY, OPEN_APP_INFO, NO_MENU, TRY_AGAIN, USE_SWITCH, SHOW_IT,
}

internal class SetupView(activity: MainActivity) : FrameLayout(activity) {
    var onAction: ((SetupAction) -> Unit)? = null
    fun render(stage: SetupStage, photo: SetupPhoto, device: SetupDevice) = Unit
    fun selectLaterButton(showIt: Boolean) = Unit
    fun focusFirst() = Unit
}
