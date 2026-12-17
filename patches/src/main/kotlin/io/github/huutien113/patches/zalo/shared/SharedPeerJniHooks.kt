package io.github.huutien113.patches.zalo.shared

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch

private const val PEER_JNI_TYPE = "Lcom/vng/zing/vn/zrtc/PeerJNI;"
private const val PEER_JNI_BRIDGE = "Lio/github/huutien113/extension/zalo/chat/PeerJniBridge;"

private data class PeerJniCallSite(
    val methodName: String,
    val returnType: String,
    val paramTypes: List<String>,
    val instructionIndex: Int,
    val bridgeMethodName: String,
    val overrideParamTypes: List<String>?,
)

private data class PeerJniClassBatch(
    val classDef: ClassDef,
    val items: List<PeerJniCallSite>,
)

private fun methodMatchesSig(m: Method, name: String, returnType: String, paramTypes: List<String>): Boolean {
    if (m.name != name || m.returnType != returnType) {
        return false
    }
    val params = m.parameterTypes
    if (params.size != paramTypes.size) {
        return false
    }
    for (i in 0 until params.size) {
        if (params[i].toString() != paramTypes[i]) {
            return false
        }
    }
    return true
}

private fun resolvePeerBridgeTarget(ref: MethodReference): Pair<String, List<String>?>? {
    if (ref.definingClass != PEER_JNI_TYPE) {
        return null
    }
    val params = ref.parameterTypes
    if (ref.name == "zrtc_peer_make_call" &&
        ref.returnType == "Z" &&
        params.size == 3 &&
        params[0].toString() == "J" &&
        params[1].toString() == "J" &&
        params[2].toString() == "Ljava/lang/String;"
    ) {
        return "wrapMakeCall" to null
    }
    if (ref.name == "zrtc_peer_incoming_call" &&
        ref.returnType == "Z" &&
        params.size == 6 &&
        params[0].toString() == "J" &&
        params[1].toString() == "J" &&
        params[2].toString() == "J" &&
        params[3].toString() == "Ljava/lang/String;" &&
        params[4].toString() == "Ljava/lang/String;" &&
        params[5].toString() == "Ljava/lang/String;"
    ) {
        return "wrapIncomingCall" to null
    }
    if (ref.name == "zrtc_peer_register_callback" &&
        ref.returnType == "V" &&
        params.size == 2 &&
        params[0].toString() == "J" &&
        params[1].toString().startsWith("L") == true
    ) {
        return "wrapRegisterCallback" to listOf("J", "Ljava/lang/Object;")
    }
    if (ref.name == "zrtc_peer_set_call_state" &&
        ref.returnType == "V" &&
        params.size == 2 &&
        params[0].toString() == "J" &&
        params[1].toString() == "I"
    ) {
        return "wrapSetCallState" to null
    }
    if (ref.name == "zrtc_peer_end_call" &&
        ref.returnType == "V" &&
        params.size == 2 &&
        params[0].toString() == "J" &&
        params[1].toString() == "Z"
    ) {
        return "wrapEndCall" to null
    }
    if (ref.name == "zrtc_peer_force_stop" &&
        ref.returnType == "V" &&
        params.size == 1 &&
        params[0].toString() == "J"
    ) {
        return "wrapForceStop" to null
    }
    if (ref.name == "zrtc_peer_delete" &&
        ref.returnType == "V" &&
        params.size == 1 &&
        params[0].toString() == "J"
    ) {
        return "wrapDeleteCall" to null
    }
    return null
}

val peerJniHookPatch = bytecodePatch(
    description = "Routes PeerJNI call lifecycle methods through shared PeerJniBridge.",
) {
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val batches = ArrayList<PeerJniClassBatch>()
        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            val items = ArrayList<PeerJniCallSite>()
            for (m in classDef.methods) {
                val impl = m.implementation ?: continue
                val paramTypes = ArrayList<String>(m.parameterTypes.size)
                for (pt in m.parameterTypes) {
                    paramTypes.add(pt.toString())
                }
                val insns = impl.instructions
                for ((idx, insn) in insns.withIndex()) {
                    if (insn.opcode != Opcode.INVOKE_STATIC && insn.opcode != Opcode.INVOKE_STATIC_RANGE) {
                        continue
                    }
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    val target = resolvePeerBridgeTarget(ref) ?: continue
                    items.add(
                        PeerJniCallSite(
                            methodName = m.name,
                            returnType = m.returnType,
                            paramTypes = paramTypes,
                            instructionIndex = idx,
                            bridgeMethodName = target.first,
                            overrideParamTypes = target.second,
                        ),
                    )
                }
            }
            if (items.isEmpty() == false) {
                batches.add(PeerJniClassBatch(classDef = classDef, items = items))
            }
        }

        if (batches.isEmpty() == true) {
            error("SharedPeerJniHooks found no PeerJNI call sites")
        }

        var replacedCount = 0
        for (batch in batches) {
            val mutCls = mutableClassDefBy(batch.classDef)
            for (item in batch.items) {
                for (m in mutCls.methods) {
                    if (methodMatchesSig(m, item.methodName, item.returnType, item.paramTypes) == false) {
                        continue
                    }
                    val impl = m.implementation ?: continue
                    val insn = impl.instructions[item.instructionIndex]
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val origRef = insn.reference as? MethodReference ?: continue
                    val targetParams = if (item.overrideParamTypes != null) {
                        item.overrideParamTypes
                    } else {
                        origRef.parameterTypes
                    }
                    val targetRef = ImmutableMethodReference(
                        PEER_JNI_BRIDGE,
                        item.bridgeMethodName,
                        targetParams,
                        origRef.returnType,
                    )
                    if (insn.opcode == Opcode.INVOKE_STATIC && (insn is FiveRegisterInstruction) == true) {
                        m.replaceInstruction(
                            item.instructionIndex,
                            BuilderInstruction35c(
                                Opcode.INVOKE_STATIC,
                                insn.registerCount,
                                insn.registerC,
                                insn.registerD,
                                insn.registerE,
                                insn.registerF,
                                insn.registerG,
                                targetRef,
                            ),
                        )
                        replacedCount = replacedCount + 1
                    } else if (insn.opcode == Opcode.INVOKE_STATIC_RANGE && (insn is RegisterRangeInstruction) == true) {
                        m.replaceInstruction(
                            item.instructionIndex,
                            BuilderInstruction3rc(
                                Opcode.INVOKE_STATIC_RANGE,
                                insn.startRegister,
                                insn.registerCount,
                                targetRef,
                            ),
                        )
                        replacedCount = replacedCount + 1
                    }
                    break
                }
            }
        }

        if (replacedCount == 0) {
            error("SharedPeerJniHooks replaced 0 PeerJNI call sites")
        }
    }
}
