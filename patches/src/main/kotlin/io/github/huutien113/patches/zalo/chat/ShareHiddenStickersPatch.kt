package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings

@Suppress("unused")
val shareHiddenStickersPatch = bytecodePatch(
    name = "Share hidden stickers",
    description = "Allows sharing hidden sticker packs from sticker pack options.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        var stickerType: String? = null
        var isHiddenFieldName: String? = null
        val optionTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (stickerType == null &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf(",\"is_hidden\":", ",\"iconPreview\":", ",\"isFree\":")) == true
                ) {
                    val impl = m.implementation
                    if (impl != null) {
                        val insns = impl.instructions.toList()
                        for (i in 0 until insns.size) {
                            val insn = insns[i]
                            if (insn.opcode == Opcode.CONST_STRING && (insn is ReferenceInstruction) == true) {
                                val sRef = insn.reference
                                if ((sRef is StringReference) == true && sRef.string == ",\"is_hidden\":") {
                                    for (j in i + 1 until insns.size) {
                                        val next = insns[j]
                                        if (next.opcode == Opcode.IGET && (next is ReferenceInstruction) == true) {
                                            val fRef = next.reference
                                            if ((fRef is FieldReference) == true &&
                                                fRef.definingClass == classDef.type &&
                                                fRef.type == "I"
                                            ) {
                                                stickerType = fRef.definingClass
                                                isHiddenFieldName = fRef.name
                                                break
                                            }
                                        }
                                    }
                                    if (stickerType != null) {
                                        break
                                    }
                                }
                            }
                        }
                    }
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/Object;" &&
                    methodHasAllStrings(
                        m,
                        listOf("tip.csc.sticker.promotion", "window_animation_type", "showArrow", "showTitle"),
                    ) == true
                ) {
                    optionTargets.add(classDef to m)
                }
            }
        }

        if (stickerType == null || isHiddenFieldName == null) {
            error("Hidden sticker is_hidden field not found")
        }
        if (optionTargets.isEmpty() == true) {
            error("ShareHiddenStickers target method not found")
        }

        var replacedCount = 0
        for (pair in optionTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/Object;"
                ) {
                    val impl = m.implementation ?: continue
                    val insns = impl.instructions.toList()
                    for (i in insns.size - 1 downTo 0) {
                        val insn = insns[i]
                        if (insn.opcode != Opcode.IGET || (insn is ReferenceInstruction) == false || (insn is OneRegisterInstruction) == false) {
                            continue
                        }
                        val ref = insn.reference
                        if ((ref is FieldReference) == false) {
                            continue
                        }
                        if (ref.definingClass == stickerType &&
                            ref.name == isHiddenFieldName &&
                            ref.type == "I"
                        ) {
                            val regA = insn.registerA
                            if (regA > 15) {
                                error("ShareHiddenStickers registerA exceeds 15: $regA")
                            }
                            m.replaceInstruction(i, "const/4 v$regA, 0x0")
                            replacedCount = replacedCount + 1
                        }
                    }
                }
            }
        }
        if (replacedCount == 0) {
            error("ShareHiddenStickers IGET replacement count is 0")
        }
    }
}
