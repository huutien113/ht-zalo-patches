package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val NOTIFICATION_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/notifications/NotificationHelper;"

@Suppress("unused")
val exactLastSeenPatch = bytecodePatch(
    name = "Show exact last seen",
    description = "Shows exact last seen timestamps instead of relative time.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("exact_last_seen")

        val targets = ArrayList<Pair<ClassDef, String>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    methodUsesFieldName(m, "str_Online") == true &&
                    methodUsesFieldName(m, "str_online_min_ago") == true &&
                    methodUsesFieldName(m, "str_online_hour_ago") == true &&
                    methodUsesFieldName(m, "str_online_yesterday") == true
                ) {
                    targets.add(classDef to m.name)
                }
            }
        }

        if (targets.isEmpty() == true) {
            error("ExactLastSeen formatter method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.implementation != null
                ) {
                    val insns = m.implementation!!.instructions
                    var tsMethod: MethodReference? = null
                    for (insn in insns) {
                        if ((insn is ReferenceInstruction) == false) {
                            continue
                        }
                        if (insn.opcode == Opcode.INVOKE_STATIC || insn.opcode == Opcode.INVOKE_STATIC_RANGE) {
                            continue
                        }
                        val ref = insn.reference
                        if ((ref is MethodReference) == true &&
                            ref.returnType == "J" &&
                            ref.parameterTypes.size == 1 &&
                            ref.parameterTypes[0].toString() == "Ljava/lang/String;"
                        ) {
                            tsMethod = ref
                            break
                        }
                    }
                    if (tsMethod == null) {
                        error("ExactLastSeen timestamp getter method not found in ${m.definingClass}->${m.name}")
                    }

                    var singletonGetter: MethodReference? = null
                    for (insn in insns) {
                        if ((insn is ReferenceInstruction) == false) {
                            continue
                        }
                        if (insn.opcode != Opcode.INVOKE_STATIC && insn.opcode != Opcode.INVOKE_STATIC_RANGE) {
                            continue
                        }
                        val ref = insn.reference
                        if ((ref is MethodReference) == true &&
                            ref.definingClass == tsMethod.definingClass &&
                            ref.returnType == tsMethod.definingClass &&
                            ref.parameterTypes.isEmpty() == true
                        ) {
                            singletonGetter = ref
                            break
                        }
                    }
                    if (singletonGetter == null) {
                        error("ExactLastSeen timestamp store singleton not found in ${m.definingClass}->${m.name}")
                    }

                    if (methodLocalCount(m) < 2) {
                        error("ExactLastSeen formatter method ${m.definingClass}->${m.name} has fewer than 2 local registers")
                    }

                    m.addInstructions(
                        0,
                        """
                        move-object/from16 v1, p0
                        if-eqz v1, :exact_last_seen_skip
                        invoke-static {}, ${singletonGetter.definingClass}->${singletonGetter.name}()${singletonGetter.returnType}
                        move-result-object v0
                        if-eqz v0, :exact_last_seen_skip
                        invoke-virtual {v0, v1}, ${tsMethod.definingClass}->${tsMethod.name}(Ljava/lang/String;)J
                        move-result-wide v0
                        goto :exact_last_seen_enter
                        :exact_last_seen_skip
                        const-wide/16 v0, 0x0
                        :exact_last_seen_enter
                        invoke-static {v0, v1}, $NOTIFICATION_HELPER_CLASS->onExactLastSeenEnter(J)V
                        """.trimIndent(),
                    )
                    addBeforeAllObjectReturns(m) { reg ->
                        """
                        invoke-static/range {v$reg .. v$reg}, $NOTIFICATION_HELPER_CLASS->onExactLastSeenExit(Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v$reg
                        """.trimIndent()
                    }
                    hookedCount = hookedCount + 1
                }
            }
        }

        if (hookedCount == 0) {
            error("ExactLastSeen failed to hook any method")
        }
    }
}
