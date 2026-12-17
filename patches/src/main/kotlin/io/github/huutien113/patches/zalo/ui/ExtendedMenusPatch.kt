package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val EXTENDED_MENUS_HELPER = "Lio/github/huutien113/extension/zalo/ui/ExtendedMenusHelper;"
private const val JSON_OBJECT_TYPE = "Lorg/json/JSONObject;"
private const val STRING_TYPE = "Ljava/lang/String;"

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

@Suppress("unused")
val extendedMenusPatch = bytecodePatch(
    name = "Extended conversation & group menus",
    description = "Adds extended chat grid menu, group right menu, and group settings options.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("extended_menus")

        val gridResolveTargets = ArrayList<Pair<ClassDef, Method>>()
        val rightMenuTargets1 = ArrayList<Pair<ClassDef, Method>>()
        var groupSettingRunTarget: Pair<ClassDef, Method>? = null
        val groupSettingUnlockTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true
                ) {
                    if (m.parameterTypes.size == 8 &&
                        methodHasAllStrings(m, listOf("CHAT_TYPO_FEATURE_ENABLE")) == true
                    ) {
                        gridResolveTargets.add(classDef to m)
                    }
                    if (m.returnType == "Ljava/util/ArrayList;" &&
                        m.parameterTypes.isEmpty() == true &&
                        methodHasAllStrings(m, listOf("tip.csc.rightmenu.addmember")) == true &&
                        methodHasAllLiterals(m, listOf(58L, 40L, 74L, 75L)) == true
                    ) {
                        rightMenuTargets1.add(classDef to m)
                    }
                    if (m.name == "run" &&
                        m.returnType == "V" &&
                        m.parameterTypes.isEmpty() == true &&
                        methodHasAllStrings(
                            m,
                            listOf(
                                "highlight_admin_message",
                                "enable_message_history",
                                "manage_member",
                                "approve_new_member",
                                "change_group_owner",
                            ),
                        ) == true
                    ) {
                        groupSettingRunTarget = classDef to m
                    }
                    if (m.returnType == "Z" &&
                        m.parameterTypes.isEmpty() == true &&
                        methodHasAllStrings(m, listOf("community@grouptype_threshold")) == true &&
                        methodHasAllLiterals(m, listOf(0L, 2L, 100L)) == true
                    ) {
                        groupSettingUnlockTargets.add(classDef to m)
                    }
                }
            }
        }

        if (gridResolveTargets.isEmpty() == true) {
            error("ExtendedGridMenu 8-param method not found")
        }
        if (rightMenuTargets1.isEmpty() == true) {
            error("ExtendedGroupRightMenu primary method not found")
        }
        val resolvedGroupSettingRun = groupSettingRunTarget ?: error("ExtendedGroupSettingMenu run method not found")
        if (groupSettingUnlockTargets.isEmpty() == true) {
            error("ExtendedGroupSettingMenu unlock method not found")
        }

        val rightMenuName = rightMenuTargets1[0].second.name
        val rightMenuTargets2 = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (m.name == rightMenuName &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/util/ArrayList;" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllLiterals(m, listOf(84L, 82L, 10L, 0L, 2L)) == true &&
                    methodInvokes(m, "Landroid/text/SpannableString;", "<init>") == true
                ) {
                    rightMenuTargets2.add(classDef to m)
                }
            }
        }
        if (rightMenuTargets2.isEmpty() == true) {
            error("ExtendedGroupRightMenu secondary method not found")
        }

        val gridClassDef = gridResolveTargets[0].first
        val sparseMethodNames = ArrayList<String>()
        for (m in gridClassDef.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                m.parameterTypes.isEmpty() == true &&
                m.returnType == "Landroid/util/SparseArray;"
            ) {
                sparseMethodNames.add(m.name)
            }
        }
        if (sparseMethodNames.isEmpty() == true) {
            error("ExtendedGridMenu SparseArray methods not found")
        }
        injectSettingsMeta("gridMenuSparseMethods", sparseMethodNames.joinToString(","))

        val gridExitRef = ImmutableMethodReference(
            EXTENDED_MENUS_HELPER,
            "onGridMenuResolveExit",
            listOf("Ljava/lang/Object;"),
            "Ljava/lang/Object;",
        )
        val optGridMenuConfigRef = ImmutableMethodReference(
            EXTENDED_MENUS_HELPER,
            "optGridMenuConfig",
            listOf(JSON_OBJECT_TYPE, STRING_TYPE),
            JSON_OBJECT_TYPE,
        )

        val mutGridClass = mutableClassDefBy(gridClassDef)
        for (pair in gridResolveTargets) {
            if (pair.first.type != gridClassDef.type) {
                continue
            }
            for (m in mutGridClass.methods) {
                if (methodSignatureMatches(m, pair.second) == false || m.implementation == null) {
                    continue
                }
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p1}, $EXTENDED_MENUS_HELPER->onGridMenuResolveEnter(Ljava/lang/Object;I)V",
                )
                val impl = m.implementation!!
                val list = impl.instructions.toList()
                val retIndices = ArrayList<Int>()
                val retRegs = ArrayList<Int>()
                for (idx in 0 until list.size) {
                    val insn = list[idx]
                    if (insn.opcode == Opcode.RETURN_OBJECT && (insn is OneRegisterInstruction) == true) {
                        retIndices.add(idx)
                        retRegs.add(insn.registerA)
                    }
                }
                if (retIndices.isEmpty() == true) {
                    error("No return-object in ${m.definingClass}->${m.name}")
                }
                val returnTypeRef = ImmutableTypeReference(m.returnType)
                val listSize = list.size
                for (k in retIndices.size - 1 downTo 0) {
                    val idx = retIndices[k]
                    val reg = retRegs[k]
                    if (reg > 255) {
                        error("Return register v$reg exceeds 255 in ${m.definingClass}->${m.name}")
                    }
                    val wasLast = idx == listSize - 1
                    val invokeInsn = if (reg <= 15) {
                        BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, reg, 0, 0, 0, 0, gridExitRef)
                    } else {
                        BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, reg, 1, gridExitRef)
                    }
                    m.replaceInstruction(idx, invokeInsn)
                    val moveInsn = BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, reg)
                    val castInsn = BuilderInstruction21c(Opcode.CHECK_CAST, reg, returnTypeRef)
                    val retInsn = BuilderInstruction11x(Opcode.RETURN_OBJECT, reg)
                    if (wasLast == true) {
                        m.addInstruction(moveInsn)
                        m.addInstruction(castInsn)
                        m.addInstruction(retInsn)
                    } else {
                        m.addInstruction(idx + 1, moveInsn)
                        m.addInstruction(idx + 2, castInsn)
                        m.addInstruction(idx + 3, retInsn)
                    }
                }
            }
        }

        var optGridCount = 0
        for (m in mutGridClass.methods) {
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            for (i in insns.size - 1 downTo 0) {
                val insn = insns[i]
                if (insn.opcode != Opcode.INVOKE_VIRTUAL && insn.opcode != Opcode.INVOKE_VIRTUAL_RANGE) {
                    continue
                }
                if ((insn is ReferenceInstruction) == false) {
                    continue
                }
                val ref = insn.reference
                if ((ref is MethodReference) == false) {
                    continue
                }
                if (ref.definingClass != JSON_OBJECT_TYPE ||
                    ref.name != "optJSONObject" ||
                    ref.returnType != JSON_OBJECT_TYPE ||
                    ref.parameterTypes.size != 1 ||
                    ref.parameterTypes[0].toString() != STRING_TYPE
                ) {
                    continue
                }
                if (insn.opcode == Opcode.INVOKE_VIRTUAL && (insn is FiveRegisterInstruction) == true && insn.registerCount == 2) {
                    m.replaceInstruction(
                        i,
                        BuilderInstruction35c(
                            Opcode.INVOKE_STATIC,
                            2,
                            insn.registerC,
                            insn.registerD,
                            0,
                            0,
                            0,
                            optGridMenuConfigRef,
                        ),
                    )
                    optGridCount = optGridCount + 1
                } else if (insn.opcode == Opcode.INVOKE_VIRTUAL_RANGE && (insn is RegisterRangeInstruction) == true && insn.registerCount == 2) {
                    m.replaceInstruction(
                        i,
                        BuilderInstruction3rc(
                            Opcode.INVOKE_STATIC_RANGE,
                            insn.startRegister,
                            2,
                            optGridMenuConfigRef,
                        ),
                    )
                    optGridCount = optGridCount + 1
                }
            }
        }
        if (optGridCount == 0) {
            error("No optJSONObject calls replaced in ExtendedGridMenu class")
        }

        val allRightMenuTargets = ArrayList<Pair<ClassDef, Method>>()
        allRightMenuTargets.addAll(rightMenuTargets1)
        allRightMenuTargets.addAll(rightMenuTargets2)
        for (pair in allRightMenuTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == true && m.implementation != null) {
                    addBeforeAllObjectReturns(m) { reg ->
                        if (reg <= 15) {
                            "invoke-static {v$reg}, $EXTENDED_MENUS_HELPER->appendGroupRightMenuItems(Ljava/lang/Object;)V"
                        } else {
                            "invoke-static/range {v$reg .. v$reg}, $EXTENDED_MENUS_HELPER->appendGroupRightMenuItems(Ljava/lang/Object;)V"
                        }
                    }
                }
            }
        }

        run {
            val mutCls = mutableClassDefBy(resolvedGroupSettingRun.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, resolvedGroupSettingRun.second) == true && m.implementation != null) {
                    m.addInstructions(
                        0,
                        "invoke-static {}, $EXTENDED_MENUS_HELPER->onGroupSettingRunEnter()V",
                    )
                    addBeforeAllVoidReturns(
                        m,
                        "invoke-static {}, $EXTENDED_MENUS_HELPER->onGroupSettingRunExit()V",
                    )
                }
            }
        }

        for (pair in groupSettingUnlockTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 1) {
                        error("ExtendedGroupSettingMenu unlock method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "cont_group_setting",
                        """
                        invoke-static {}, $EXTENDED_MENUS_HELPER->shouldUnlockGroupSettingMenu()Z
                        move-result v0
                        if-eqz v0, :cont_group_setting
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
