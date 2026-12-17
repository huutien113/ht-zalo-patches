package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"

@Suppress("unused")
val hideFullscreenEffectsPatch = bytecodePatch(
    name = "Hide fullscreen effects",
    description = "Blocks fullscreen chat effects such as rain and party animations.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 5
                ) {
                    val params = m.parameterTypes
                    if (params[0].toString() == "Ljava/lang/String;" &&
                        params[1].toString() == "Ljava/lang/String;" &&
                        params[3].toString() == "Z" &&
                        params[4].toString() == "B" &&
                        methodHasAllStrings(m, listOf("/metadata")) == true &&
                        methodHasAllLiterals(m, listOf(-1L, 0L, 14L, 40L)) == true
                    ) {
                        targets.add(classDef to m)
                    }
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("HideFullscreenEffects target method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 5 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == pair.second.parameterTypes[2].toString() &&
                    m.parameterTypes[3].toString() == "Z" &&
                    m.parameterTypes[4].toString() == "B"
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("HideFullscreenEffects method ${m.definingClass}->${m.name} has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p1 .. p1}, $CHAT_TWEAKS_HELPER->shouldBlockFullscreenEffect(Ljava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :cont_fullscreen_fx
                        return-void
                        :cont_fullscreen_fx
                        """.trimIndent(),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }
        if (hookedCount == 0) {
            error("HideFullscreenEffects mutable method not found")
        }
    }
}
