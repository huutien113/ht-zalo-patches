package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val MULTI_SELECT_HELPER = "Lio/github/huutien113/extension/zalo/media/MultiSelectLimitHelper;"
private const val PHOTO_LIMIT_KEY = "features@gallery.max_photo_chat_send"
private const val MESSAGE_LIMIT_KEY = "features@chat_multi_selection.max_number_of_selected_messages"

private fun methodMatches(candidate: Method, target: Method): Boolean {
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

private fun findValueOfAfterString(
    insns: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>,
    targetKey: String,
): Pair<Int, Int>? {
    var keyIdx = -1
    for (i in 0 until insns.size) {
        val insn = insns[i]
        if ((insn is ReferenceInstruction) == true) {
            val ref = insn.reference
            if ((ref is StringReference) == true && ref.string == targetKey) {
                keyIdx = i
                break
            }
        }
    }
    if (keyIdx < 0) {
        return null
    }
    val upper = Math.min(insns.size - 1, keyIdx + 12)
    for (i in keyIdx + 1..upper) {
        val insn = insns[i]
        if (insn.opcode == Opcode.INVOKE_STATIC && (insn is ReferenceInstruction) == true) {
            val ref = insn.reference
            if ((ref is MethodReference) == true &&
                ref.definingClass == "Ljava/lang/Integer;" &&
                ref.name == "valueOf" &&
                ref.parameterTypes.size == 1 &&
                ref.parameterTypes[0].toString() == "I" &&
                (insn is FiveRegisterInstruction) == true &&
                insn.registerCount == 1
            ) {
                return Pair(i, insn.registerC)
            }
        }
    }
    return null
}

@Suppress("unused")
val multiSelectLimitPatch = bytecodePatch(
    name = "Increase multi-select limits",
    description = "Raises the chat photo picker and message multi-select limits (default 100 photos / 200 messages).",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("multi_select_limit")

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (m.returnType == "Ljava/lang/Object;" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf(PHOTO_LIMIT_KEY, MESSAGE_LIMIT_KEY)) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }

        if (targets.size != 1) {
            error("MultiSelectLimit expected 1 config resolver method, found ${targets.size}")
        }
        val pair = targets[0]
        val mutClass = mutableClassDefBy(pair.first)
        var hooked = false
        for (m in mutClass.methods) {
            if (methodMatches(m, pair.second) == false) {
                continue
            }
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            val photoHit = findValueOfAfterString(insns, PHOTO_LIMIT_KEY)
                ?: error("MultiSelectLimit photo Integer.valueOf not found")
            val msgHit = findValueOfAfterString(insns, MESSAGE_LIMIT_KEY)
                ?: error("MultiSelectLimit message Integer.valueOf not found")

            val firstIdx: Int
            val firstReg: Int
            val firstHelper: String
            val secondIdx: Int
            val secondReg: Int
            val secondHelper: String

            if (photoHit.first > msgHit.first) {
                firstIdx = photoHit.first
                firstReg = photoHit.second
                firstHelper = "getMaxPhotos"
                secondIdx = msgHit.first
                secondReg = msgHit.second
                secondHelper = "getMaxMessages"
            } else {
                firstIdx = msgHit.first
                firstReg = msgHit.second
                firstHelper = "getMaxMessages"
                secondIdx = photoHit.first
                secondReg = photoHit.second
                secondHelper = "getMaxPhotos"
            }

            m.addInstructions(
                firstIdx,
                """
                invoke-static {v$firstReg}, $MULTI_SELECT_HELPER->$firstHelper(I)I
                move-result v$firstReg
                """.trimIndent(),
            )
            m.addInstructions(
                secondIdx,
                """
                invoke-static {v$secondReg}, $MULTI_SELECT_HELPER->$secondHelper(I)I
                move-result v$secondReg
                """.trimIndent(),
            )
            hooked = true
            break
        }
        if (hooked == false) {
            error("MultiSelectLimit failed to hook config resolver method")
        }
    }
}
