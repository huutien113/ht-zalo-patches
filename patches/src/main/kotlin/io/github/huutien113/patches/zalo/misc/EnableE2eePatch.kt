package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

@Suppress("unused")
val enableE2eePatch = bytecodePatch(
    name = "Enable E2EE for strangers",
    description = "Enables end-to-end encryption options for stranger and group chats.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val strangerTargets = ArrayList<Pair<ClassDef, String>>()
        val groupTargets = ArrayList<Pair<ClassDef, String>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                    AccessFlags.FINAL.isSet(m.accessFlags) == false ||
                    AccessFlags.STATIC.isSet(m.accessFlags) == true ||
                    m.returnType != "Z"
                ) {
                    continue
                }
                if (m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    methodHasAllStrings(m, listOf("E2EE_ALLOW_STRANGER")) == true
                ) {
                    strangerTargets.add(classDef to m.name)
                } else if (m.parameterTypes.size == 2 &&
                    methodHasAllStrings(m, listOf("ENABLE_ENTRY_POINT_E2EE_GROUP_")) == true
                ) {
                    groupTargets.add(classDef to m.name)
                }
            }
        }

        if (strangerTargets.isEmpty() == true) {
            error("EnableE2ee stranger target method not found")
        }

        for (pair in strangerTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Z" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("EnableE2ee stranger method has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in groupTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Z" &&
                    m.parameterTypes.size == 2 &&
                    m.implementation != null &&
                    methodLocalCount(m) >= 1
                ) {
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
