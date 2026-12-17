package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val DOWNLOAD_MEDIA_HELPER = "Lio/github/huutien113/extension/zalo/media/DownloadMediaHelper;"
private const val MENU_VIEW_TYPE = "Lcom/zing/zalo/social/features/menu_feed/BottomSheetMenuView;"
private const val BUNDLE_DATA_TYPE = "Lcom/zing/zalo/social/features/menu_feed/model/BottomSheetMenuBundleData;"
private const val VIDEO_SHEET_TYPE = "Lcom/zing/zalo/shortvideo/ui/component/bts/VideoActionBottomSheet;"
private const val VIDEO_ENTITY_TYPE = "Lcom/zing/zalo/shortvideo/domain/entity/content/Video;"
private const val BOTTOM_SHEET_LAYOUT_TYPE = "Lcom/zing/zalo/shortvideo/ui/component/bts/BottomSheetLayout;"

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

private fun isTypeOrSuperclass(definingClass: String, targetClass: ClassDef): Boolean {
    if (definingClass == targetClass.type) {
        return true
    }
    var cur = targetClass.superclass
    for (hop in 0 until 5) {
        if (cur == null || cur == "Ljava/lang/Object;") {
            break
        }
        if (definingClass == cur) {
            return true
        }
        val cls = classDefByOrNull(cur) ?: break
        cur = cls.superclass
    }
    return false
}

private fun findTenArgFactory(companionCls: ClassDef, itemType: String): Method? {
    for (m in companionCls.methods) {
        if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
            m.returnType == itemType &&
            m.parameterTypes.size == 10 &&
            m.parameterTypes[0].toString() == companionCls.type &&
            m.parameterTypes[1].toString() == "I" &&
            m.parameterTypes[2].toString() == "I" &&
            m.parameterTypes[3].toString() == "Ljava/lang/String;" &&
            m.parameterTypes[4].toString() == "Ljava/lang/String;" &&
            m.parameterTypes[5].toString() == "Z" &&
            m.parameterTypes[9].toString() == "I"
        ) {
            return m
        }
    }
    return null
}

private fun extractMenuItemFieldsFromFactory(factoryMethod: Method, itemCls: ClassDef): Map<String, String> {
    val result = HashMap<String, String>()
    val impl = factoryMethod.implementation ?: return result
    val localCount = methodLocalCount(factoryMethod)
    val regToParam = HashMap<Int, Int>()
    for (idx in 1..4) {
        regToParam[localCount + idx] = idx
    }
    for (insn in impl.instructions) {
        if ((insn.opcode == Opcode.MOVE || insn.opcode == Opcode.MOVE_FROM16 || insn.opcode == Opcode.MOVE_16 ||
                insn.opcode == Opcode.MOVE_OBJECT || insn.opcode == Opcode.MOVE_OBJECT_FROM16 || insn.opcode == Opcode.MOVE_OBJECT_16) &&
            (insn is TwoRegisterInstruction) == true
        ) {
            val mapped = regToParam[insn.registerB]
            if (mapped != null) {
                regToParam[insn.registerA] = mapped
            } else {
                regToParam.remove(insn.registerA)
            }
        } else if ((insn.opcode == Opcode.IPUT || insn.opcode == Opcode.IPUT_OBJECT) &&
            (insn is TwoRegisterInstruction) == true &&
            (insn is ReferenceInstruction) == true
        ) {
            val fRef = insn.reference
            if ((fRef is FieldReference) == true && isTypeOrSuperclass(fRef.definingClass, itemCls) == true) {
                val pIdx = regToParam[insn.registerA]
                if (pIdx == 1 && result.containsKey("id") == false && fRef.type == "I") {
                    result["id"] = fRef.name
                } else if (pIdx == 2 && result.containsKey("icon") == false && fRef.type == "I") {
                    result["icon"] = fRef.name
                } else if (pIdx == 3 && result.containsKey("title") == false && fRef.type == "Ljava/lang/String;") {
                    result["title"] = fRef.name
                } else if (pIdx == 4 && result.containsKey("subtitle") == false && fRef.type == "Ljava/lang/String;") {
                    result["subtitle"] = fRef.name
                }
            }
        }
    }
    return result
}

