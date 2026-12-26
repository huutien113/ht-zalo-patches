package io.github.huutien113.patches.zalo.settings

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.SETTINGS_BRIDGE_CLASS
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName

private const val TAB_ME_TYPE = "Lcom/zing/zalo/ui/maintab/me/TabMeView;"
private const val MAIN_TAB_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/MainTabView;"
private const val SETTING_V2_TYPE = "Lcom/zing/zalo/ui/settings/SettingV2View;"
private const val SETTING_PRIVATE_V2_TYPE = "Lcom/zing/zalo/ui/settings/SettingPrivateV2View;"
private const val ZDS_ACTION_BAR_TYPE = "Lcom/zing/zalo/zdesign/component/header/ZdsActionBar;"

@Suppress("unused")
val settingsPatch = bytecodePatch(
    name = "Settings menu",
    description = "Adds the HT Zalo Patches menu inside Zalo settings for dynamic patches.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val tabMeMutable = mutableClassDefBy(TAB_ME_TYPE)

        var fullZInsHooked = false
        for (m in tabMeMutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true && m.returnType == "Z") {
                if (methodHasAllStrings(m, listOf("features@tabme@fullzins@enable")) == true &&
                    methodHasAllLiterals(m, listOf(0L, 1L)) == true
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("EnableFullZInstant has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x0
                        return v0
                        """.trimIndent(),
                    )
                    fullZInsHooked = true
                }
            }
        }
        if (fullZInsHooked == false) {
            error("TabMeView EnableFullZInstant method not found")
        }

        var settingDataType: String? = null
        var trackingFieldName: String? = null
        var enumType: String? = null
        var separatorType: String? = null
        var getItemListHooked = false

        for (m in tabMeMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "Ljava/util/ArrayList;" &&
                methodHasAllStrings(
                    m,
                    listOf("tab_me_privacy", "tab_me_tool_storage", "tab_me_account_and_security", "tab_me_business_tools"),
                ) == true
            ) {
                val insns = m.implementation!!.instructions.toList()
                for (i in 0 until insns.size - 1) {
                    val insn = insns[i]
                    if (insn.opcode == Opcode.CONST_STRING && (insn is ReferenceInstruction) == true) {
                        val sRef = insn.reference
                        if ((sRef is StringReference) == true && sRef.string == "tab_me_privacy") {
                            val next = insns[i + 1]
                            if (next.opcode == Opcode.IPUT_OBJECT && (next is ReferenceInstruction) == true) {
                                val fRef = next.reference
                                if ((fRef is FieldReference) == true) {
                                    settingDataType = fRef.definingClass
                                    trackingFieldName = fRef.name
                                }
                            }
                        }
                    }
                    if (enumType == null && insn.opcode == Opcode.SGET_OBJECT && (insn is ReferenceInstruction) == true) {
                        val fRef = insn.reference
                        if ((fRef is FieldReference) == true && fRef.name == "PRIVACY") {
                            enumType = fRef.definingClass
                        }
                    }
                    if (separatorType == null && insn.opcode == Opcode.SGET_OBJECT && (insn is ReferenceInstruction) == true) {
                        val fRef = insn.reference
                        if ((fRef is FieldReference) == true && fRef.name == "UNKNOWN") {
                            val upper = Math.min(insns.size - 1, i + 12)
                            for (j in i + 1..upper) {
                                val candidate = insns[j]
                                if (candidate.opcode == Opcode.NEW_INSTANCE && (candidate is ReferenceInstruction) == true) {
                                    val tRef = candidate.reference
                                    if ((tRef is TypeReference) == true) {
                                        separatorType = tRef.type
                                        break
                                    }
                                }
                            }
                        }
                    }
                }
                addBeforeAllObjectReturns(m) { reg ->
                    if (reg <= 15) {
                        "invoke-static {v$reg}, $SETTINGS_BRIDGE_CLASS->injectTabMeItem(Ljava/util/ArrayList;)V"
                    } else {
                        "invoke-static/range {v$reg .. v$reg}, $SETTINGS_BRIDGE_CLASS->injectTabMeItem(Ljava/util/ArrayList;)V"
                    }
                }
                getItemListHooked = true
            }
        }
        if (getItemListHooked == false || settingDataType == null || trackingFieldName == null || enumType == null) {
            error("TabMeView GetItemList resolution failed")
        }

        var setDescMethodName = ""
        val settingDataClassDef = classDefByOrNull(settingDataType!!)
        if (settingDataClassDef != null) {
            for (m in settingDataClassDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;"
                ) {
                    setDescMethodName = m.name
                    break
                }
            }
        }

        var activityHostFieldName: String? = null
        var openView3MethodName: String? = null
        var curType: String? = tabMeMutable.superclass
        for (hop in 0 until 8) {
            if (curType == null || curType == "Ljava/lang/Object;") {
                break
            }
            val clsDef = classDefByOrNull(curType) ?: break
            var hasZaloViewString = false
            for (m in clsDef.methods) {
                if (methodHasAllStrings(m, listOf("Can't access ViewModels from detached fragment: ")) == true) {
                    hasZaloViewString = true
                    break
                }
            }
            if (hasZaloViewString == true) {
                for (f in clsDef.fields) {
                    if (AccessFlags.PUBLIC.isSet(f.accessFlags) == true && AccessFlags.STATIC.isSet(f.accessFlags) == false) {
                        val fieldTypeDef = classDefByOrNull(f.type) ?: continue
                        if (AccessFlags.INTERFACE.isSet(fieldTypeDef.accessFlags) == true) {
                            var hasGetIntent = false
                            var hasRunOnUi = false
                            var open3: String? = null
                            for (im in fieldTypeDef.methods) {
                                if (im.name == "getIntent") {
                                    hasGetIntent = true
                                } else if (im.name == "runOnUiThread") {
                                    hasRunOnUi = true
                                } else if (im.returnType == "V" && im.parameterTypes.size == 3) {
                                    if (im.parameterTypes[0].toString() == "Ljava/lang/Class;" &&
                                        im.parameterTypes[1].toString() == "Landroid/os/Bundle;" &&
                                        im.parameterTypes[2].toString() == "I"
                                    ) {
                                        open3 = im.name
                                    }
                                }
                            }
                            if (hasGetIntent == true && hasRunOnUi == true && open3 != null) {
                                activityHostFieldName = f.name
                                openView3MethodName = open3
                                break
                            }
                        }
                    }
                }
            }
            if (activityHostFieldName != null) {
                break
            }
            curType = clsDef.superclass
        }
        if (activityHostFieldName == null || openView3MethodName == null) {
            error("ActivityHost field or openView3 method not found on ZaloView hierarchy")
        }

        val onClickTargets = ArrayList<Pair<ClassDef, Method>>()
        val privacyFetchTargets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf("STR_SOURCE_START_VIEW", "EXTRA_FEATURE_ID", "tab_me_open_item"),
                    ) == true &&
                    methodHasAllLiterals(m, listOf(1350L)) == true
                ) {
                    onClickTargets.add(classDef to m)
                }
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodUsesFieldName(m, "str_getPrivacySettings_fromServer_fail") == true &&
                    methodHasAllLiterals(m, listOf(254L)) == true
                ) {
                    privacyFetchTargets.add(classDef to m)
                }
            }
        }
        if (onClickTargets.isEmpty() == true) {
            error("TabMe OnClickSettingData method not found")
        }
        for (pair in onClickTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name && m.returnType == "V" && m.parameterTypes.size == 1) {
                    if (methodLocalCount(m) < 1) {
                        error("OnClickSettingData has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p0 .. p1}, $SETTINGS_BRIDGE_CLASS->onTabMeItemClicked(Ljava/lang/Object;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_tabme_click
                        return-void
                        :continue_tabme_click
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in privacyFetchTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name && m.returnType == "V" && m.parameterTypes.isEmpty() == true) {
                    if (methodLocalCount(m) < 1) {
                        error("GetPrivacySettingsFromServer has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $SETTINGS_BRIDGE_CLASS->isInCustomSettings()Z
                        move-result v0
                        if-eqz v0, :continue_privacy_fetch
                        return-void
                        :continue_privacy_fetch
                        """.trimIndent(),
                    )
                }
            }
        }

        val settingV2Mutable = mutableClassDefBy(SETTING_V2_TYPE)
        var v2InflateHooked = false
        var v2InitHooked = false
        var v2TitleHooked = false
        var actionBarFieldName: String? = null
        var getViewManagerMethodName: String? = null
        var zaloViewManagerType: String? = null
        var openView4MethodName: String? = null

        for (m in settingV2Mutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                m.parameterTypes[1].toString() == "Landroid/widget/LinearLayout;" &&
                m.parameterTypes[2].toString() == "Landroid/os/Bundle;"
            ) {
                if (methodLocalCount(m) < 2) {
                    error("SettingV2View inflate has fewer than 2 local registers")
                }
                m.addInstructions(
                    0,
                    """
                    move-object/from16 v0, p0
                    move-object/from16 v1, p2
                    invoke-static {v0, v1}, $SETTINGS_BRIDGE_CLASS->onSettingV2Inflate(Ljava/lang/Object;Landroid/widget/LinearLayout;)V
                    """.trimIndent(),
                )
                v2InflateHooked = true
            } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                methodUsesFieldName(m, "zds_ic_leave_line_24") == true &&
                methodUsesFieldName(m, "zds_ic_shield_star_line_24") == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $SETTINGS_BRIDGE_CLASS->onSettingV2InitUIEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $SETTINGS_BRIDGE_CLASS->onSettingV2InitUIExit()V",
                )
                v2InitHooked = true
            } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                methodUsesFieldName(m, "setting_title") == true &&
                methodInvokes(m, ZDS_ACTION_BAR_TYPE, "setMiddleTitle") == true
            ) {
                val insns = m.implementation!!.instructions
                for (insn in insns) {
                    if (insn.opcode == Opcode.IGET_OBJECT && (insn is ReferenceInstruction) == true) {
                        val fRef = insn.reference
                        if ((fRef is FieldReference) == true && fRef.type == ZDS_ACTION_BAR_TYPE) {
                            actionBarFieldName = fRef.name
                            break
                        }
                    }
                }
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $SETTINGS_BRIDGE_CLASS->onSettingV2ActionBarEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $SETTINGS_BRIDGE_CLASS->onSettingV2ActionBarExit()V",
                )
                v2TitleHooked = true
            } else if (getViewManagerMethodName == null && m.returnType == "V" && m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/view/View;"
            ) {
                val impl = m.implementation
                if (impl != null) {
                    val insns = impl.instructions.toList()
                    for (i in 0 until insns.size) {
                        val insn = insns[i]
                        if ((insn is ReferenceInstruction) == true) {
                            val mRef = insn.reference
                            if ((mRef is MethodReference) == true &&
                                mRef.returnType == "V" &&
                                mRef.parameterTypes.size == 4 &&
                                mRef.parameterTypes[0].toString() == "Ljava/lang/Class;" &&
                                mRef.parameterTypes[1].toString() == "Landroid/os/Bundle;" &&
                                mRef.parameterTypes[2].toString() == "I" &&
                                mRef.parameterTypes[3].toString() == "Z"
                            ) {
                                zaloViewManagerType = mRef.definingClass
                                openView4MethodName = mRef.name
                                val lower = Math.max(0, i - 10)
                                for (j in i - 1 downTo lower) {
                                    val prev = insns[j]
                                    if ((prev is ReferenceInstruction) == true) {
                                        val prevRef = prev.reference
                                        if ((prevRef is MethodReference) == true &&
                                            prevRef.returnType == zaloViewManagerType &&
                                            prevRef.parameterTypes.isEmpty() == true
                                        ) {
                                            getViewManagerMethodName = prevRef.name
                                            break
                                        }
                                    }
                                }
                                if (getViewManagerMethodName != null) {
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }
        if (v2InflateHooked == false || v2InitHooked == false || v2TitleHooked == false ||
            actionBarFieldName == null || getViewManagerMethodName == null || zaloViewManagerType == null || openView4MethodName == null
        ) {
            error("SettingV2View hook resolution failed")
        }

        val settingPrivateMutable = mutableClassDefBy(SETTING_PRIVATE_V2_TYPE)
        var privInflateHooked = false
        var privInitHooked = false
        var privTitleHooked = false

        for (m in settingPrivateMutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                m.parameterTypes[1].toString() == "Landroid/widget/LinearLayout;" &&
                m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                methodHasAllStrings(m, listOf("EXTRA_CURRENT_SEEN_SETTING")) == true
            ) {
                if (methodLocalCount(m) < 2) {
                    error("SettingPrivateV2View inflate has fewer than 2 local registers")
                }
                m.addInstructions(
                    0,
                    """
                    move-object/from16 v0, p0
                    move-object/from16 v1, p2
                    invoke-static {v0, v1}, $SETTINGS_BRIDGE_CLASS->onSettingPrivateInflate(Ljava/lang/Object;Landroid/widget/LinearLayout;)V
                    """.trimIndent(),
                )
                privInflateHooked = true
            } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                methodHasAllStrings(m, listOf("SETTING_PRIVACY_APP", "display_seen_status")) == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $SETTINGS_BRIDGE_CLASS->onSettingPrivateInitUIEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $SETTINGS_BRIDGE_CLASS->onSettingPrivateInitUIExit()V",
                )
                privInitHooked = true
            } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                methodUsesFieldName(m, "str_title_setting_private") == true &&
                methodInvokes(m, ZDS_ACTION_BAR_TYPE, "setMiddleTitle") == true
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $SETTINGS_BRIDGE_CLASS->onSettingPrivateActionBarEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $SETTINGS_BRIDGE_CLASS->onSettingPrivateActionBarExit()V",
                )
                privTitleHooked = true
            }
        }
        if (privInflateHooked == false || privInitHooked == false || privTitleHooked == false) {
            error("SettingPrivateV2View hook resolution failed")
        }

        injectSettingsMeta("settingDataClass", descriptorToClassName(settingDataType!!))
        injectSettingsMeta("trackingField", trackingFieldName!!)
        injectSettingsMeta("enumClass", descriptorToClassName(enumType!!))
        injectSettingsMeta("setDescMethod", setDescMethodName)
        if (separatorType != null) {
            injectSettingsMeta("separatorClass", descriptorToClassName(separatorType!!))
        }
        injectSettingsMeta("activityHostField", activityHostFieldName!!)
        injectSettingsMeta("openView3Method", openView3MethodName!!)
        injectSettingsMeta("actionBarField", actionBarFieldName!!)
        injectSettingsMeta("getViewManagerMethod", getViewManagerMethodName!!)
        injectSettingsMeta("zaloViewManagerClass", descriptorToClassName(zaloViewManagerType!!))
        injectSettingsMeta("openView4Method", openView4MethodName!!)

        val mainTabMutable = mutableClassDefBy(MAIN_TAB_VIEW_TYPE)
        var exactMainOnCreateView: app.morphe.patcher.util.proxy.mutableTypes.MutableMethod? = null
        var fallbackMainOnCreateView: app.morphe.patcher.util.proxy.mutableTypes.MutableMethod? = null
        for (m in mainTabMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                m.parameterTypes[1].toString() == "Landroid/view/ViewGroup;" &&
                m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                m.implementation != null
            ) {
                if (fallbackMainOnCreateView == null) {
                    fallbackMainOnCreateView = m
                }
                if (methodHasAllStrings(m, listOf("onCreateView")) == true) {
                    exactMainOnCreateView = m
                    break
                }
            }
        }
        val targetMainOnCreateView = exactMainOnCreateView ?: fallbackMainOnCreateView
            ?: error("MainTabView.onCreateView method not found")
        targetMainOnCreateView.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, $SETTINGS_BRIDGE_CLASS->onMainTabViewEnter(Ljava/lang/Object;)V",
        )
        addBeforeAllObjectReturns(targetMainOnCreateView) { reg ->
            if (reg <= 15) {
                "invoke-static {v$reg}, $SETTINGS_BRIDGE_CLASS->onMainTabViewCreated(Landroid/view/View;)V"
            } else {
                "invoke-static/range {v$reg .. v$reg}, $SETTINGS_BRIDGE_CLASS->onMainTabViewCreated(Landroid/view/View;)V"
            }
        }
    }
}
