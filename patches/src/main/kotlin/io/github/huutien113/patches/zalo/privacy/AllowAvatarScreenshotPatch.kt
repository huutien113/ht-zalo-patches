package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"
private const val PREVENT_SCREENSHOT_KEY = "EXTRA_SHOULD_PREVENT_SCREENSHOT"

private fun methodSignatureMatches(a: Method, b: Method): Boolean {
    if (a.name != b.name || a.returnType != b.returnType) {
        return false
    }
    val pa = a.parameterTypes
    val pb = b.parameterTypes
    if (pa.size != pb.size) {
        return false
    }
    for (i in 0 until pa.size) {
        if (pa[i].toString() != pb[i].toString()) {
            return false
        }
    }
    return true
}

@Suppress("unused")
val allowAvatarScreenshotPatch = bytecodePatch(
    name = "Allow avatar/cover screenshots",
    description = "Allows taking screenshots of profile avatars and cover photos.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (methodHasAllStrings(m, listOf(PREVENT_SCREENSHOT_KEY)) == true) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("No methods containing $PREVENT_SCREENSHOT_KEY found")
        }

        var replacedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == false) {
                    continue
                }
                val impl = m.implementation ?: continue
                val insns = impl.instructions.toList()
                for (i in insns.size - 1 downTo 0) {
                    val insn = insns[i]
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    if ((ref.definingClass == "Landroid/os/BaseBundle;" || ref.definingClass == "Landroid/os/Bundle;") == false) {
                        continue
                    }
                    if (ref.name != "putBoolean" || ref.returnType != "V" || ref.parameterTypes.size != 2) {
                        continue
                    }
                    if (ref.parameterTypes[0].toString() != "Ljava/lang/String;" ||
                        ref.parameterTypes[1].toString() != "Z"
                    ) {
                        continue
                    }
                    if ((insn is FiveRegisterInstruction) == true && insn.registerCount == 3) {
                        val c = insn.registerC
                        val d = insn.registerD
                        val e = insn.registerE
                        m.replaceInstruction(
                            i,
                            "invoke-static {v$c, v$d, v$e}, $CHAT_TWEAKS_HELPER->putBooleanNoScreenshot(Landroid/os/BaseBundle;Ljava/lang/String;Z)V",
                        )
                        replacedCount = replacedCount + 1
                    } else if ((insn is RegisterRangeInstruction) == true && insn.registerCount == 3) {
                        val start = insn.startRegister
                        val end = start + insn.registerCount - 1
                        m.replaceInstruction(
                            i,
                            "invoke-static/range {v$start .. v$end}, $CHAT_TWEAKS_HELPER->putBooleanNoScreenshot(Landroid/os/BaseBundle;Ljava/lang/String;Z)V",
                        )
                        replacedCount = replacedCount + 1
                    }
                }
            }
        }
        if (replacedCount == 0) {
            error("No putBoolean calls replaced for $PREVENT_SCREENSHOT_KEY")
        }
    }
}
