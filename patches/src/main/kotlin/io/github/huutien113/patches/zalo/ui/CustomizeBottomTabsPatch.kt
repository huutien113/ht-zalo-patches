package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val UI_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ui/UiTweaksHelper;"

@Suppress("unused")
val customizeBottomTabsPatch = bytecodePatch(
    name = "Customize bottom tabs",
    description = "Adds UI settings to show or hide bottom navigation tabs.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("customize_bottom_tabs")

        val prefTargets = ArrayList<Pair<ClassDef, String>>()
        val tabMoreTargets = ArrayList<Pair<ClassDef, String>>()
        val tabDiscoveryTargets = ArrayList<Pair<ClassDef, String>>()
        val navTabEnumTargets = ArrayList<Pair<ClassDef, Method>>()
        val navTabListTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (m.returnType == "V" &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("ENABLE_GROUP_TAB", "ENABLE_TIMELINE_TAB")) == true &&
                    methodUsesFieldName(m, "PHONEBOOK") == true &&
                    methodUsesFieldName(m, "TIMELINE") == true
                ) {
                    navTabEnumTargets.add(classDef to m)
                } else if (m.returnType == "Ljava/util/ArrayList;" &&
                    methodHasAllStrings(m, listOf("ENABLE_GROUP_TAB", "ENABLE_TIMELINE_TAB")) == true
                ) {
                    navTabListTargets.add(classDef to m)
                }

                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                    AccessFlags.STATIC.isSet(m.accessFlags) == false
                ) {
                    continue
                }
                if (m.returnType == "I" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("get XML preference -> force to db, need clean code: %s")) == true
                ) {
                    prefTargets.add(classDef to m.name)
                } else if (m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Lorg/json/JSONObject;" &&
                    methodHasAllStrings(m, listOf("enable_tabmore", "CONFIG_TABMORE")) == true
                ) {
                    tabMoreTargets.add(classDef to m.name)
                } else if (m.returnType == "V" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Lorg/json/JSONObject;" &&
                    m.parameterTypes[1].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("enable_tabdiscovery", "enable_streamline", "CONFIG_TABDISCOVERY")) == true
                ) {
                    tabDiscoveryTargets.add(classDef to m.name)
                }
            }
        }

        if (prefTargets.isEmpty() == true) {
            error("CustomizeBottomTabs int pref target method not found")
        }
        if (tabMoreTargets.isEmpty() == true) {
            error("CustomizeBottomTabs tabmore target method not found")
        }
        if (tabDiscoveryTargets.isEmpty() == true) {
            error("CustomizeBottomTabs tabdiscovery target method not found")
        }

        for (pair in prefTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("CustomizeBottomTabs int pref method has fewer than 1 local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "continue_bottom_tab_pref",
                        """
                        invoke-static/range {p1 .. p1}, $UI_HELPER_CLASS->overrideBottomTabIntPref(Ljava/lang/String;)I
                        move-result v0
                        if-ltz v0, :continue_bottom_tab_pref
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in tabMoreTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Lorg/json/JSONObject;" &&
                    m.implementation != null
                ) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p0 .. p0}, $UI_HELPER_CLASS->overrideTabMoreJson(Lorg/json/JSONObject;)V",
                    )
                }
            }
        }

        for (pair in tabDiscoveryTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Lorg/json/JSONObject;" &&
                    m.parameterTypes[1].toString() == "Z" &&
                    m.implementation != null
                ) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p0 .. p0}, $UI_HELPER_CLASS->overrideTabDiscoveryJson(Lorg/json/JSONObject;)V",
                    )
                }
            }
        }

        var navTabsHooked = 0
        for (pair in navTabEnumTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.isEmpty() == true &&
                    m.implementation != null
                ) {
                    val insns = m.implementation!!.instructions
                    var sizeIdx = -1
                    var listReg = -1
                    var sizeRef: MethodReference? = null
                    for (idx in 0 until insns.size) {
                        val insn = insns[idx]
                        if (insn.opcode == Opcode.INVOKE_VIRTUAL &&
                            (insn is ReferenceInstruction) == true &&
                            (insn is FiveRegisterInstruction) == true
                        ) {
                            val ref = insn.reference
                            if ((ref is MethodReference) == true &&
                                ref.definingClass == "Ljava/util/ArrayList;" &&
                                ref.name == "size" &&
                                ref.returnType == "I" &&
                                ref.parameterTypes.isEmpty() == true
                            ) {
                                sizeIdx = idx
                                listReg = insn.registerC
                                sizeRef = ref
                                break
                            }
                        }
                    }
                    if (sizeIdx < 0 || listReg < 0 || sizeRef == null) {
                        error("CustomizeBottomTabs ArrayList.size() call not found in ${m.definingClass}->${m.name}")
                    }
                    val hookSmali = if (listReg <= 15) {
                        "invoke-static {v$listReg}, $UI_HELPER_CLASS->filterNavigationTabs(Ljava/util/ArrayList;)V"
                    } else {
                        "invoke-static/range {v$listReg .. v$listReg}, $UI_HELPER_CLASS->filterNavigationTabs(Ljava/util/ArrayList;)V"
                    }
                    m.replaceInstruction(sizeIdx, hookSmali)
                    m.addInstruction(
                        sizeIdx + 1,
                        BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 1, listReg, 0, 0, 0, 0, sizeRef),
                    )
                    navTabsHooked = navTabsHooked + 1
                }
            }
        }

        for (pair in navTabListTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "Ljava/util/ArrayList;" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    addBeforeAllObjectReturns(m) { reg ->
                        if (reg <= 15) {
                            "invoke-static {v$reg}, $UI_HELPER_CLASS->filterNavigationTabs(Ljava/util/ArrayList;)V"
                        } else {
                            "invoke-static/range {v$reg .. v$reg}, $UI_HELPER_CLASS->filterNavigationTabs(Ljava/util/ArrayList;)V"
                        }
                    }
                    navTabsHooked = navTabsHooked + 1
                }
            }
        }

        if (navTabsHooked == 0) {
            error("CustomizeBottomTabs navigation tabs target method not found")
        }
    }
}
