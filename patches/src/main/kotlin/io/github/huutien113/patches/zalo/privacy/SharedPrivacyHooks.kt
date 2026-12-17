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
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val CONFIG_CLASS = "Lio/github/huutien113/extension/zalo/ZaloConfig;"
private const val PRIVACY_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/privacy/PrivacyHookHelper;"
private const val NATIVE_SOCKET_TYPE = "Lcom/zing/zalocore/connection/socket/NativeSocket;"
private const val REQUEST_PACKET_TYPE = "Lcom/zing/zalocore/connection/socket/RequestPacket;"

private fun methodMatchesSignature(candidate: Method, target: Method): Boolean {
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

internal val ackSendHookPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                    AccessFlags.FINAL.isSet(m.accessFlags) == false ||
                    AccessFlags.STATIC.isSet(m.accessFlags) == true ||
                    m.returnType != "V"
                ) {
                    continue
                }
                val params = m.parameterTypes
                if (params.size == 5 &&
                    params[0].toString() == "Ljava/util/List;" &&
                    params[1].toString() == "Z" &&
                    params[2].toString() == "I" &&
                    params[3].toString() == "I" &&
                    methodHasAllStrings(m, listOf("seen", "data", "ZaloMessageApiHelper")) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("AckSend method not found")
        }
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 2) {
                        error("AckSend method has fewer than 2 local registers")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p2 .. p3}, $PRIVACY_HELPER_CLASS->handleAckSend(ZI)I
                        move-result v0
                        const/4 v1, 0x1
                        if-ne v0, v1, :check_force_unseen_ack
                        return-void
                        :check_force_unseen_ack
                        const/4 v1, 0x2
                        if-ne v0, v1, :continue_ack_send
                        const/4 v1, 0x0
                        move/from16 p2, v1
                        :continue_ack_send
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}