private fun isShortRowClassStrict(cls: ClassDef): Boolean {
    for (m in cls.methods) {
        if (m.name == "<init>" &&
            m.returnType == "V" &&
            m.parameterTypes.size == 6 &&
            m.parameterTypes[0].toString() == "I" &&
            m.parameterTypes[2].toString() == "Ljava/lang/Integer;" &&
            m.parameterTypes[3].toString() == "Ljava/lang/String;" &&
            m.parameterTypes[4].toString() == "Ljava/lang/String;" &&
            m.parameterTypes[5].toString() == "Ljava/lang/String;"
        ) {
            return true
        }
    }
    return false
}

private fun isShortRowClassRelaxed(cls: ClassDef): Boolean {
    for (m in cls.methods) {
        if (m.name != "<init>" || m.returnType != "V") {
            continue
        }
        if (AccessFlags.SYNTHETIC.isSet(m.accessFlags) == true) {
            continue
        }
        val params = m.parameterTypes
        if (params.size < 4) {
            continue
        }
        val lastParam = params[params.size - 1].toString()
        if (lastParam.endsWith("DefaultConstructorMarker;") == true) {
            continue
        }
        var hasInt = false
        var hasInteger = false
        var stringCount = 0
        var hasShortVideoParam = false
        for (p in params) {
            val pt = p.toString()
            if (pt == "I") {
                hasInt = true
            } else if (pt == "Ljava/lang/Integer;") {
                hasInteger = true
            } else if (pt == "Ljava/lang/String;") {
                stringCount = stringCount + 1
            } else if (pt.startsWith("Lcom/zing/zalo/shortvideo/") == true) {
                hasShortVideoParam = true
            }
        }
        if (hasInt == true && stringCount >= 1 && (hasInteger == true || stringCount >= 2 || hasShortVideoParam == true)) {
            return true
        }
    }
    var hasShortVideoField = false
    for (f in cls.fields) {
        if (f.type.startsWith("Lcom/zing/zalo/shortvideo/") == true) {
            hasShortVideoField = true
            break
        }
    }
    if (hasShortVideoField == true) {
        for (m in cls.methods) {
            if (m.name == "<init>" && m.returnType == "V" && AccessFlags.SYNTHETIC.isSet(m.accessFlags) == false && m.parameterTypes.size >= 4) {
                var hasInt = false
                var hasStr = false
                for (p in m.parameterTypes) {
                    if (p.toString() == "I") {
                        hasInt = true
                    } else if (p.toString() == "Ljava/lang/String;") {
                        hasStr = true
                    }
                }
                if (hasInt == true && hasStr == true) {
                    return true
                }
            }
        }
    }
    return false
}

private fun isShortClickFallbackMethod(m: Method): Boolean {
    if (AccessFlags.STATIC.isSet(m.accessFlags) == true || AccessFlags.SYNTHETIC.isSet(m.accessFlags) == true) {
        return false
    }
    if (m.name == "<init>" || m.name == "<clinit>" || m.returnType != "V" || m.parameterTypes.size != 1) {
        return false
    }
    val impl = m.implementation ?: return false
    val pType = m.parameterTypes[0].toString()
    if (pType.startsWith("L") == false ||
        pType.startsWith("Landroid/") == true ||
        pType.startsWith("Ljava/") == true ||
        pType.startsWith("Lkotlin/") == true ||
        pType.startsWith("Landroidx/") == true
    ) {
        return false
    }
    var readsSheetField = false
    var invokesHandler = false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        if (insn.opcode == Opcode.IGET_OBJECT) {
            val fRef = insn.reference
            if ((fRef is FieldReference) == true && fRef.definingClass == VIDEO_SHEET_TYPE) {
                readsSheetField = true
            }
        } else if (insn.opcode == Opcode.INVOKE_INTERFACE || insn.opcode == Opcode.INVOKE_VIRTUAL) {
            invokesHandler = true
        }
    }
    return readsSheetField == true && invokesHandler == true
}

