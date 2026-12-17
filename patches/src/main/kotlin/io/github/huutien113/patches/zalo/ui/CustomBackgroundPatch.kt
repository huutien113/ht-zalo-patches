package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val MAIN_TAB_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/MainTabView;"
private const val CUSTOM_BACKGROUND_HELPER = "Lio/github/huutien113/extension/zalo/ui/CustomBackgroundHelper;"

@Suppress("unused")
val customBackgroundPatch = bytecodePatch(
    name = "Custom background",
    description = "Adds customizable background image, opacity, and blur on the main screen.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, activityResultHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("custom_background")

        val mainTabMutable = mutableClassDefBy(MAIN_TAB_VIEW_TYPE)
        var hooked = false
        for (m in mainTabMutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                m.parameterTypes[1].toString() == "Landroid/view/ViewGroup;" &&
                m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                m.implementation != null &&
                methodHasAllStrings(m, listOf("onCreateView")) == true
            ) {
                addBeforeAllObjectReturns(m) { reg ->
                    if (reg <= 15) {
                        "invoke-static {v$reg}, $CUSTOM_BACKGROUND_HELPER->onMainTabViewCreated(Landroid/view/View;)V"
                    } else {
                        "invoke-static/range {v$reg .. v$reg}, $CUSTOM_BACKGROUND_HELPER->onMainTabViewCreated(Landroid/view/View;)V"
                    }
                }
                hooked = true
            }
        }
        if (hooked == false) {
            error("CustomBackground MainTabView.onCreateView target not found")
        }
    }
}
