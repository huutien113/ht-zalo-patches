package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val NORMAL_MSG_MODULE_VIEW_TYPE = "Lcom/zing/zalo/ui/moduleview/message/NormalMsgModuleView;"
private const val UI_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ui/UiTweaksHelper;"

@Suppress("unused")
val chatListIconTweaksPatch = bytecodePatch(
    name = "Chat list icon tweaks",
    description = "Adds UI settings to hide MyCloud/OA/mute icons and strip emojis in chat list.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("chat_list_icons")

        val mutCls = mutableClassDefBy(NORMAL_MSG_MODULE_VIEW_TYPE)
        var hookedCount = 0
        for (m in mutCls.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.name == "T" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p1}, $UI_HELPER_CLASS->onNormalMsgBindEnter(Ljava/lang/Object;Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $UI_HELPER_CLASS->onNormalMsgBindExit()V",
                )
                hookedCount = hookedCount + 1
            }
        }
        if (hookedCount == 0) {
            error("ChatListIconTweaks NormalMsgModuleView.T method not found")
        }
    }
}
