package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val TEXT_REACTION_STICKER_HELPER = "Lio/github/huutien113/extension/zalo/chat/TextReactionStickerHelper;"
private const val REACTION_SHEET_TYPE = "Lcom/zing/zalo/ui/widget/reaction/bottomsheet/ExpandReactionPickerBottomSheet;"
private const val MEDIA_PICKER_TYPE = "Lcom/zing/zalo/ui/picker/mediapicker/MediaPickerView;"
private const val PHOTO_PREVIEW_TYPE = "Lcom/zing/zalo/ui/picker/landingpage/LandingPageView;"
private const val MEDIA_ITEM_TYPE = "Lcom/zing/zalo/data/mediapicker/model/MediaItem;"
private const val VIDEO_ITEM_TYPE = "Lcom/zing/zalo/data/mediapicker/model/VideoItem;"

private fun isViewGroupType(type: String): Boolean {
    if (type == "Landroid/view/ViewGroup;" ||
        type == "Landroid/widget/LinearLayout;" ||
        type == "Landroid/widget/FrameLayout;" ||
        type == "Landroid/widget/RelativeLayout;"
    ) {
        return true
    }
    var cur: String? = type
    for (hop in 0 until 12) {
        if (cur == null || cur == "Ljava/lang/Object;") {
            break
        }
        if (cur == "Landroid/view/ViewGroup;") {
            return true
        }
        val def = classDefByOrNull(cur) ?: break
        cur = def.superclass
    }
    return false
}

private fun findViewInitMethod(classType: String, preferredContainerType: String): MutableMethod {
    val mutCls = mutableClassDefBy(classType)
    var exact: MutableMethod? = null
    var fallback: MutableMethod? = null
    for (m in mutCls.methods) {
        if (AccessFlags.STATIC.isSet(m.accessFlags) == true || m.implementation == null) {
            continue
        }
        val params = m.parameterTypes
        if (params.size != 3 ||
            params[0].toString() != "Landroid/view/LayoutInflater;" ||
            params[2].toString() != "Landroid/os/Bundle;"
        ) {
            continue
        }
        val p1 = params[1].toString()
        if (p1 != preferredContainerType && isViewGroupType(p1) == false) {
            continue
        }
        if (p1 == preferredContainerType) {
            if (fallback == null) {
                fallback = m
            }
            if (m.name == "q6" || m.name == "n5") {
                exact = m
                break
            }
        } else if (fallback == null) {
            fallback = m
        }
    }
    return exact ?: fallback
        ?: error("TextReactionSticker viewInitMethod not found on $classType")
}

private fun methodUsesArrayListField(m: Method): Boolean {
    val impl = m.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is FieldReference) == true && ref.type == "Ljava/util/ArrayList;") {
            return true
        }
    }
    return false
}

private fun methodInvokesDefiningClass(m: Method, targetClass: String): Boolean {
    val impl = m.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true && ref.definingClass == targetClass) {
            return true
        }
    }
    return false
}

private fun isStickerObjectCandidate(typeDesc: String): Boolean {
    if (typeDesc.startsWith("L") == false || typeDesc == "Ljava/lang/String;" || typeDesc == "Ljava/lang/Object;") {
        return false
    }
    val clsDef = classDefByOrNull(typeDesc) ?: return false
    var hasNoArgCtor = false
    for (m in clsDef.methods) {
        if (m.name == "<init>" && m.parameterTypes.isEmpty() == true) {
            hasNoArgCtor = true
            break
        }
    }
    if (hasNoArgCtor == false) {
        return false
    }
    for (f in clsDef.fields) {
        if (AccessFlags.STATIC.isSet(f.accessFlags) == true) {
            continue
        }
        val ft = f.type
        if (ft.startsWith("L") == false || ft.startsWith("Ljava/") == true || ft.startsWith("Lorg/") == true) {
            continue
        }
        val fieldDef = classDefByOrNull(ft) ?: continue
        for (fm in fieldDef.methods) {
            if (fm.name == "<init>" &&
                fm.parameterTypes.size == 3 &&
                fm.parameterTypes[0].toString() == "I" &&
                fm.parameterTypes[1].toString() == "I" &&
                fm.parameterTypes[2].toString() == "I"
            ) {
                return true
            }
        }
    }
    return false
}

