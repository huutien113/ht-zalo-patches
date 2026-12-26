package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasAnyString
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val ANTI_RECALL_HELPER = "Lio/github/huutien113/extension/zalo/chat/AntiRecallHelper;"
private const val CHAT_ROW_TYPE = "Lcom/zing/zalo/ui/chat/chatrow/ChatRow;"

private fun classHasAllStrings(classDef: ClassDef, required: List<String>): Boolean {
    val found = HashSet<String>()
    for (m in classDef.methods) {
        val impl = m.implementation ?: continue
        for (insn in impl.instructions) {
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val ref = insn.reference
            if ((ref is StringReference) == true) {
                val str = ref.string
                if (required.contains(str) == true) {
                    found.add(str)
                    if (found.size == required.size) {
                        return true
                    }
                }
            }
        }
    }
    return false
}

private fun totalParamRegisters(method: Method): Int {
    var regs = 0
    if (AccessFlags.STATIC.isSet(method.accessFlags) == false) {
        regs = regs + 1
    }
    for (param in method.parameterTypes) {
        val t = param.toString()
        if (t == "J" || t == "D") {
            regs = regs + 2
        } else {
            regs = regs + 1
        }
    }
    return regs
}

@Suppress("unused")
val antiRecallDeletePatch = bytecodePatch(
    name = "Anti-recall & anti-delete",
    description = "Keeps recalled and deleted messages visible with highlighted bubbles.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("anti_recall_delete")

        val msgClassRequiredStrings = listOf(
            "gallery_save_video_detail",
            "video_download",
            "recommened.link",
            "ChatContent{msgID=",
            "globalMsgId",
            "reference",
        )
        val packetTargets = ArrayList<Pair<ClassDef, Method>>()
        var msgClass: ClassDef? = null

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 8
                ) {
                    val params = m.parameterTypes
                    if (params[0].toString() == "Ljava/lang/String;" &&
                        params[1].toString() == "I" &&
                        params[2].toString() == "I" &&
                        params[3].toString() == "Lorg/json/JSONObject;" &&
                        params[4].toString() == "I" &&
                        params[5].toString() == "Z" &&
                        params[6].toString() == "J" &&
                        methodHasAllStrings(
                            m,
                            listOf(
                                "PullMessage",
                                "ChatPacketHandler",
                                "LAST_TIME_EVICT_GROUP_MESSAGES_OFFLINE_",
                            ),
                        ) == true &&
                        methodHasAllLiterals(m, listOf(15000L, 10209L)) == true
                    ) {
                        packetTargets.add(classDef to m)
                    }
                }
            }
            if (msgClass == null && classHasAllStrings(classDef, msgClassRequiredStrings) == true) {
                msgClass = classDef
            }
        }

        if (packetTargets.isEmpty() == true) {
            error("ChatPacketHandler payload method not found")
        }

        for (pair in packetTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            var hookedPacketMethod = false
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 8 &&
                    m.parameterTypes[3].toString() == "Lorg/json/JSONObject;"
                ) {
                    val impl = m.implementation
                        ?: error("ChatPacketHandler method ${m.definingClass}->${m.name} has no implementation")
                    val p4Index = impl.registerCount - totalParamRegisters(m) + 4
                    if (p4Index > 65535) {
                        error("ChatPacketHandler p4 register index exceeds 65535: $p4Index")
                    }
                    m.addInstructions(
                        0,
                        "invoke-static/range {p4 .. p4}, $ANTI_RECALL_HELPER->onChatPayload(Lorg/json/JSONObject;)V",
                    )
                    hookedPacketMethod = true
                }
            }
            if (hookedPacketMethod == false) {
                error("Mutable ChatPacketHandler method not found on ${pair.first.type}")
            }
        }

        val resolvedMsgClass = msgClass ?: error("Chat message class not found")
        val chatRowMutable = mutableClassDefBy(CHAT_ROW_TYPE)

        val msgFieldNames = ArrayList<String>()
        for (f in chatRowMutable.fields) {
            if (AccessFlags.STATIC.isSet(f.accessFlags) == false && f.type == resolvedMsgClass.type) {
                msgFieldNames.add(f.name)
            }
        }
        if (msgFieldNames.isEmpty() == true) {
            error("ChatRow message fields not found for ${resolvedMsgClass.type}")
        }
        injectSettingsMeta("chatRowMsgFields", msgFieldNames.joinToString(","))

        var msgTypeFieldName: String? = null
        for (m in resolvedMsgClass.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Z" &&
                m.parameterTypes.isEmpty() == true &&
                methodHasAllLiterals(m, listOf(36L)) == true &&
                methodHasAnyString(m, listOf("recommened.calltime", "recommened.misscall")) == false
            ) {
                val impl = m.implementation ?: continue
                for (insn in impl.instructions) {
                    if ((insn is ReferenceInstruction) == true) {
                        val ref = insn.reference
                        if ((ref is FieldReference) == true) {
                            msgTypeFieldName = ref.name
                            break
                        }
                    }
                }
                if (msgTypeFieldName != null) {
                    break
                }
            }
        }
        if (msgTypeFieldName == null) {
            error("Chat message type field not found on ${resolvedMsgClass.type}")
        }
        injectSettingsMeta("chatMsgTypeField", msgTypeFieldName)

        var drawHooked = false
        for (m in chatRowMutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 5 &&
                m.parameterTypes[0].toString() == "Landroid/graphics/Canvas;" &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "I" &&
                m.parameterTypes[3].toString() == "I" &&
                m.parameterTypes[4].toString() == "I"
            ) {
                val impl = m.implementation
                    ?: error("ChatRow.drawBubble method ${m.name} has no implementation")
                if (methodLocalCount(m) < 1) {
                    error("ChatRow.drawBubble method ${m.name} has fewer than 1 local register")
                }
                val p5Index = impl.registerCount - totalParamRegisters(m) + 5
                if (p5Index > 65535) {
                    error("ChatRow.drawBubble p5 register index exceeds 65535: $p5Index")
                }
                m.addInstructions(
                    0,
                    """
                    invoke-static/range {p0 .. p5}, $ANTI_RECALL_HELPER->beforeDrawBubble(Ljava/lang/Object;Landroid/graphics/Canvas;IIII)Landroid/graphics/Canvas;
                    move-result-object v0
                    if-eqz v0, :continue_draw_bubble
                    move-object/from16 p1, v0
                    :continue_draw_bubble
                    """.trimIndent(),
                )
                addBeforeAllVoidReturns(m, "invoke-static {}, $ANTI_RECALL_HELPER->afterDrawBubble()V")
                drawHooked = true
            }
        }
        if (drawHooked == false) {
            error("ChatRow.drawBubble(Canvas, int, int, int, int) method not found")
        }

        var timeTextHooked = false
        for (m in chatRowMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.name == "getCurrentTimeText" &&
                m.returnType == "Ljava/lang/String;" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p0}, $ANTI_RECALL_HELPER->onGetCurrentTimeTextEnter(Ljava/lang/Object;)V",
                )
                addBeforeAllObjectReturns(m) { reg ->
                    """
                    invoke-static/range {v$reg .. v$reg}, $ANTI_RECALL_HELPER->onGetCurrentTimeTextExit(Ljava/lang/String;)Ljava/lang/String;
                    move-result-object v$reg
                    """.trimIndent()
                }
                timeTextHooked = true
            }
        }
        if (timeTextHooked == false) {
            error("ChatRow.getCurrentTimeText() method not found")
        }
    }
}
