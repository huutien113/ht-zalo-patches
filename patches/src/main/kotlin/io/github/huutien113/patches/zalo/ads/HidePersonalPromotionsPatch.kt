package io.github.huutien113.patches.zalo.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val UI_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ui/UiTweaksHelper;"
private const val CONVERSATION_TYPE = "Lcom/zing/zalo/data/chat/model/tabmessage/Conversation;"

@Suppress("unused")
val hidePersonalPromotionsPatch = bytecodePatch(
    name = "Hide personal tab promotions",
    description = "Hides Business Account, ZCloud, and zStyle promos in the Personal tab and chat list.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_personal_promotions")
        val tabMeTargets = ArrayList<Pair<ClassDef, Method>>()
        val zStyleConvoTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (m.returnType == "Ljava/util/ArrayList;" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf("tab_me_promote_ba", "tab_me_saved_message", "tab_me_z_cloud"),
                    ) == true
                ) {
                    tabMeTargets.add(classDef to m)
                }

                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size >= 5 &&
                    m.parameterTypes.size <= 8 &&
                    methodHasAllStrings(m, listOf("ProfileManager: getContactProfileOrPutDefault uid invalid")) == true
                ) {
                    zStyleConvoTargets.add(classDef to m)
                }
            }
        }

        if (tabMeTargets.isEmpty() == true) {
            error("HidePersonalPromotions TabMe item list method not found")
        }
        var tabMeHooked = 0
        for (pair in tabMeTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "Ljava/util/ArrayList;" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    addBeforeAllObjectReturns(m) { reg ->
                        "invoke-static/range {v$reg .. v$reg}, $UI_HELPER_CLASS->filterPersonalPromotions(Ljava/util/ArrayList;)V"
                    }
                    tabMeHooked = tabMeHooked + 1
                }
            }
        }
        if (tabMeHooked == 0) {
            error("HidePersonalPromotions failed to hook TabMe item list")
        }

        if (zStyleConvoTargets.isEmpty() == true) {
            error("HidePersonalPromotions zStyle conversation insertion method not found")
        }
        var zStyleHooked = 0
        for (pair in zStyleConvoTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    var regOffset = 1
                    var convRegName: String? = null
                    for (param in m.parameterTypes) {
                        val pt = param.toString()
                        if (pt == CONVERSATION_TYPE) {
                            convRegName = "p$regOffset"
                            break
                        }
                        regOffset = regOffset + if (pt == "J" || pt == "D") 2 else 1
                    }
                    if (convRegName == null) {
                        error("Conversation parameter not found in ${m.definingClass}->${m.name}")
                    }
                    if (methodLocalCount(m) < 1) {
                        error("zStyle conversation method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {$convRegName .. $convRegName}, $UI_HELPER_CLASS->shouldHideZStyleConversation(Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_zstyle_convo
                        return-void
                        :continue_zstyle_convo
                        """.trimIndent(),
                    )
                    zStyleHooked = zStyleHooked + 1
                }
            }
        }
        if (zStyleHooked == 0) {
            error("HidePersonalPromotions failed to hook zStyle conversation insertion")
        }
    }
}