@Suppress("unused")
val textReactionStickerPatch = bytecodePatch(
    name = "Text reaction and photo sticker",
    description = "Adds custom text reaction input and Send as Sticker option in photo picker and preview.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("text_reaction_sticker")

        var reactionSendClass: String? = null
        var reactionSendMethod: String? = null
        var reactionMsgClass: String? = null
        var reactionModelClass: String? = null

        var previewItemMethod: String? = null
        var pickerSelectedMethod: String? = null

        var stickerUriPrimaryClass: String? = null
        var stickerUriPrimaryMethod: String? = null
        var stickerUriFallbackClass: String? = null
        var stickerUriFallbackMethod: String? = null

        var stickerSendClass: String? = null
        var stickerSendMethod: String? = null
        var stickerObjClass: String? = null

        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            if (classDef.type == PHOTO_PREVIEW_TYPE) {
                for (m in classDef.methods) {
                    if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                        m.parameterTypes.isEmpty() == true &&
                        m.returnType == MEDIA_ITEM_TYPE
                    ) {
                        previewItemMethod = m.name
                        break
                    }
                }
            } else if (classDef.type == MEDIA_PICKER_TYPE) {
                for (m in classDef.methods) {
                    if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                        m.parameterTypes.isEmpty() == true &&
                        m.returnType == "Ljava/util/List;" &&
                        methodUsesArrayListField(m) == true
                    ) {
                        pickerSelectedMethod = m.name
                        break
                    }
                }
            }

            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                    AccessFlags.STATIC.isSet(m.accessFlags) == false
                ) {
                    continue
                }
                val params = m.parameterTypes
                if (reactionSendMethod == null &&
                    m.returnType == "V" &&
                    params.size == 5 &&
                    params[2].toString() == "I" &&
                    params[3].toString() == "Z" &&
                    params[4].toString() == "Lorg/json/JSONObject;" &&
                    methodHasAllStrings(m, listOf("rType", "rIcon", "rMsg", "cMsgID")) == true
                ) {
                    reactionSendClass = classDef.type
                    reactionSendMethod = m.name
                    reactionMsgClass = params[0].toString()
                    reactionModelClass = params[1].toString()
                } else if (m.returnType == "Ljava/lang/String;" &&
                    params.size == 1 &&
                    params[0].toString() == MEDIA_ITEM_TYPE &&
                    methodInvokesDefiningClass(m, VIDEO_ITEM_TYPE) == true
                ) {
                    if (stickerUriFallbackMethod == null) {
                        stickerUriFallbackClass = classDef.type
                        stickerUriFallbackMethod = m.name
                    }
                    if (stickerUriPrimaryMethod == null &&
                        methodInvokes(m, "Landroid/text/TextUtils;", "isEmpty") == false
                    ) {
                        stickerUriPrimaryClass = classDef.type
                        stickerUriPrimaryMethod = m.name
                    }
                } else if (stickerSendMethod == null &&
                    m.returnType == "V" &&
                    params.size == 7 &&
                    params[0].toString() == "Ljava/lang/String;" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    params[2].toString() == "Ljava/lang/String;" &&
                    params[4].toString() == "Ljava/lang/String;" &&
                    params[5].toString() == "Z" &&
                    params[6].toString() == "Z" &&
                    isStickerObjectCandidate(params[3].toString()) == true
                ) {
                    stickerSendClass = classDef.type
                    stickerSendMethod = m.name
                    stickerObjClass = params[3].toString()
                }
            }
        }

        if (reactionSendClass == null || reactionSendMethod == null ||
            reactionMsgClass == null || reactionModelClass == null
        ) {
            error("TextReaction reactionSendMethod not found")
        }
        val resolvedUriClass = stickerUriPrimaryClass ?: stickerUriFallbackClass
        val resolvedUriMethod = stickerUriPrimaryMethod ?: stickerUriFallbackMethod
        if (stickerSendClass == null || stickerSendMethod == null || stickerObjClass == null) {
            error("TextReaction stickerSendMethod not found")
        }

        injectSettingsMeta("trReactionSendClass", descriptorToClassName(reactionSendClass))
        injectSettingsMeta("trReactionSendMethod", reactionSendMethod)
        injectSettingsMeta("trReactionMsgClass", descriptorToClassName(reactionMsgClass))
        injectSettingsMeta("trReactionModelClass", descriptorToClassName(reactionModelClass))
        if (previewItemMethod != null) {
            injectSettingsMeta("trPreviewItemMethod", previewItemMethod)
        }
        if (pickerSelectedMethod != null) {
            injectSettingsMeta("trPickerSelectedMethod", pickerSelectedMethod)
        }
        if (resolvedUriClass != null && resolvedUriMethod != null) {
            injectSettingsMeta("trStickerUriClass", descriptorToClassName(resolvedUriClass))
            injectSettingsMeta("trStickerUriMethod", resolvedUriMethod)
        }
        injectSettingsMeta("trStickerSendClass", descriptorToClassName(stickerSendClass))
        injectSettingsMeta("trStickerSendMethod", stickerSendMethod)
        injectSettingsMeta("trStickerObjClass", descriptorToClassName(stickerObjClass))

        val reactionSheetMethod = findViewInitMethod(REACTION_SHEET_TYPE, "Landroid/widget/LinearLayout;")
        if (methodLocalCount(reactionSheetMethod) < 2) {
            error("ExpandReactionPickerBottomSheet viewInit method has fewer than 2 locals")
        }
        reactionSheetMethod.addInstructions(
            0,
            """
            move-object/from16 v0, p0
            move-object/from16 v1, p2
            invoke-static {v0, v1}, $TEXT_REACTION_STICKER_HELPER->onReactionSheetEnter(Ljava/lang/Object;Landroid/view/ViewGroup;)V
            """.trimIndent(),
        )
        if (reactionSheetMethod.returnType == "V") {
            addBeforeAllVoidReturns(
                reactionSheetMethod,
                "invoke-static {}, $TEXT_REACTION_STICKER_HELPER->onReactionSheetExit()V",
            )
        } else {
            addBeforeAllObjectReturns(reactionSheetMethod) {
                "invoke-static {}, $TEXT_REACTION_STICKER_HELPER->onReactionSheetExit()V"
            }
        }

        val mediaPickerMethod = findViewInitMethod(MEDIA_PICKER_TYPE, "Landroid/view/ViewGroup;")
        mediaPickerMethod.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, $TEXT_REACTION_STICKER_HELPER->onMediaPickerEnter(Ljava/lang/Object;)V",
        )
        addBeforeAllObjectReturns(mediaPickerMethod) { reg ->
            if (reg <= 15) {
                "invoke-static {v$reg}, $TEXT_REACTION_STICKER_HELPER->onMediaPickerExit(Landroid/view/View;)V"
            } else {
                "invoke-static/range {v$reg .. v$reg}, $TEXT_REACTION_STICKER_HELPER->onMediaPickerExit(Landroid/view/View;)V"
            }
        }

        val photoPreviewMethod = findViewInitMethod(PHOTO_PREVIEW_TYPE, "Landroid/view/ViewGroup;")
        photoPreviewMethod.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, $TEXT_REACTION_STICKER_HELPER->onPhotoPreviewEnter(Ljava/lang/Object;)V",
        )
        addBeforeAllObjectReturns(photoPreviewMethod) { reg ->
            if (reg <= 15) {
                "invoke-static {v$reg}, $TEXT_REACTION_STICKER_HELPER->onPhotoPreviewExit(Landroid/view/View;)V"
            } else {
                "invoke-static/range {v$reg .. v$reg}, $TEXT_REACTION_STICKER_HELPER->onPhotoPreviewExit(Landroid/view/View;)V"
            }
        }
    }
}
