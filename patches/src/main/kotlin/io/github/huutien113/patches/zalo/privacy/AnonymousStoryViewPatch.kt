package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.patch.bytecodePatch
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val anonymousStoryViewPatch = bytecodePatch(
    name = "Anonymous story view",
    description = "Adds a Privacy setting toggle to view stories anonymously.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, storyHooksPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("anonymous_story")
    }
}
