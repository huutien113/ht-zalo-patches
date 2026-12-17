package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodInvokesName
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"
private const val FLOW_TYPE = "Lkotlinx/coroutines/flow/Flow;"

@Suppress("unused")
val bypassConversationProtectionPatch = bytecodePatch(
    name = "Bypass conversation protection",
    description = "Bypasses conversation screenshot and recording protection.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targetClasses = ArrayList<ClassDef>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (m.returnType == FLOW_TYPE &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    methodInvokesName(m, "computeIfAbsent") == true
                ) {
                    targetClasses.add(classDef)
                    break
                }
            }
        }
        if (targetClasses.isEmpty() == true) {
            error("ConversationProtection Flow class not found")
        }

        var flowHooked = 0
        for (cls in targetClasses) {
            val mutCls = mutableClassDefBy(cls)
            for (m in mutCls.methods) {
                if (m.implementation == null) {
                    continue
                }
                if (m.returnType == FLOW_TYPE &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    methodInvokesName(m, "computeIfAbsent") == true
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("ConversationProtection Flow method ${m.definingClass}->${m.name} has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $CHAT_TWEAKS_HELPER->getFalseFlow()Ljava/lang/Object;
                        move-result-object v0
                        if-eqz v0, :cont_conv_flow
                        check-cast v0, $FLOW_TYPE
                        return-object v0
                        :cont_conv_flow
                        """.trimIndent(),
                    )
                    flowHooked = flowHooked + 1
                } else if (m.returnType == "Z" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;"
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("ConversationProtection predicate method ${m.definingClass}->${m.name} has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x0
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }
        if (flowHooked == 0) {
            error("ConversationProtection Flow method not hooked")
        }
    }
}