private fun extractShortRowIdField(rowCls: ClassDef): String? {
    for (m in rowCls.methods) {
        if (m.name == "<init>" &&
            m.returnType == "V" &&
            m.parameterTypes.size >= 4 &&
            AccessFlags.SYNTHETIC.isSet(m.accessFlags) == false &&
            m.implementation != null
        ) {
            var intParamOffset = -1
            var regOffset = 1
            for (i in 0 until m.parameterTypes.size) {
                val pt = m.parameterTypes[i].toString()
                if (pt == "I") {
                    intParamOffset = regOffset
                    break
                }
                if (pt == "J" || pt == "D") {
                    regOffset = regOffset + 2
                } else {
                    regOffset = regOffset + 1
                }
            }
            if (intParamOffset < 0) {
                continue
            }
            val localCount = methodLocalCount(m)
            var intParamReg = localCount + intParamOffset
            for (insn in m.implementation!!.instructions) {
                if ((insn.opcode == Opcode.MOVE || insn.opcode == Opcode.MOVE_FROM16 || insn.opcode == Opcode.MOVE_16) &&
                    (insn is TwoRegisterInstruction) == true &&
                    insn.registerB == intParamReg
                ) {
                    intParamReg = insn.registerA
                } else if (insn.opcode == Opcode.IPUT &&
                    (insn is TwoRegisterInstruction) == true &&
                    (insn is ReferenceInstruction) == true &&
                    insn.registerA == intParamReg
                ) {
                    val fRef = insn.reference
                    if ((fRef is FieldReference) == true && fRef.definingClass == rowCls.type && fRef.type == "I") {
                        return fRef.name
                    }
                }
            }
        }
    }
    for (f in rowCls.fields) {
        if (AccessFlags.STATIC.isSet(f.accessFlags) == false && f.type == "I") {
            return f.name
        }
    }
    return null
}

private fun resolveShortDismissMethod(sheetCls: ClassDef): String? {
    var cur = sheetCls.superclass
    for (hop in 0 until 5) {
        if (cur == null || cur == "Ljava/lang/Object;") {
            break
        }
        val cls = classDefByOrNull(cur) ?: break
        for (m in cls.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                for (insn in m.implementation!!.instructions) {
                    if ((insn is ReferenceInstruction) == true) {
                        val ref = insn.reference
                        if ((ref is MethodReference) == true && ref.definingClass == BOTTOM_SHEET_LAYOUT_TYPE) {
                            return m.name
                        }
                    }
                }
            }
        }
        cur = cls.superclass
    }
    return null
}

