package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.patch.bytecodePatch
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val hideSeenStatusPatch = bytecodePatch(
    name = "Hide seen status",
    description = "Adds a Privacy setting toggle to hide seen receipts.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, seenHooksPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_seen")
    }
}
