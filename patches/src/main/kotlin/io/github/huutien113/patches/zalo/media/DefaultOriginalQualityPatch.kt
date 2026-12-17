package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch
import io.github.huutien113.patches.zalo.unlock.unlockZCloudPatch

private const val MEDIA_BACKUP_HELPER = "Lio/github/huutien113/extension/zalo/media/MediaBackupHelper;"
private const val SHARE_VIEW_TYPE = "Lcom/zing/zalo/ui/zviews/share/ShareView;"
private const val CAMERA_INPUT_PARAMS_TYPE = "Lcom/zing/zalo/camera/common/models/CameraInputParams;"
private const val ZALO_CAMERA_VIEW_TYPE = "Lcom/zing/zalo/camera/ZaloCameraView;"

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

private fun computeParamRegisters(method: Method): IntArray {
    val regs = IntArray(method.parameterTypes.size)
    var cur = if (AccessFlags.STATIC.isSet(method.accessFlags) == true) 0 else 1
    for (i in 0 until method.parameterTypes.size) {
        regs[i] = cur
        val t = method.parameterTypes[i].toString()
        if (t == "J" || t == "D") {
            cur = cur + 2
        } else {
            cur = cur + 1
        }
    }
    return regs
}

private fun classHasAllStrings(classDef: ClassDef, required: List<String>): Boolean {
    for (req in required) {
        var found = false
        for (m in classDef.methods) {
            if (methodHasAllStrings(m, listOf(req)) == true) {
                found = true
                break
            }
        }
        if (found == false) {
            return false
        }
    }
    return true
}

private fun methodInvokesAny(method: Method, targetKeys: Set<String>): Boolean {
    val impl = method.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true) {
            val key = "${ref.definingClass}->${ref.name}"
            if (targetKeys.contains(key) == true) {
                return true
            }
        }
    }
    return false
}

private fun methodInvokesTextUtilsIsEmpty(method: Method): Boolean {
    val impl = method.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true &&
            ref.definingClass == "Landroid/text/TextUtils;" &&
            ref.name == "isEmpty" &&
            ref.returnType == "Z" &&
            ref.parameterTypes.size == 1 &&
            ref.parameterTypes[0].toString() == "Ljava/lang/CharSequence;"
        ) {
            return true
        }
    }
    return false
}

private fun extractQualityFieldFromFactory(factoryMethod: Method): String? {
    val impl = factoryMethod.implementation ?: return null
    val regConstants = HashMap<Int, Long>()
    for (insn in impl.instructions) {
        if ((insn is WideLiteralInstruction) == true && (insn is OneRegisterInstruction) == true) {
            val op = insn.opcode
            if (op == Opcode.CONST_4 || op == Opcode.CONST_16 || op == Opcode.CONST || op == Opcode.CONST_HIGH16) {
                regConstants[insn.registerA] = insn.wideLiteral
            }
        } else if ((insn.opcode == Opcode.MOVE || insn.opcode == Opcode.MOVE_FROM16 || insn.opcode == Opcode.MOVE_16) &&
            (insn is TwoRegisterInstruction) == true
        ) {
            val srcVal = regConstants[insn.registerB]
            if (srcVal != null) {
                regConstants[insn.registerA] = srcVal
            } else {
                regConstants.remove(insn.registerA)
            }
        } else if (insn.opcode == Opcode.IPUT &&
            (insn is TwoRegisterInstruction) == true &&
            (insn is ReferenceInstruction) == true
        ) {
            val fRef = insn.reference
            if ((fRef is FieldReference) == true &&
                fRef.definingClass == CAMERA_INPUT_PARAMS_TYPE &&
                fRef.type == "I" &&
                regConstants[insn.registerA] == 3L
            ) {
                return fRef.name
            }
        }
    }
    return null
}

