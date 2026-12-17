package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val FIELD_EXPIRED = "BIG_FILE_EXPIRED"
private const val FIELD_NOT_EXPIRED = "BIG_FILE_NOT_EXPIRED"

private fun methodMatchesSignature(candidate: Method, target: Method): Boolean {
    if (candidate.name != target.name || candidate.returnType != target.returnType) {
        return false
    }
    val cParams = candidate.parameterTypes
    val tParams = target.parameterTypes
    if (cParams.size != tParams.size) {
        return false
    }
    for (i in 0 until cParams.size) {
        if (cParams[i].toString() != tParams[i].toString()) {
            return false
        }
    }
    return true
}

@Suppress("unused")
val keepExpiredMediaPatch = bytecodePatch(
    name = "Keep expired media",
    description = "Keeps expired big files openable in chat.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val enumTypes = LinkedHashSet<String>()
        classDefForEach { classDef ->
            if (AccessFlags.ENUM.isSet(classDef.accessFlags) == true) {
                var hasExpired = false
                var hasNotExpired = false
                for (f in classDef.staticFields) {
                    if (f.name == FIELD_EXPIRED) {
                        hasExpired = true
                    } else if (f.name == FIELD_NOT_EXPIRED) {
                        hasNotExpired = true
                    }
                }
                if (hasExpired == true && hasNotExpired == true) {
                    enumTypes.add(classDef.type)
                }
            }
        }
        if (enumTypes.isEmpty() == true) {
            error("KeepExpiredMedia state enum not found")
        }

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (enumTypes.contains(classDef.type) == false) {
                for (m in classDef.methods) {
                    if (m.implementation != null && enumTypes.contains(m.returnType) == true) {
                        targets.add(classDef to m)
                    }
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("KeepExpiredMedia classifier methods not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 2) {
                        error("KeepExpiredMedia method ${m.definingClass}->${m.name} has fewer than 2 local registers")
                    }
                    val enumType = m.returnType
                    val impl = m.implementation!!
                    val list = impl.instructions
                    val indices = ArrayList<Int>()
                    val regs = ArrayList<Int>()
                    for (i in 0 until list.size) {
                        val insn = list[i]
                        if (insn.opcode == Opcode.RETURN_OBJECT && (insn is OneRegisterInstruction) == true) {
                            indices.add(i)
                            regs.add(insn.registerA)
                        }
                    }
                    if (indices.isEmpty() == true) {
                        error("No return-object in ${m.definingClass}->${m.name}")
                    }
                    val origSize = list.size
                    for (i in indices.size - 1 downTo 0) {
                        val idx = indices[i]
                        val reg = regs[i]
                        val wasLast = idx == origSize - 1
                        val retInsn = BuilderInstruction11x(Opcode.RETURN_OBJECT, reg)
                        if (reg <= 15) {
                            val vScratch = if (reg == 0) 1 else 0
                            m.replaceInstruction(
                                idx,
                                "sget-object v$vScratch, $enumType->$FIELD_EXPIRED:$enumType",
                            )
                            if (wasLast == true) {
                                m.addInstruction(retInsn)
                            } else {
                                m.addInstruction(idx + 1, retInsn)
                            }
                            m.addInstructionsWithLabels(
                                idx + 1,
                                """
                                if-ne v$reg, v$vScratch, :keep_exp_ret
                                sget-object v$reg, $enumType->$FIELD_NOT_EXPIRED:$enumType
                                """.trimIndent(),
                                ExternalLabel("keep_exp_ret", retInsn),
                            )
                        } else {
                            m.replaceInstruction(idx, "move-object/from16 v0, v$reg")
                            if (wasLast == true) {
                                m.addInstruction(retInsn)
                            } else {
                                m.addInstruction(idx + 1, retInsn)
                            }
                            m.addInstructionsWithLabels(
                                idx + 1,
                                """
                                sget-object v1, $enumType->$FIELD_EXPIRED:$enumType
                                if-ne v0, v1, :keep_exp_ret
                                sget-object v$reg, $enumType->$FIELD_NOT_EXPIRED:$enumType
                                """.trimIndent(),
                                ExternalLabel("keep_exp_ret", retInsn),
                            )
                        }
                    }
                    hookedCount = hookedCount + 1
                }
            }
        }
        if (hookedCount == 0) {
            error("KeepExpiredMedia hooked 0 methods")
        }
    }
}
