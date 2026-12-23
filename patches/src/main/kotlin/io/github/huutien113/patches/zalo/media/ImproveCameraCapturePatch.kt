package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CAMERA_HELPER = "Lio/github/huutien113/extension/zalo/media/CameraCaptureHelper;"
private const val CAMERA_USE_LEGACY = "platform@camera@use_legacy_approach"
private const val CAMERA_ENABLE_X = "platform@camera@enable_camera_x"
private const val CAMERA_X_CAPTURE_MODE = "camerax.core.imageCapture.captureMode"
private const val CAMERA_X_NOT_READY = "Camera provider not ready, will start preview when ready"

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

@Suppress("unused")
val improveCameraCapturePatch = bytecodePatch(
    name = "Improve camera capture quality",
    description = "Takes real full-resolution photos instead of GL preview snapshots and prefers maximum quality on CameraX.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("improve_camera_capture")

        val selectionTargets = ArrayList<Pair<ClassDef, Method>>()
        val keyClinitTargets = ArrayList<Pair<ClassDef, Method>>()
        val engineClasses = ArrayList<ClassDef>()

        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            var isEngineClass = false
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                    methodHasAllStrings(m, listOf(CAMERA_ENABLE_X, CAMERA_USE_LEGACY)) == true
                ) {
                    selectionTargets.add(classDef to m)
                }

                if (m.name == "<clinit>" &&
                    m.returnType == "V" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf(CAMERA_X_CAPTURE_MODE)) == true
                ) {
                    keyClinitTargets.add(classDef to m)
                }

                if (isEngineClass == false && methodHasAllStrings(m, listOf(CAMERA_X_NOT_READY)) == true) {
                    isEngineClass = true
                }
            }
            if (isEngineClass == true) {
                engineClasses.add(classDef)
            }
        }

        if (selectionTargets.size != 1) {
            error("ImproveCameraCapture expected 1 API selection method, found ${selectionTargets.size}")
        }
        val selPair = selectionTargets[0]
        val selMutClass = mutableClassDefBy(selPair.first)
        var selHooked = false
        for (m in selMutClass.methods) {
            if (methodMatches(m, selPair.second) == false) {
                continue
            }
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            var flagStringIdx = -1
            for (i in 0 until insns.size) {
                val insn = insns[i]
                if ((insn is ReferenceInstruction) == true) {
                    val ref = insn.reference
                    if ((ref is StringReference) == true && ref.string == CAMERA_USE_LEGACY) {
                        flagStringIdx = i
                        break
                    }
                }
            }
            if (flagStringIdx < 0) {
                error("ImproveCameraCapture legacy flag string index not found")
            }
            val flagReg = (insns[flagStringIdx] as OneRegisterInstruction).registerA
            var storeIdx = -1
            var sputCount = 0
            for (i in 0 until insns.size) {
                if (insns[i].opcode == Opcode.SPUT_BOOLEAN) {
                    sputCount = sputCount + 1
                    if (i > flagStringIdx && storeIdx < 0) {
                        storeIdx = i
                    }
                }
            }
            if (storeIdx < 0 || storeIdx - flagStringIdx > 16 || sputCount != 1) {
                error("ImproveCameraCapture unexpected legacy flag store layout")
            }
            val storeReg = (insns[storeIdx] as OneRegisterInstruction).registerA
            if (storeReg != flagReg) {
                error("ImproveCameraCapture legacy flag register mismatch")
            }
            m.addInstructions(
                storeIdx,
                """
                invoke-static {v$flagReg}, $CAMERA_HELPER->useLegacyApproach(Z)Z
                move-result v$flagReg
                """.trimIndent(),
            )
            selHooked = true
            break
        }
        if (selHooked == false) {
            error("ImproveCameraCapture failed to hook legacy flag")
        }

        if (keyClinitTargets.size != 1) {
            error("ImproveCameraCapture expected 1 captureMode key clinit, found ${keyClinitTargets.size}")
        }
        val keyPair = keyClinitTargets[0]
        val keyImpl = keyPair.second.implementation ?: error("ImproveCameraCapture key clinit has no body")
        val keyInsns = keyImpl.instructions.toList()
        var keyStrIdx = -1
        for (i in 0 until keyInsns.size) {
            val insn = keyInsns[i]
            if ((insn is ReferenceInstruction) == true) {
                val ref = insn.reference
                if ((ref is StringReference) == true && ref.string == CAMERA_X_CAPTURE_MODE) {
                    keyStrIdx = i
                    break
                }
            }
        }
        var keyStoreIdx = -1
        if (keyStrIdx >= 0) {
            for (i in keyStrIdx + 1 until keyInsns.size) {
                if (keyInsns[i].opcode == Opcode.SPUT_OBJECT) {
                    keyStoreIdx = i
                    break
                }
            }
        }
        if (keyStoreIdx < 0 || keyStoreIdx - keyStrIdx > 6) {
            error("ImproveCameraCapture captureMode key field store not found")
        }
        val keyField = (keyInsns[keyStoreIdx] as ReferenceInstruction).reference as FieldReference
        if (keyField.definingClass != keyPair.first.type) {
            error("ImproveCameraCapture captureMode key field is not on clinit class")
        }
        val keyFieldText = keyField.toString()

        if (engineClasses.size != 1) {
            error("ImproveCameraCapture expected 1 CameraX engine class, found ${engineClasses.size}")
        }
        val engineMutClass = mutableClassDefBy(engineClasses[0])
        var useCaseHooked = false
        for (m in engineMutClass.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                AccessFlags.FINAL.isSet(m.accessFlags) == false ||
                AccessFlags.STATIC.isSet(m.accessFlags) == true ||
                m.returnType != "V" ||
                m.parameterTypes.size != 3 ||
                m.parameterTypes[0].toString() != "Landroid/util/Size;" ||
                m.parameterTypes[2].toString() != "Z"
            ) {
                continue
            }
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            val keyReadIndices = ArrayList<Int>()
            for (i in 0 until insns.size) {
                val insn = insns[i]
                if (insn.opcode == Opcode.SGET_OBJECT && (insn is ReferenceInstruction) == true) {
                    if (insn.reference.toString() == keyFieldText) {
                        keyReadIndices.add(i)
                    }
                }
            }
            if (keyReadIndices.size != 1) {
                error("ImproveCameraCapture expected 1 captureMode key read, found ${keyReadIndices.size}")
            }
            val readIdx = keyReadIndices[0]
            var boxIdx = -1
            val upper = Math.min(insns.size - 1, readIdx + 4)
            for (i in readIdx + 1..upper) {
                val insn = insns[i]
                if (insn.opcode == Opcode.INVOKE_STATIC && (insn is ReferenceInstruction) == true) {
                    val ref = insn.reference
                    if ((ref is MethodReference) == true &&
                        ref.definingClass == "Ljava/lang/Integer;" &&
                        ref.name == "valueOf" &&
                        ref.parameterTypes.size == 1 &&
                        ref.parameterTypes[0].toString() == "I"
                    ) {
                        boxIdx = i
                        break
                    }
                }
            }
            if (boxIdx < 0 || boxIdx + 2 >= insns.size) {
                error("ImproveCameraCapture Integer.valueOf call for captureMode not found")
            }
            val boxInsn = insns[boxIdx] as FiveRegisterInstruction
            if (boxInsn.registerCount != 1) {
                error("ImproveCameraCapture unexpected Integer.valueOf register count")
            }
            val valueReg = boxInsn.registerC
            if (insns[boxIdx + 1].opcode != Opcode.MOVE_RESULT_OBJECT) {
                error("ImproveCameraCapture missing move-result-object after Integer.valueOf")
            }
            val insertCall = insns[boxIdx + 2]
            if (insertCall.opcode != Opcode.INVOKE_VIRTUAL || (insertCall is ReferenceInstruction) == false) {
                error("ImproveCameraCapture missing option insert call")
            }
            val insertRef = insertCall.reference
            if ((insertRef is MethodReference) == false || insertRef.parameterTypes.size != 2 || insertRef.returnType != "V") {
                error("ImproveCameraCapture unexpected option insert signature")
            }
            m.addInstructions(
                boxIdx,
                """
                invoke-static {v$valueReg}, $CAMERA_HELPER->captureMode(I)I
                move-result v$valueReg
                """.trimIndent(),
            )
            useCaseHooked = true
            break
        }
        if (useCaseHooked == false) {
            error("ImproveCameraCapture CameraX use-case builder method not found")
        }
    }
}
