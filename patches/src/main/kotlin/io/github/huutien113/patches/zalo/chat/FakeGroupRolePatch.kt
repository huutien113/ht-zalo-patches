package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val GROUP_CHAT_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/chat/GroupAndChatExtrasHelper;"
private const val JSON_OBJECT_TYPE = "Lorg/json/JSONObject;"
private const val JSON_ARRAY_TYPE = "Lorg/json/JSONArray;"
private const val STRING_TYPE = "Ljava/lang/String;"

@Suppress("unused")
val fakeGroupRolePatch = bytecodePatch(
    name = "Fake group role",
    description = "Client-side fake Admin or Owner role in groups.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("fake_group_role")

        var groupDaoClass: ClassDef? = null
        var userInfoClass: ClassDef? = null
        var userInfoMethodName: String? = null
        val creatorIdClasses = ArrayList<ClassDef>()

        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }

            var hasGroupDaoMarker = false
            var hasVerifyAccountMarker = false
            var candidateUserInfoMethod: String? = null
            var hasCreatorId = false

            for (m in classDef.methods) {
                if (hasGroupDaoMarker == false &&
                    methodHasAllStrings(m, listOf("getGroupListFromServer decrypt data fail.")) == true
                ) {
                    hasGroupDaoMarker = true
                }
                if (hasVerifyAccountMarker == false &&
                    methodHasAllStrings(m, listOf("VERIFY_ACCOUNT_WITH_IDENTIFY_CARD_%s")) == true
                ) {
                    hasVerifyAccountMarker = true
                }
                if (candidateUserInfoMethod == null &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == STRING_TYPE &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("UserInfo")) == true
                ) {
                    candidateUserInfoMethod = m.name
                }
                if (hasCreatorId == false &&
                    methodHasContainsString(m, "creatorId") == true
                ) {
                    hasCreatorId = true
                }
            }

            if (hasGroupDaoMarker == true) {
                groupDaoClass = classDef
            }
            if (hasVerifyAccountMarker == true && candidateUserInfoMethod != null) {
                userInfoClass = classDef
                userInfoMethodName = candidateUserInfoMethod
            }
            if (hasCreatorId == true || hasGroupDaoMarker == true) {
                creatorIdClasses.add(classDef)
            }
        }

        val resolvedGroupDao = groupDaoClass ?: error("groupDAO class not found")
        val resolvedUserInfoClass = userInfoClass ?: error("GetCurrentUserInfo class not found")
        val resolvedUserInfoMethod = userInfoMethodName ?: error("GetCurrentUserInfo method not found")

        injectSettingsMeta("fgUserInfoClass", descriptorToClassName(resolvedUserInfoClass.type))
        injectSettingsMeta("fgUserInfoMethod", resolvedUserInfoMethod)

        val optGroupJsonArrayRef = ImmutableMethodReference(
            GROUP_CHAT_HELPER_CLASS,
            "optGroupJsonArray",
            listOf(JSON_OBJECT_TYPE, STRING_TYPE),
            JSON_ARRAY_TYPE,
        )

        var fakeAdminCount = 0
        val mutGroupDao = mutableClassDefBy(resolvedGroupDao)
        for (m in mutGroupDao.methods) {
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
                    ref.name != "optJSONArray" ||
                    ref.returnType != JSON_ARRAY_TYPE ||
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
                            optGroupJsonArrayRef,
                        ),
                    )
                    fakeAdminCount = fakeAdminCount + 1
                } else if (insn.opcode == Opcode.INVOKE_VIRTUAL_RANGE && (insn is RegisterRangeInstruction) == true && insn.registerCount == 2) {
                    m.replaceInstruction(
                        i,
                        BuilderInstruction3rc(
                            Opcode.INVOKE_STATIC_RANGE,
                            insn.startRegister,
                            2,
                            optGroupJsonArrayRef,
                        ),
                    )
                    fakeAdminCount = fakeAdminCount + 1
                }
            }
        }
        if (fakeAdminCount == 0) {
            error("No optJSONArray call sites replaced in groupDAO")
        }

        val rewriteCreatorIdRef = ImmutableMethodReference(
            GROUP_CHAT_HELPER_CLASS,
            "rewriteCreatorIdJson",
            listOf(STRING_TYPE),
            STRING_TYPE,
        )

        var fakeOwnerCount = 0
        for (cls in creatorIdClasses) {
            val mutCls = mutableClassDefBy(cls)
            for (m in mutCls.methods) {
                val impl = m.implementation ?: continue
                val insns = impl.instructions.toList()
                for (i in insns.size - 1 downTo 0) {
                    val insn = insns[i]
                    if (insn.opcode != Opcode.INVOKE_DIRECT && insn.opcode != Opcode.INVOKE_DIRECT_RANGE) {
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
                        ref.name != "<init>" ||
                        ref.returnType != "V" ||
                        ref.parameterTypes.size != 1 ||
                        ref.parameterTypes[0].toString() != STRING_TYPE
                    ) {
                        continue
                    }

                    val regStr: Int
                    val origCopy = if (insn.opcode == Opcode.INVOKE_DIRECT && (insn is FiveRegisterInstruction) == true && insn.registerCount == 2) {
                        regStr = insn.registerD
                        BuilderInstruction35c(
                            Opcode.INVOKE_DIRECT,
                            2,
                            insn.registerC,
                            insn.registerD,
                            0,
                            0,
                            0,
                            ref,
                        )
                    } else if (insn.opcode == Opcode.INVOKE_DIRECT_RANGE && (insn is RegisterRangeInstruction) == true && insn.registerCount == 2) {
                        regStr = insn.startRegister + 1
                        BuilderInstruction3rc(
                            Opcode.INVOKE_DIRECT_RANGE,
                            insn.startRegister,
                            2,
                            ref,
                        )
                    } else {
                        continue
                    }

                    if (regStr > 255) {
                        error("JSONObject(String) string register v$regStr exceeds 255 in ${m.definingClass}->${m.name}")
                    }

                    m.replaceInstruction(
                        i,
                        BuilderInstruction3rc(
                            Opcode.INVOKE_STATIC_RANGE,
                            regStr,
                            1,
                            rewriteCreatorIdRef,
                        ),
                    )
                    m.addInstruction(i + 1, BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, regStr))
                    m.addInstruction(i + 2, origCopy)
                    fakeOwnerCount = fakeOwnerCount + 1
                }
            }
        }
        if (fakeOwnerCount == 0) {
            error("No JSONObject(String) call sites rewritten for FakeOwner")
        }
    }
}
