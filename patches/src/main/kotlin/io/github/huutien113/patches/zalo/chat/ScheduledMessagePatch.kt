package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CHAT_VIEW = "Lcom/zing/zalo/ui/chat/ChatView;"
private const val CHAT_INPUT_BAR = "Lcom/zing/zalo/ui/chat/widget/inputbar/ChatInputBar;"
private const val STRING = "Ljava/lang/String;"
private const val SCHEDULED_HELPER = "Lio/github/huutien113/extension/zalo/chat/ScheduledMessageHelper;"

private fun isObjectType(descriptor: String): Boolean {
    return descriptor.startsWith("L") == true && descriptor.endsWith(";") == true
}

@Suppress("unused")
val scheduledMessagePatch = bytecodePatch(
    name = "Scheduled messages",
    description = "Schedule text messages locally and manage pending messages from Settings.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, activityResultHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("scheduled_messages")

        val chatViewDef = classDefByOrNull(CHAT_VIEW) ?: error("Scheduled messages: ChatView not found")
        var resumeMethodName: String? = null
        var resumeMethodParamCount = 0
        for (m in chatViewDef.methods) {
            if (m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.implementation != null &&
                (m.name == "onResume" || m.name == "pR" || m.name == "nR")
            ) {
                resumeMethodName = m.name
                resumeMethodParamCount = m.parameterTypes.size
                if (m.name == "onResume") {
                    break
                }
            }
        }
        if (resumeMethodName == null) {
            for (m in chatViewDef.methods) {
                if (m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Z" &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.implementation != null &&
                    m.name == "onResume"
                ) {
                    resumeMethodName = m.name
                    resumeMethodParamCount = 1
                    break
                }
            }
        }
        if (resumeMethodName != null) {
            val mutChatView = mutableClassDefBy(chatViewDef)
            for (m in mutChatView.methods) {
                if (m.name == resumeMethodName &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == resumeMethodParamCount &&
                    m.implementation != null
                ) {
                    m.addInstruction(
                        0,
                        "invoke-static {p0}, $SCHEDULED_HELPER->onChatViewResume(Ljava/lang/Object;)V",
                    )
                    break
                }
            }
        }

        var sendMethod: Method? = null
        classDefForEach { classDef ->
            if (sendMethod != null) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (m.implementation == null) {
                    continue
                }
                val flags = m.accessFlags
                val params = m.parameterTypes
                if (m.returnType == "V" &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    params.size == 9 &&
                    params[0].toString() == STRING &&
                    params[1].toString() == STRING &&
                    isObjectType(params[2].toString()) == true &&
                    isObjectType(params[3].toString()) == true &&
                    isObjectType(params[4].toString()) == true &&
                    params[5].toString() == "Z" &&
                    params[6].toString() == "Z" &&
                    isObjectType(params[7].toString()) == true &&
                    isObjectType(params[8].toString()) == true &&
                    methodInvokes(m, STRING, "trim") == true &&
                    methodHasAllStrings(
                        m,
                        listOf("ENABLE_REMINDER_FROM_MESSAGE", "SRC_DETECT_TIME_REMINDER_FROM_MESSAGE", "1000403"),
                    ) == true
                ) {
                    sendMethod = m
                    break
                }
            }
        }

        val resolvedSend = sendMethod ?: error("Scheduled messages: send text method not found")
        val mutSendClass = mutableClassDefBy(resolvedSend.definingClass)
        val hookCall = "invoke-static/range {p0 .. p0}, $SCHEDULED_HELPER->onSenderActive(Ljava/lang/Object;)V"
        for (m in mutSendClass.methods) {
            if (m.name == "<init>" &&
                m.returnType == "V" &&
                m.implementation != null &&
                m.parameterTypes.isNotEmpty() == true &&
                m.parameterTypes[0].toString() == CHAT_VIEW
            ) {
                addBeforeAllVoidReturns(m, hookCall)
            }
            if (m.name == resolvedSend.name &&
                m.returnType == resolvedSend.returnType &&
                m.parameterTypes == resolvedSend.parameterTypes &&
                m.implementation != null
            ) {
                m.addInstruction(0, hookCall)
            }
            if (m.returnType == "V" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.parameterTypes.size == 1 &&
                isObjectType(m.parameterTypes[0].toString()) == true &&
                m.parameterTypes[0].toString() != STRING &&
                m.implementation != null
            ) {
                var writesConversationField = false
                for (insn in m.implementation!!.instructions) {
                    if (insn.opcode == Opcode.IPUT_OBJECT && (insn is ReferenceInstruction) == true) {
                        val ref = insn.reference
                        if ((ref is FieldReference) == true &&
                            ref.definingClass == resolvedSend.definingClass &&
                            ref.name == "i"
                        ) {
                            writesConversationField = true
                            break
                        }
                    }
                }
                if (writesConversationField == true) {
                    addBeforeAllVoidReturns(m, hookCall)
                }
            }
        }
        injectSettingsMeta("schedSendMethod", resolvedSend.name)
        injectSettingsMeta("schedSendClass", descriptorToClassName(resolvedSend.definingClass))

        val inputBarDef = classDefByOrNull(CHAT_INPUT_BAR)
        if (inputBarDef != null) {
            val mutInputBar = mutableClassDefBy(inputBarDef)
            for (m in mutInputBar.methods) {
                if (m.name == "onLongClick" &&
                    m.returnType == "Z" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Landroid/view/View;" &&
                    m.implementation != null &&
                    methodLocalCount(m) >= 1
                ) {
                    addEntryWithContinueLabel(
                        m,
                        "ht_sched_orig_longclick",
                        """
                        invoke-static/range {p0 .. p1}, $SCHEDULED_HELPER->onSendButtonLongClick(Ljava/lang/Object;Landroid/view/View;)Z
                        move-result v0
                        if-eqz v0, :ht_sched_orig_longclick
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                    break
                }
            }
        }

        val h8oDef = classDefByOrNull("Lh8o;")
        if (h8oDef != null) {
            val mutH8o = mutableClassDefBy(h8oDef)
            for (m in mutH8o.methods) {
                if (m.name == "T" &&
                    m.parameterTypes.size == 4 &&
                    m.parameterTypes[1].toString() == STRING &&
                    m.parameterTypes[3].toString() == "I" &&
                    isObjectType(m.returnType) == true &&
                    m.implementation != null
                ) {
                    val insns = m.implementation!!.instructions
                    var idx = insns.size - 1
                    while (idx >= 0) {
                        val insn = insns[idx]
                        if (insn.opcode == Opcode.RETURN_OBJECT && (insn is OneRegisterInstruction) == true) {
                            val reg = insn.registerA
                            m.addInstruction(
                                idx,
                                "invoke-static/range {v$reg .. v$reg}, $SCHEDULED_HELPER->onOutgoingMessageCreated(Ljava/lang/Object;)V",
                            )
                        }
                        idx = idx - 1
                    }
                    break
                }
            }
        }

        val wlnDef = classDefByOrNull("Lwln;")
        if (wlnDef != null) {
            val mutWln = mutableClassDefBy(wlnDef)
            for (m in mutWln.methods) {
                if (m.name == "d" &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/Object;" &&
                    m.implementation != null
                ) {
                    m.addInstruction(
                        0,
                        "invoke-static/range {p1 .. p1}, $SCHEDULED_HELPER->onOutgoingQueueItem(Ljava/lang/Object;)V",
                    )
                    break
                }
            }
        }
    }
}