@Suppress("unused")
val defaultOriginalQualityPatch = bytecodePatch(
    name = "Default original quality",
    description = "Defaults photo uploads (gallery, share, camera, pasted) to Original quality.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, unlockZCloudPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("default_original_quality")

        val lastSelectionMethods = HashSet<String>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("LAST_SELECTION_MEDIA_QUALITY_")) == true
                ) {
                    lastSelectionMethods.add("${classDef.type}->${m.name}")
                }
            }
        }
        if (lastSelectionMethods.isEmpty() == true) {
            error("DefaultOriginalQuality LAST_SELECTION_MEDIA_QUALITY_ method not found")
        }

        val getCurrentQualityTargets = ArrayList<Pair<ClassDef, Method>>()
        val openViewTargets = ArrayList<Pair<ClassDef, Method>>()
        val sendCameraTargets = ArrayList<Pair<ClassDef, Method>>()
        val sendPastedTargets = ArrayList<Pair<ClassDef, Method>>()

        val sendCameraClassStrings = listOf(
            "source",
            "keyword",
            "https?://",
            "contentId",
            "width",
            "height",
            "chat_forward",
            "fileSize",
            "fileExt",
            "invalid original rich content. Must be ChatRichContentPhoto",
        )

        classDefForEach { classDef ->
            val isSendCameraClass = classHasAllStrings(classDef, sendCameraClassStrings)
            for (m in classDef.methods) {
                val params = m.parameterTypes
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    params.isEmpty() == true &&
                    methodHasAllLiterals(m, listOf(1L, 2L, 3L, 4L, 5L)) == true &&
                    methodInvokesAny(m, lastSelectionMethods) == true
                ) {
                    getCurrentQualityTargets.add(classDef to m)
                }

                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 6 &&
                    params[0].toString() == "Ljava/lang/Class;" &&
                    params[1].toString() == "Landroid/os/Bundle;" &&
                    params[2].toString() == "I" &&
                    params[3].toString() == "Ljava/lang/String;" &&
                    params[4].toString() == "I" &&
                    params[5].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("Cannot show ZaloView, return. mParentZaloView.mInnerView is null")) == true &&
                    methodHasAllLiterals(m, listOf(16908290L)) == true
                ) {
                    openViewTargets.add(classDef to m)
                }

                if (isSendCameraClass == true &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    params.size == 9 &&
                    params[0].toString() == "Ljava/lang/String;" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    params[2].toString() == "Z" &&
                    params[3].toString() == "Z" &&
                    params[4].toString() == "Ljava/lang/String;" &&
                    params[5].toString() == "Ljava/lang/String;" &&
                    params[6].toString() == "I" &&
                    params[7].toString() == "J" &&
                    methodHasAllStrings(m, listOf("")) == true &&
                    methodHasAllLiterals(m, listOf(-1L, 0L, 1L, 3L, 4L)) == true
                ) {
                    sendCameraTargets.add(classDef to m)
                }

                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    params.size == 10 &&
                    params[0].toString() == "Ljava/lang/String;" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    params[2].toString() == "Z" &&
                    params[3].toString() == "Z" &&
                    params[4].toString() == "Ljava/lang/String;" &&
                    params[7].toString() == "I" &&
                    methodInvokesTextUtilsIsEmpty(m) == true
                ) {
                    sendPastedTargets.add(classDef to m)
                }
            }
        }

        if (getCurrentQualityTargets.isEmpty() == true) {
            error("DefaultOriginalQuality GetCurrentQuality target not found")
        }
        for (pair in getCurrentQualityTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("GetCurrentQuality method has no local register")
                    }
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        invoke-static {}, $MEDIA_BACKUP_HELPER->shouldDefaultOriginalGallery()Z
                        move-result v0
                        if-eqz v0, :cont_gallery_orig
                        const/4 v0, 0x2
                        return v0
                        """.trimIndent(),
                        ExternalLabel("cont_gallery_orig", firstInsn),
                    )
                }
            }
        }

        if (openViewTargets.isEmpty() == true) {
            error("DefaultOriginalQuality OpenView target not found")
        }
        for (pair in openViewTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p1 .. p2}, $MEDIA_BACKUP_HELPER->onOpenView(Ljava/lang/Class;Landroid/os/Bundle;)V",
                    )
                }
            }
        }

        val shareViewMut = mutableClassDefBy(SHARE_VIEW_TYPE)
        var shareViewHookCount = 0
        for (m in shareViewMut.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/os/Bundle;" &&
                methodHasAllStrings(m, listOf("bol_extra_photo_hd", "bol_extra_photo_original")) == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p1 .. p1}, $MEDIA_BACKUP_HELPER->onShareViewBundle(Landroid/os/Bundle;)V",
                )
                shareViewHookCount = shareViewHookCount + 1
            }
        }
        if (shareViewHookCount == 0) {
            error("DefaultOriginalQuality ShareView bundle handlers not found")
        }

        if (sendCameraTargets.isEmpty() == true) {
            error("DefaultOriginalQuality SendImageFromCamera target not found")
        }
        for (pair in sendCameraTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("SendImageFromCamera method has no local register")
                    }
                    val pRegs = computeParamRegisters(m)
                    val pOrig1 = pRegs[2]
                    val pOrig2 = pRegs[3]
                    val pSource = pRegs[5]
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        invoke-static/range {p$pSource .. p$pSource}, $MEDIA_BACKUP_HELPER->shouldForceCameraOriginal(Ljava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :cont_cam_send_orig
                        const/4 v0, 0x1
                        move/from16 p$pOrig1, v0
                        move/from16 p$pOrig2, v0
                        """.trimIndent(),
                        ExternalLabel("cont_cam_send_orig", firstInsn),
                    )
                }
            }
        }

        val cameraParamsDef = classDefByOrNull(CAMERA_INPUT_PARAMS_TYPE)
            ?: error("CameraInputParams class not found")
        var cameraQualityField: String? = null
        for (m in cameraParamsDef.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == CAMERA_INPUT_PARAMS_TYPE &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                methodHasAllLiterals(m, listOf(7L, 3L)) == true
            ) {
                val extracted = extractQualityFieldFromFactory(m)
                if (extracted != null) {
                    cameraQualityField = extracted
                    break
                }
            }
        }
        if (cameraQualityField == null) {
            error("DefaultOriginalQuality CameraInputParams quality field not found")
        }
        injectSettingsMeta("cameraQualityField", cameraQualityField!!)

        val cameraViewMut = mutableClassDefBy(ZALO_CAMERA_VIEW_TYPE)
        var cameraViewHookCount = 0
        for (m in cameraViewMut.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == CAMERA_INPUT_PARAMS_TYPE &&
                methodHasAllLiterals(m, listOf(0L, 1L, 2L, 3L, 4L, 5L)) == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p1 .. p1}, $MEDIA_BACKUP_HELPER->applyCameraOriginal(Ljava/lang/Object;)V",
                )
                cameraViewHookCount = cameraViewHookCount + 1
            }
        }
        if (cameraViewHookCount == 0) {
            error("DefaultOriginalQuality ZaloCameraView target not found")
        }

        if (sendPastedTargets.isEmpty() == true) {
            error("DefaultOriginalQuality SendImage (pasted) target not found")
        }
        for (pair in sendPastedTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("SendImage (pasted) method has no local register")
                    }
                    val pRegs = computeParamRegisters(m)
                    val pOrig1 = pRegs[2]
                    val pOrig2 = pRegs[3]
                    val pSrc = pRegs[7]
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        invoke-static/range {p$pSrc .. p$pSrc}, $MEDIA_BACKUP_HELPER->shouldForcePastedOriginal(I)Z
                        move-result v0
                        if-eqz v0, :cont_pasted_orig
                        const/4 v0, 0x1
                        move/from16 p$pOrig1, v0
                        move/from16 p$pOrig2, v0
                        """.trimIndent(),
                        ExternalLabel("cont_pasted_orig", firstInsn),
                    )
                }
            }
        }
    }
}
