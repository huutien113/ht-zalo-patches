package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val GROUP_CHAT_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/chat/GroupAndChatExtrasHelper;"
private const val COUNT_KEY = "QUICK_MESSAGE_MAX_COUNT"
private const val FEATURE_KEY = "QUICK_MESSAGE_FEATURE_ENABLE"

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
val quickMessagesPatch = bytecodePatch(
    name = "Unlimited quick messages",
    description = "Removes quick message count limits and intercepts local quick message sync.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val countTargets = ArrayList<Pair<ClassDef, Method>>()
        val featureTargets = ArrayList<Pair<ClassDef, Method>>()

        var createTarget: Pair<ClassDef, Method>? = null
        var updateTarget: Pair<ClassDef, Method>? = null
        var deleteTarget: Pair<ClassDef, Method>? = null
        var syncTarget: Pair<ClassDef, Method>? = null

        var handlerAdd: Pair<ClassDef, Method>? = null
        var handlerEdit: Pair<ClassDef, Method>? = null
        var handlerRemove: Pair<ClassDef, Method>? = null

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (methodHasAllStrings(m, listOf(COUNT_KEY)) == true) {
                    if (m.returnType == "I" || (m.returnType == "Z" && m.parameterTypes.isEmpty() == true)) {
                        countTargets.add(classDef to m)
                    }
                }
                if (m.returnType == "Z" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf(FEATURE_KEY)) == true
                ) {
                    featureTargets.add(classDef to m)
                }

                if (m.returnType == "V") {
                    val pt = m.parameterTypes
                    if (createTarget == null &&
                        pt.size == 3 &&
                        pt[0].toString() == "Ljava/lang/String;" &&
                        pt[1].toString() == "Ljava/lang/String;" &&
                        pt[2].toString().startsWith("L") == true &&
                        methodHasAllStrings(m, listOf("attachment", "sessionId")) == true &&
                        methodHasAllLiterals(m, listOf(2086L)) == true
                    ) {
                        createTarget = classDef to m
                    } else if (updateTarget == null &&
                        pt.size == 3 &&
                        pt[0].toString() == "J" &&
                        pt[1].toString().startsWith("L") == true &&
                        pt[2].toString().startsWith("L") == true &&
                        methodHasAllLiterals(m, listOf(2087L)) == true
                    ) {
                        updateTarget = classDef to m
                    } else if (deleteTarget == null &&
                        pt.size == 2 &&
                        pt[0].toString() == "J" &&
                        pt[1].toString() == "Ljava/lang/String;" &&
                        methodHasAllLiterals(m, listOf(2088L)) == true
                    ) {
                        deleteTarget = classDef to m
                    } else if (syncTarget == null &&
                        pt.size == 1 &&
                        pt[0].toString() == "J" &&
                        methodHasAllLiterals(m, listOf(2085L)) == true
                    ) {
                        syncTarget = classDef to m
                    }

                    if (AccessFlags.STATIC.isSet(m.accessFlags) == true) {
                        if (pt.size == 4 &&
                            pt[0].toString() == "J" &&
                            pt[1].toString() == "J" &&
                            pt[2].toString() == "Ljava/lang/String;" &&
                            pt[3].toString() == "Lorg/json/JSONObject;"
                        ) {
                            handlerAdd = classDef to m
                        } else if (pt.size == 5 &&
                            pt[0].toString() == "J" &&
                            pt[1].toString() == "Lorg/json/JSONObject;" &&
                            pt[2].toString() == "J" &&
                            pt[3].toString() == "J" &&
                            pt[4].toString() == "Ljava/lang/String;"
                        ) {
                            handlerEdit = classDef to m
                        } else if (pt.size == 4 &&
                            pt[0].toString() == "J" &&
                            pt[1].toString() == "J" &&
                            pt[2].toString() == "Ljava/lang/String;" &&
                            pt[3].toString() == "Ljava/util/ArrayList;"
                        ) {
                            handlerRemove = classDef to m
                        }
                    }
                }
            }
        }

        if (countTargets.isEmpty() == true) {
            error("QuickMessages count limit targets not found")
        }
        if (featureTargets.isEmpty() == true) {
            error("QuickMessages feature gate targets not found")
        }

        val unlimitedCountRef = ImmutableMethodReference(
            GROUP_CHAT_HELPER_CLASS,
            "getUnlimitedQuickMessageCount",
            emptyList(),
            "I",
        )

        for (pair in countTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == false || m.implementation == null) {
                    continue
                }
                if (m.returnType == "I" && m.parameterTypes.isEmpty() == true) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages limit getter ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $GROUP_CHAT_HELPER_CLASS->getUnlimitedQuickMessageCount()I
                        move-result v0
                        return v0
                        """.trimIndent(),
                    )
                } else if (m.returnType == "Z" && m.parameterTypes.isEmpty() == true) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages full check ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $GROUP_CHAT_HELPER_CLASS->isQuickMessageFull()Z
                        move-result v0
                        return v0
                        """.trimIndent(),
                    )
                } else if (m.returnType == "I") {
                    val insns = m.implementation!!.instructions.toList()
                    val listSize = insns.size
                    for (idx in insns.size - 1 downTo 0) {
                        val insn = insns[idx]
                        if (insn.opcode == Opcode.RETURN && (insn is OneRegisterInstruction) == true) {
                            val reg = insn.registerA
                            val wasLast = idx == listSize - 1
                            m.replaceInstruction(
                                idx,
                                BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, unlimitedCountRef),
                            )
                            val moveInsn = BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                            val retInsn = BuilderInstruction11x(Opcode.RETURN, reg)
                            if (wasLast == true) {
                                m.addInstruction(moveInsn)
                                m.addInstruction(retInsn)
                            } else {
                                m.addInstruction(idx + 1, moveInsn)
                                m.addInstruction(idx + 2, retInsn)
                            }
                        }
                    }
                }
            }
        }

        for (pair in featureTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == false || m.implementation == null) {
                    continue
                }
                if (methodLocalCount(m) < 1) {
                    error("QuickMessages feature gate ${m.definingClass}->${m.name} has fewer than 1 local register")
                }
                m.addInstructions(
                    0,
                    """
                    invoke-static {}, $GROUP_CHAT_HELPER_CLASS->isQuickMessageFeatureEnabled()Z
                    move-result v0
                    return v0
                    """.trimIndent(),
                )
            }
        }

        val addPair = handlerAdd ?: error("QuickMessages LocalHandlers add method not found")
        val editPair = handlerEdit ?: error("QuickMessages LocalHandlers edit method not found")
        val removePair = handlerRemove ?: error("QuickMessages LocalHandlers remove method not found")
        if (addPair.first.type != editPair.first.type || addPair.first.type != removePair.first.type) {
            error("QuickMessages LocalHandlers methods are not on the same class")
        }

        val handlerClassDef = addPair.first
        var versionMethodName: String? = null
        var versionFieldName: String? = null
        for (m in handlerClassDef.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.parameterTypes.isEmpty() == true &&
                m.returnType.startsWith("L") == true
            ) {
                val retDef = classDefByOrNull(m.returnType) ?: continue
                for (f in retDef.fields) {
                    if (f.type == "J" && AccessFlags.STATIC.isSet(f.accessFlags) == false) {
                        versionMethodName = m.name
                        versionFieldName = f.name
                        break
                    }
                }
                if (versionMethodName != null) {
                    break
                }
            }
        }
        val resolvedVersionMethod = versionMethodName ?: error("QuickMessages LocalHandlers version method not found")
        val resolvedVersionField = versionFieldName ?: error("QuickMessages LocalHandlers version field not found")

        injectSettingsMeta("qmHandlerClass", descriptorToClassName(handlerClassDef.type))
        injectSettingsMeta("qmAddMethod", addPair.second.name)
        injectSettingsMeta("qmEditMethod", editPair.second.name)
        injectSettingsMeta("qmRemoveMethod", removePair.second.name)
        injectSettingsMeta("qmVersionMethod", resolvedVersionMethod)
        injectSettingsMeta("qmVersionField", resolvedVersionField)

        val resolvedCreate = createTarget ?: error("QuickMessages create(2086) method not found")
        val resolvedUpdate = updateTarget ?: error("QuickMessages update(2087) method not found")
        val resolvedDelete = deleteTarget ?: error("QuickMessages delete(2088) method not found")
        val resolvedSync = syncTarget ?: error("QuickMessages sync(2085) method not found")

        run {
            val mutCls = mutableClassDefBy(resolvedCreate.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, resolvedCreate.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages create method has fewer than 1 local register")
                    }
                    val range = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) "p0 .. p2" else "p1 .. p3"
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {$range}, $GROUP_CHAT_HELPER_CLASS->handleQuickMessageCreate(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :cont_qm_create
                        return-void
                        :cont_qm_create
                        """.trimIndent(),
                    )
                }
            }
        }

        run {
            val mutCls = mutableClassDefBy(resolvedUpdate.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, resolvedUpdate.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages update method has fewer than 1 local register")
                    }
                    val range = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) "p0 .. p3" else "p1 .. p4"
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {$range}, $GROUP_CHAT_HELPER_CLASS->handleQuickMessageUpdate(JLjava/lang/Object;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :cont_qm_update
                        return-void
                        :cont_qm_update
                        """.trimIndent(),
                    )
                }
            }
        }

        run {
            val mutCls = mutableClassDefBy(resolvedDelete.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, resolvedDelete.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages delete method has fewer than 1 local register")
                    }
                    val range = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) "p0 .. p2" else "p1 .. p3"
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {$range}, $GROUP_CHAT_HELPER_CLASS->handleQuickMessageDelete(JLjava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :cont_qm_delete
                        return-void
                        :cont_qm_delete
                        """.trimIndent(),
                    )
                }
            }
        }

        run {
            val mutCls = mutableClassDefBy(resolvedSync.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, resolvedSync.second) == true && m.implementation != null) {
                    if (methodLocalCount(m) < 1) {
                        error("QuickMessages sync method has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $GROUP_CHAT_HELPER_CLASS->shouldSkipQuickMessageSync()Z
                        move-result v0
                        if-eqz v0, :cont_qm_sync
                        return-void
                        :cont_qm_sync
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
