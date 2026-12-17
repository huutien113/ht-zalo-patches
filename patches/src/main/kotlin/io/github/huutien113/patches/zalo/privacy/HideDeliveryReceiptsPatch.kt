package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.patch.bytecodePatch
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val hideDeliveryReceiptsPatch = bytecodePatch(
    name = "Hide delivery receipts",
    description = "Adds a Privacy setting toggle to block delivery receipts.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, deliveryHooksPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_delivery")
    }
}
