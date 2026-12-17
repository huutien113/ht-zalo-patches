package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"
private const val CHAT_ROW_TYPE = "Lcom/zing/zalo/ui/chat/chatrow/ChatRow;"

@Suppress("unused")
val hideQuickHeartPatch = bytecodePatch(
    name = "Hide quick heart",
    description = "Adds a setting toggle to hide the quick heart reaction button next to chat messages.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_quick_heart")

        val chatRowMutable = mutableClassDefBy(CHAT_ROW_TYPE)
        var hookedCount = 0
        for (m in chatRowMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.name == "I" &&
                m.returnType == "Z" &&
                m.parameterTypes.size == 2
            ) {
                if (methodLocalCount(m) < 1) {
                    error("ChatRow.I has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_quick_heart",
                    """
                    invoke-static {}, $CHAT_TWEAKS_HELPER->shouldHideQuickHeart()Z
                    move-result v0
                    if-eqz v0, :cont_quick_heart
                    const/4 v0, 0x0
                    return v0
                    """.trimIndent(),
                )
                hookedCount = hookedCount + 1
            }
        }
        if (hookedCount == 0) {
            error("ChatRow.I(2 params) boolean method not found")
        }
    }
}
