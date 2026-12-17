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
val enableGroupNicknamesPatch = bytecodePatch(
    name = "Enable group nicknames",
    description = "Allows setting custom nicknames for members in group chats.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, String>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("ENABLE_NICKNAME_IN_GROUP")) == true
                ) {
                    targets.add(classDef to m.name)
                }
            }
        }

        if (targets.isEmpty() == true) {
            error("EnableGroupNicknames target method not found")
        }

        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("EnableGroupNicknames method has fewer than 1 local register")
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
    }
}
