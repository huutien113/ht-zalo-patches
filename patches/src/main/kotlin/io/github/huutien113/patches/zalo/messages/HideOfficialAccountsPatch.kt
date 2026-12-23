package io.github.huutien113.patches.zalo.messages

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val OA_HELPER = "Lio/github/huutien113/extension/zalo/messages/OfficialAccountsHelper;"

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
val hideOfficialAccountsPatch = bytecodePatch(
    name = "Hide & block OA accounts",
    description = "Hide all Official Accounts or block individual OAs with a whitelist for important services.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_official_accounts")

        val listTargets = ArrayList<Pair<ClassDef, Method>>()
        val notiTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false
                ) {
                    if (m.returnType == "Ljava/util/List;" &&
                        m.parameterTypes.size == 1 &&
                        m.parameterTypes[0].toString() == "Ljava/util/ArrayList;" &&
                        methodHasAllStrings(m, listOf("LatestMention")) == true &&
                        methodInvokes(m, "Ljava/util/ArrayList;", "add") == true &&
                        methodHasAllLiterals(m, listOf(45L)) == true
                    ) {
                        listTargets.add(classDef to m)
                    }

                    if (m.returnType == "V" &&
                        m.parameterTypes.size == 4 &&
                        m.parameterTypes[0].toString() == "Lcom/zing/zalo/control/ContactProfile;" &&
                        m.parameterTypes[2].toString() == "Z" &&
                        m.parameterTypes[3].toString() == "Z" &&
                        methodHasAllStrings(
                            m,
                            listOf("checkShowNotificationInternal ignore noti: ", "Skip noti for msg ("),
                        ) == true
                    ) {
                        notiTargets.add(classDef to m)
                    }
                }
            }
        }

        if (listTargets.size != 1) {
            error("HideOfficialAccounts expected 1 MessagesList method, found ${listTargets.size}")
        }
        val listPair = listTargets[0]
        val listMutClass = mutableClassDefBy(listPair.first)
        var listHooked = false
        for (m in listMutClass.methods) {
            if (methodMatches(m, listPair.second) == false) {
                continue
            }
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            val returnIndices = ArrayList<Int>()
            for (i in 0 until insns.size) {
                if (insns[i].opcode == Opcode.RETURN_OBJECT) {
                    returnIndices.add(i)
                }
            }
            if (returnIndices.size < 2 || returnIndices.size > 3) {
                error("HideOfficialAccounts unexpected return count: ${returnIndices.size}")
            }
            for (idx in returnIndices.size - 1 downTo 0) {
                val retIdx = returnIndices[idx]
                val reg = (insns[retIdx] as OneRegisterInstruction).registerA
                if (reg >= 16) {
                    error("HideOfficialAccounts return register out of range: v$reg")
                }
                m.replaceInstruction(
                    retIdx,
                    "invoke-static {v$reg}, $OA_HELPER->filterOfficialAccounts(Ljava/util/List;)Ljava/util/List;",
                )
                m.addInstructions(
                    retIdx + 1,
                    """
                    move-result-object v$reg
                    return-object v$reg
                    """.trimIndent(),
                )
            }
            listHooked = true
            break
        }
        if (listHooked == false) {
            error("HideOfficialAccounts failed to hook MessagesList method")
        }

        if (notiTargets.size != 1) {
            error("HideOfficialAccounts expected 1 ChatNotificationEntry method, found ${notiTargets.size}")
        }
        val notiPair = notiTargets[0]
        val notiMutClass = mutableClassDefBy(notiPair.first)
        var notiHooked = false
        for (m in notiMutClass.methods) {
            if (methodMatches(m, notiPair.second) == false) {
                continue
            }
            val impl = m.implementation ?: continue
            if (impl.registerCount < 6) {
                error("HideOfficialAccounts ChatNotificationEntry has too few registers")
            }
            val firstInsn = impl.instructions.first()
            m.addInstructionsWithLabels(
                0,
                """
                invoke-static {p1, p2}, $OA_HELPER->shouldSuppressNotification(Ljava/lang/Object;Ljava/lang/Object;)Z
                move-result v0
                if-eqz v0, :ht_oa_original_noti
                return-void
                """.trimIndent(),
                ExternalLabel("ht_oa_original_noti", firstInsn),
            )
            notiHooked = true
            break
        }
        if (notiHooked == false) {
            error("HideOfficialAccounts failed to hook ChatNotificationEntry method")
        }
    }
}