internal val typingHooksPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val directOldTargets = ArrayList<Pair<ClassDef, Method>>()
        val directNewTargets = ArrayList<Pair<ClassDef, Method>>()
        val groupTargets = ArrayList<Pair<ClassDef, Method>>()
        val extraDirectTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == true || m.returnType != "V") {
                    continue
                }
                val params = m.parameterTypes
                val isPublicFinal = AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true
                if (isPublicFinal == true &&
                    params.size == 4 &&
                    params[0].toString() == "Ljava/lang/String;" &&
                    params[1].toString() == "I" &&
                    params[2].toString() == "Z" &&
                    params[3].toString() == "Z"
                ) {
                    if (methodHasAllStrings(m, listOf("MessageRepository")) == true &&
                        methodHasAllLiterals(m, listOf(10000L, 3000L, 3600001L)) == true
                    ) {
                        directOldTargets.add(classDef to m)
                    } else if (methodHasAllLiterals(m, listOf(206L, 31L)) == true) {
                        groupTargets.add(classDef to m)
                    }
                } else if (isPublicFinal == true &&
                    params.size == 2 &&
                    params[1].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("MessageRepository")) == true &&
                    methodHasAllLiterals(m, listOf(10000L, 3000L, 3600001L)) == true
                ) {
                    directNewTargets.add(classDef to m)
                } else if (params.size == 4 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "I" &&
                    params[2].toString() == "Z" &&
                    params[3].toString() == "Ljava/lang/String;" &&
                    methodHasAllLiterals(m, listOf(10306L, 106L, 31L)) == true
                ) {
                    extraDirectTargets.add(classDef to m)
                }
            }
        }

        val directTargets: List<Pair<ClassDef, Method>>
        if (directOldTargets.isEmpty() == false) {
            directTargets = directOldTargets
        } else {
            directTargets = directNewTargets
        }
        if (directTargets.isEmpty() == true) {
            error("HideTypingStatus 1-1 typing method not found")
        }

        for (pair in directTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("Direct typing method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $CONFIG_CLASS->isEffectiveSilentTyping()Z
                        move-result v0
                        if-eqz v0, :continue_direct_typing
                        return-void
                        :continue_direct_typing
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in extraDirectTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("Extra direct typing method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $CONFIG_CLASS->isEffectiveSilentTyping()Z
                        move-result v0
                        if-eqz v0, :continue_extra_direct_typing
                        return-void
                        :continue_extra_direct_typing
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in groupTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("Group typing method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p3 .. p3}, $CONFIG_CLASS->shouldBlockGroupTyping(Z)Z
                        move-result v0
                        if-eqz v0, :continue_group_typing
                        return-void
                        :continue_group_typing
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}

internal val socketSendHookPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val nativeSocketMutable = mutableClassDefBy(NATIVE_SOCKET_TYPE)
        var sendWrapperHooked = false
        for (m in nativeSocketMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size >= 1 &&
                m.parameterTypes[0].toString() == REQUEST_PACKET_TYPE &&
                methodInvokes(m, NATIVE_SOCKET_TYPE, "nativeSendRequest") == true
            ) {
                val impl = m.implementation ?: continue
                val insns = impl.instructions.toList()
                var sendIdx = -1
                for (i in 0 until insns.size) {
                    val insn = insns[i]
                    if ((insn is ReferenceInstruction) == true) {
                        val ref = insn.reference
                        if ((ref is MethodReference) == true &&
                            ref.definingClass == NATIVE_SOCKET_TYPE &&
                            ref.name == "nativeSendRequest"
                        ) {
                            sendIdx = i
                            break
                        }
                    }
                }
                var typeFieldName: String? = null
                if (sendIdx > 0) {
                    for (i in sendIdx - 1 downTo 0) {
                        val insn = insns[i]
                        if (insn.opcode == Opcode.IGET && (insn is ReferenceInstruction) == true) {
                            val ref = insn.reference
                            if ((ref is FieldReference) == true &&
                                ref.definingClass == NATIVE_SOCKET_TYPE &&
                                ref.type == "I"
                            ) {
                                typeFieldName = ref.name
                                break
                            }
                        }
                    }
                }
                if (typeFieldName == null) {
                    error("NativeSocket type field not found in ${m.name}")
                }
                if (methodLocalCount(m) < 3) {
                    error("NativeSocket send wrapper has fewer than 3 local registers")
                }
                m.addInstructions(
                    0,
                    """
                    move-object/from16 v0, p0
                    iget v0, v0, $NATIVE_SOCKET_TYPE->$typeFieldName:I
                    const/4 v1, 0x0
                    move-object/from16 v2, p1
                    if-eqz v2, :call_socket_guard
                    iget-short v1, v2, $REQUEST_PACKET_TYPE->g:S
                    :call_socket_guard
                    invoke-static {v0, v1}, $PRIVACY_HELPER_CLASS->onBeforeSocketSend(II)Z
                    move-result v0
                    if-eqz v0, :continue_socket_send
                    return-void
                    :continue_socket_send
                    """.trimIndent(),
                )
                sendWrapperHooked = true
            }
        }
        if (sendWrapperHooked == false) {
            error("NativeSocket wrapper invoking nativeSendRequest not found")
        }
    }
}

internal val seenHooksPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, ackSendHookPatch, socketSendHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == false ||
                    AccessFlags.FINAL.isSet(m.accessFlags) == false ||
                    AccessFlags.STATIC.isSet(m.accessFlags) == true ||
                    m.returnType != "V"
                ) {
                    continue
                }
                val params = m.parameterTypes
                if (params.size == 2 &&
                    params[0].toString() == "Ljava/util/ArrayList;" &&
                    params[1].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("SendSeenManager", "MessageRepository")) == true &&
                    methodHasContainsString(m, "MsgList:") == true &&
                    methodHasAllLiterals(m, listOf(203L, 107L)) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("BlockSendSeen method not found")
        }
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("BlockSendSeen method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $CONFIG_CLASS->isEffectiveBlockSendSeen()Z
                        move-result v0
                        if-eqz v0, :continue_block_seen
                        return-void
                        :continue_block_seen
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}

