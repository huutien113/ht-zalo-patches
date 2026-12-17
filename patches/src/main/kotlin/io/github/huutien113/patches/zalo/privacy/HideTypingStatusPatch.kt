package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.patch.bytecodePatch
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val hideTypingStatusPatch = bytecodePatch(
    name = "Hide typing status",
    description = "Adds a Privacy setting toggle to hide typing indicators in 1-1 and group chats.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, typingHooksPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_typing")
    }
}