@Suppress("unused")
val downloadMediaPatch = bytecodePatch(
    name = "Download media",
    description = "Adds download options to feed posts, photos, videos, stories, and Zalo Short Video.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, activityResultHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("download_media")

        val menuViewCls = classDefByOrNull(MENU_VIEW_TYPE)
            ?: error("DownloadMedia: BottomSheetMenuView not found")
        val bundleDataCls = classDefByOrNull(BUNDLE_DATA_TYPE)
            ?: error("DownloadMedia: BottomSheetMenuBundleData not found")

        var sheetTypeFieldName: String? = null
        for (f in bundleDataCls.fields) {
            if (AccessFlags.STATIC.isSet(f.accessFlags) == false && f.type == "I") {
                sheetTypeFieldName = f.name
                break
            }
        }
        if (sheetTypeFieldName == null) {
            error("DownloadMedia: sheetTypeField not found on BottomSheetMenuBundleData")
        }

        var viewfullMethod: Method? = null
        var presenterGetter: Method? = null
        for (m in menuViewCls.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/os/Bundle;" &&
                methodHasAllStrings(m, listOf("EXTRA_BUNDLE_DATA", "hiddenAreaHeight")) == true
            ) {
                viewfullMethod = m
            }
            if (presenterGetter == null &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.parameterTypes.isEmpty() == true &&
                m.returnType.startsWith("L") == true
            ) {
                val retCls = classDefByOrNull(m.returnType)
                if (retCls != null) {
                    var hasBundle = false
                    for (f in retCls.fields) {
                        if (f.type == BUNDLE_DATA_TYPE) {
                            hasBundle = true
                            break
                        }
                    }
                    if (hasBundle == true) {
                        presenterGetter = m
                    }
                }
            }
        }
        val resolvedViewfull = viewfullMethod
            ?: error("DownloadMedia: BottomSheetMenuView setup method not found")
        val resolvedPresenterGetter = presenterGetter
            ?: error("DownloadMedia: BottomSheetMenuView presenter getter not found")

        val presenterCls = classDefByOrNull(resolvedPresenterGetter.returnType)
            ?: error("DownloadMedia: Presenter class not found")
        var presenterBundleFieldName: String? = null
        var presenterItemsFieldName: String? = null
        for (f in presenterCls.fields) {
            if (AccessFlags.STATIC.isSet(f.accessFlags) == false) {
                if (f.type == BUNDLE_DATA_TYPE && presenterBundleFieldName == null) {
                    presenterBundleFieldName = f.name
                } else if ((f.type == "Ljava/util/List;" || f.type == "Ljava/util/ArrayList;") && presenterItemsFieldName == null) {
                    presenterItemsFieldName = f.name
                }
            }
        }
        if (presenterBundleFieldName == null || presenterItemsFieldName == null) {
            error("DownloadMedia: presenter bundle/items fields not found")
        }

        var clickMethod: Method? = null
        var itemCls: ClassDef? = null
        var companionCls: ClassDef? = null
        var factoryMethod: Method? = null
        for (m in menuViewCls.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.implementation != null
            ) {
                val paramType = m.parameterTypes[0].toString()
                if (paramType.startsWith("L") == false || paramType.startsWith("Landroid/") == true || paramType.startsWith("Ljava/") == true) {
                    continue
                }
                val candidateCls = classDefByOrNull(paramType) ?: continue
                for (sf in candidateCls.staticFields) {
                    if (sf.name == "Companion" && sf.type.startsWith("L") == true) {
                        val comp = classDefByOrNull(sf.type) ?: continue
                        val fac = findTenArgFactory(comp, paramType)
                        if (fac != null) {
                            clickMethod = m
                            itemCls = candidateCls
                            companionCls = comp
                            factoryMethod = fac
                            break
                        }
                    }
                }
                if (clickMethod != null) {
                    break
                }
            }
        }
        val resolvedClickMethod = clickMethod
            ?: error("DownloadMedia: BottomSheetMenuView click method not found")
        val resolvedItemCls = itemCls
            ?: error("DownloadMedia: Menu item class not found")
        val resolvedCompanionCls = companionCls
            ?: error("DownloadMedia: Menu item Companion class not found")
        val resolvedFactoryMethod = factoryMethod
            ?: error("DownloadMedia: Menu item 10-arg factory method not found")

        val itemFieldMap = extractMenuItemFieldsFromFactory(resolvedFactoryMethod, resolvedItemCls)

        var storyClassType: String? = null
        var storyJsonMethodName: String? = null
        var feedClassType: String? = null
        var feedJsonMethodName: String? = null
        var jxlDecoderClassType: String? = null

        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (jxlDecoderClassType == null &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.name == "jxlGetErrorCode" &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "D"
                ) {
                    jxlDecoderClassType = classDef.type
                }
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Lorg/json/JSONObject;" &&
                    m.parameterTypes.isEmpty() == true
                ) {
                    if (storyJsonMethodName == null &&
                        methodHasAllStrings(m, listOf("urlHls", "serverFileId", "delayTime")) == true
                    ) {
                        storyClassType = classDef.type
                        storyJsonMethodName = m.name
                    }
                    if (feedJsonMethodName == null &&
                        methodHasAllStrings(m, listOf("fid", "ftype", "feed_title", "content")) == true
                    ) {
                        feedClassType = classDef.type
                        feedJsonMethodName = m.name
                    }
                }
            }
        }
        if (storyClassType == null || storyJsonMethodName == null) {
            error("DownloadMedia: Story JSON method not found")
        }
        if (feedClassType == null || feedJsonMethodName == null) {
            error("DownloadMedia: Feed JSON method not found")
        }

        val mutMenuView = mutableClassDefBy(menuViewCls)
        var viewfullHooked = false
        var clickHooked = false
        for (m in mutMenuView.methods) {
            if (methodSignatureMatches(m, resolvedViewfull) == true && m.implementation != null) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $DOWNLOAD_MEDIA_HELPER->onBottomSheetMenuEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $DOWNLOAD_MEDIA_HELPER->onBottomSheetMenuExit()V",
                )
                viewfullHooked = true
            } else if (methodSignatureMatches(m, resolvedClickMethod) == true && m.implementation != null) {
                if (methodLocalCount(m) < 1) {
                    error("BottomSheetMenuView click method has fewer than 1 local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "continue_bottom_sheet_click",
                    """
                    invoke-static/range {p0 .. p1}, $DOWNLOAD_MEDIA_HELPER->onBottomSheetMenuClick(Ljava/lang/Object;Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :continue_bottom_sheet_click
                    return-void
                    """.trimIndent(),
                )
                clickHooked = true
            }
        }
        if (viewfullHooked == false || clickHooked == false) {
            error("DownloadMedia: Failed to hook BottomSheetMenuView methods")
        }

        val videoSheetCls = classDefByOrNull(VIDEO_SHEET_TYPE)

        var shortBuildMethod: Method? = null
        var shortListBuilderRef: MethodReference? = null
        var strictClickMethod: Method? = null
        var strictRowCls: ClassDef? = null
        var relaxedClickMethod: Method? = null
        var relaxedRowCls: ClassDef? = null
        var fallbackClickMethod: Method? = null
        var fallbackRowCls: ClassDef? = null

        if (videoSheetCls != null) {
            for (m in videoSheetCls.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Landroid/view/View;" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                    m.parameterTypes[1].toString() == "Landroid/view/ViewGroup;" &&
                    m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                    m.implementation != null
                ) {
                    shortBuildMethod = m
                    for (insn in m.implementation!!.instructions) {
                        if ((insn is ReferenceInstruction) == true) {
                            val ref = insn.reference
                            if ((ref is MethodReference) == true &&
                                (ref.returnType == "Ljava/util/ArrayList;" || ref.returnType == "Ljava/util/List;") &&
                                ref.definingClass.startsWith("Ljava/") == false &&
                                ref.definingClass.startsWith("Landroid/") == false &&
                                ref.definingClass.startsWith("Lkotlin/") == false
                            ) {
                                shortListBuilderRef = ref
                                break
                            }
                        }
                    }
                }
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    AccessFlags.SYNTHETIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.name != "<init>" &&
                    m.implementation != null
                ) {
                    val pType = m.parameterTypes[0].toString()
                    if (pType.startsWith("L") == true &&
                        pType.startsWith("Landroid/") == false &&
                        pType.startsWith("Ljava/") == false &&
                        pType.startsWith("Lkotlin/") == false &&
                        pType.startsWith("Landroidx/") == false
                    ) {
                        val candidateRow = classDefByOrNull(pType)
                        if (candidateRow != null) {
                            if (strictClickMethod == null && isShortRowClassStrict(candidateRow) == true) {
                                strictClickMethod = m
                                strictRowCls = candidateRow
                            } else if (relaxedClickMethod == null && isShortRowClassRelaxed(candidateRow) == true) {
                                relaxedClickMethod = m
                                relaxedRowCls = candidateRow
                            } else if (fallbackClickMethod == null && isShortClickFallbackMethod(m) == true) {
                                fallbackClickMethod = m
                                fallbackRowCls = candidateRow
                            }
                        }
                    }
                }
            }
        }

        val resolvedShortBuild = shortBuildMethod
        val resolvedShortListRef = shortListBuilderRef
        val resolvedShortClick = strictClickMethod ?: relaxedClickMethod ?: fallbackClickMethod
        val resolvedShortRowCls = strictRowCls ?: relaxedRowCls ?: fallbackRowCls
        val shortListCls = if (resolvedShortListRef != null) {
            classDefByOrNull(resolvedShortListRef.definingClass)
        } else {
            null
        }

        var shortHandlerFieldName: String? = null
        var shortRowIdFieldName: String? = null
        var shortDismissMethodName: String? = null
        val videoUrlFields = ArrayList<String>()

        if (videoSheetCls != null &&
            resolvedShortBuild != null &&
            resolvedShortListRef != null &&
            shortListCls != null &&
            resolvedShortClick != null &&
            resolvedShortRowCls != null
        ) {
            for (insn in resolvedShortClick.implementation!!.instructions) {
                if (insn.opcode == Opcode.IGET_OBJECT && (insn is ReferenceInstruction) == true) {
                    val fRef = insn.reference
                    if ((fRef is FieldReference) == true && fRef.definingClass == VIDEO_SHEET_TYPE) {
                        shortHandlerFieldName = fRef.name
                        break
                    }
                }
            }
            shortRowIdFieldName = extractShortRowIdField(resolvedShortRowCls)
            shortDismissMethodName = resolveShortDismissMethod(videoSheetCls)

            val videoCls = classDefByOrNull(VIDEO_ENTITY_TYPE)
            if (videoCls != null) {
                for (m in videoCls.methods) {
                    if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                        m.returnType == "Z" &&
                        m.parameterTypes.isEmpty() == true &&
                        methodHasAllStrings(m, listOf("null")) == true &&
                        m.implementation != null
                    ) {
                        for (insn in m.implementation!!.instructions) {
                            if (insn.opcode == Opcode.IGET_OBJECT && (insn is ReferenceInstruction) == true) {
                                val fRef = insn.reference
                                if ((fRef is FieldReference) == true &&
                                    fRef.definingClass == VIDEO_ENTITY_TYPE &&
                                    fRef.type == "Ljava/lang/String;" &&
                                    videoUrlFields.contains(fRef.name) == false
                                ) {
                                    videoUrlFields.add(fRef.name)
                                }
                            }
                        }
                        if (videoUrlFields.isNotEmpty() == true) {
                            break
                        }
                    }
                }
            }

            val mutVideoSheet = mutableClassDefBy(videoSheetCls)
            var shortBuildHooked = false
            var shortClickHooked = false
            for (m in mutVideoSheet.methods) {
                if (methodSignatureMatches(m, resolvedShortBuild) == true && m.implementation != null) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p0 .. p0}, $DOWNLOAD_MEDIA_HELPER->onShortVideoBuildEnter(Ljava/lang/Object;)V",
                    )
                    addBeforeAllObjectReturns(m) { _ ->
                        "invoke-static {}, $DOWNLOAD_MEDIA_HELPER->onShortVideoBuildExit()V"
                    }
                    shortBuildHooked = true
                } else if (methodSignatureMatches(m, resolvedShortClick) == true && m.implementation != null) {
                    if (methodLocalCount(m) >= 1) {
                        addEntryWithContinueLabel(
                            m,
                            "continue_short_click",
                            """
                            invoke-static/range {p0 .. p1}, $DOWNLOAD_MEDIA_HELPER->onShortVideoRowClick(Ljava/lang/Object;Ljava/lang/Object;)Z
                            move-result v0
                            if-eqz v0, :continue_short_click
                            return-void
                            """.trimIndent(),
                        )
                        shortClickHooked = true
                    }
                }
            }

            if (shortBuildHooked == true && shortClickHooked == true) {
                val mutShortListCls = mutableClassDefBy(shortListCls)
                var shortListHooked = false
                for (m in mutShortListCls.methods) {
                    if (m.name == resolvedShortListRef.name &&
                        m.returnType == resolvedShortListRef.returnType &&
                        m.parameterTypes.size == resolvedShortListRef.parameterTypes.size &&
                        m.implementation != null
                    ) {
                        var sameParams = true
                        for (i in 0 until m.parameterTypes.size) {
                            if (m.parameterTypes[i].toString() != resolvedShortListRef.parameterTypes[i].toString()) {
                                sameParams = false
                                break
                            }
                        }
                        if (sameParams == true) {
                            addBeforeAllObjectReturns(m) { reg ->
                                if (reg <= 15) {
                                    "invoke-static {v$reg}, $DOWNLOAD_MEDIA_HELPER->onShortListBuilt(Ljava/lang/Object;)V"
                                } else {
                                    "invoke-static/range {v$reg .. v$reg}, $DOWNLOAD_MEDIA_HELPER->onShortListBuilt(Ljava/lang/Object;)V"
                                }
                            }
                            shortListHooked = true
                        }
                    }
                }
                if (shortListHooked == true) {
                    if (shortHandlerFieldName != null) {
                        injectSettingsMeta("svHandlerField", shortHandlerFieldName)
                    }
                    injectSettingsMeta("svRowClass", descriptorToClassName(resolvedShortRowCls.type))
                    injectSettingsMeta("svRowIdField", shortRowIdFieldName ?: "a")
                    injectSettingsMeta("svDismissMethod", shortDismissMethodName ?: "w6")
                    if (videoUrlFields.size >= 1) {
                        injectSettingsMeta("svVideoHlsField", videoUrlFields[0])
                    }
                    if (videoUrlFields.size >= 2) {
                        injectSettingsMeta("svVideoDirectField", videoUrlFields[1])
                    }
                }
            }
        }

        injectSettingsMeta("dmPresenterGetter", resolvedPresenterGetter.name)
        injectSettingsMeta("dmPresenterBundleField", presenterBundleFieldName!!)
        injectSettingsMeta("dmPresenterItemsField", presenterItemsFieldName!!)
        injectSettingsMeta("dmSheetTypeField", sheetTypeFieldName!!)
        injectSettingsMeta("dmItemClass", descriptorToClassName(resolvedItemCls.type))
        injectSettingsMeta("dmItemCompanionClass", descriptorToClassName(resolvedCompanionCls.type))
        injectSettingsMeta("dmItemFactoryMethod", resolvedFactoryMethod.name)
        injectSettingsMeta("dmItemIdField", itemFieldMap["id"] ?: "a")
        injectSettingsMeta("dmItemIconField", itemFieldMap["icon"] ?: "c")
        injectSettingsMeta("dmItemTitleField", itemFieldMap["title"] ?: "e")
        injectSettingsMeta("dmItemSubtitleField", itemFieldMap["subtitle"] ?: "f")
        injectSettingsMeta("dmCloseMethod", "close")
        injectSettingsMeta("dmStoryClass", descriptorToClassName(storyClassType!!))
        injectSettingsMeta("dmStoryJsonMethod", storyJsonMethodName!!)
        injectSettingsMeta("dmFeedClass", descriptorToClassName(feedClassType!!))
        injectSettingsMeta("dmFeedJsonMethod", feedJsonMethodName!!)
        if (jxlDecoderClassType != null) {
            injectSettingsMeta("dmJxlDecoderClass", descriptorToClassName(jxlDecoderClassType!!))
        }
    }
}