internal val deliveryHooksPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, ackSendHookPatch, socketSendHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val fcmTargets = ArrayList<Pair<ClassDef, Method>>()
        val batchAckTargets = ArrayList<Pair<ClassDef, Method>>()
        val ackReceiveTargets = ArrayList<Pair<ClassDef, Method>>()
        val httpBroadcastDeliverTargets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                val params = m.parameterTypes
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 2 &&
                    params[0].toString() == "J" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    methodHasAllStrings(m, listOf("ack_data", "received_time")) == true &&
                    methodHasAllLiterals(m, listOf(10170L)) == true
                ) {
                    fcmTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    params.size == 1 &&
                    params[0].toString() == "Ljava/util/ArrayList;" &&
                    methodHasAllStrings(m, listOf("SocketConnection")) == true &&
                    methodHasAllLiterals(m, listOf(123L)) == true
                ) {
                    batchAckTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 4 &&
                    params[0].toString() == "Ljava/util/List;" &&
                    params[1].toString() == "Z" &&
                    params[2].toString() == "Z" &&
                    params[3].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("ACK receive msg | ")) == true &&
                    methodHasAllLiterals(m, listOf(102L, 202L, 10113L, 10213L)) == true
                ) {
                    ackReceiveTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 2 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    methodHasAllStrings(m, listOf("deliveredToServer: ", "viewerkey")) == true
                ) {
                    httpBroadcastDeliverTargets.add(classDef to m)
                }
            }
        }
        if (fcmTargets.isEmpty() == true) {
            error("HideDeliveryReceipts FCM ACK method not found")
        }
        if (batchAckTargets.isEmpty() == true) {
            error("HideDeliveryReceipts batch cmd 123 method not found")
        }
        if (httpBroadcastDeliverTargets.isEmpty() == true) {
            error("HideDeliveryReceipts HTTP broadcast deliveredToServer method not found")
        }
        val allDeliveryTargets = ArrayList<Pair<String, Pair<ClassDef, Method>>>()
        for (pair in fcmTargets) {
            allDeliveryTargets.add("fcm_ack_10170" to pair)
        }
        for (pair in batchAckTargets) {
            allDeliveryTargets.add("batch_ack_123" to pair)
        }
        for (pair in ackReceiveTargets) {
            allDeliveryTargets.add("ack_receive_msg" to pair)
        }
        for (pair in httpBroadcastDeliverTargets) {
            allDeliveryTargets.add("http_broadcast_delivered" to pair)
        }
        for (taggedPair in allDeliveryTargets) {
            val sourceTag = taggedPair.first
            val pair = taggedPair.second
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("HideDeliveryReceipts method ${m.definingClass}->${m.name} has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const-string v0, "$sourceTag"
                        invoke-static {v0}, $PRIVACY_HELPER_CLASS->shouldBlockDeliveryReceipt(Ljava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :continue_delivery_block
                        return-void
                        :continue_delivery_block
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}

internal val storyHooksPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            val seen1343 = ArrayList<Method>()
            val suggested1356 = ArrayList<Method>()
            for (m in classDef.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == true || m.returnType != "V") {
                    continue
                }
                val params = m.parameterTypes
                if (params.size == 2 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "Ljava/lang/String;" &&
                    methodHasAllLiterals(m, listOf(1343L)) == true
                ) {
                    seen1343.add(m)
                } else if (params.size == 3 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "I" &&
                    params[2].toString() == "Ljava/lang/String;" &&
                    methodHasAllLiterals(m, listOf(1356L)) == true
                ) {
                    suggested1356.add(m)
                }
            }
            if (seen1343.isEmpty() == false && suggested1356.isEmpty() == false) {
                for (m in seen1343) {
                    targets.add(classDef to m)
                }
                for (m in suggested1356) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("AnonymousStoryView target methods not found")
        }
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("AnonymousStoryView method has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static {}, $CONFIG_CLASS->isEffectiveViewStoriesAnonymously()Z
                        move-result v0
                        if-eqz v0, :continue_story_privacy
                        return-void
                        :continue_story_privacy
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
