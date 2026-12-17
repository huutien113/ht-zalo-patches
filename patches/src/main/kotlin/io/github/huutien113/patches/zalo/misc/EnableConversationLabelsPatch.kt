package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val LABEL_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/LabelHookHelper;"

@Suppress("unused")
val enableConversationLabelsPatch = bytecodePatch(
    name = "Enable conversation labels",
    description = "Unlocks conversation category labels and tag management.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (AccessFlags.PUBLIC.isSet(classDef.accessFlags) == false ||
                AccessFlags.FINAL.isSet(classDef.accessFlags) == false
            ) {
                return@classDefForEach
            }
            var hasAnchorString = false
            for (m in classDef.methods) {
                if (methodHasAllStrings(m, listOf("init with uid=")) == true) {
                    hasAnchorString = true
                    break
                }
            }
            if (hasAnchorString == false) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[1].toString() == "I"
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("EnableConversationLabels target method not found")
        }
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[1].toString() == "I"
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("Label flag method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p0 .. p0}, $LABEL_HELPER_CLASS->overrideIntFlag(Ljava/lang/String;)I
                        move-result v0
                        if-ltz v0, :continue_label_flag
                        return v0
                        :continue_label_flag
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
