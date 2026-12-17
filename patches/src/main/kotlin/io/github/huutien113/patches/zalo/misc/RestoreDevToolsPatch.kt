package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings

private const val ABOUT_VIEW_TYPE = "Lcom/zing/zalo/ui/settings/AboutView;"
private const val UI_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ui/UiTweaksHelper;"

@Suppress("unused")
val restoreDevToolsPatch = bytecodePatch(
    name = "Restore DevTools menu",
    description = "Restores and enables hidden developer tools options in About Zalo.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val mutCls = mutableClassDefBy(ABOUT_VIEW_TYPE)
        var hookedCount = 0
        for (m in mutCls.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.implementation != null &&
                methodHasAllStrings(m, listOf("Missing required view with ID: ")) == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $UI_HELPER_CLASS->onAboutInflateEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllObjectReturns(m) { reg ->
                    "invoke-static/range {v$reg .. v$reg}, $UI_HELPER_CLASS->onAboutInflateExit(Landroid/view/View;)V"
                }
                hookedCount = hookedCount + 1
            }
        }
        if (hookedCount == 0) {
            error("RestoreDevTools target method not found on AboutView")
        }
    }
}
