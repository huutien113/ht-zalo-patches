package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val ONLINE_STATUS = "Lio/github/huutien113/extension/zalo/privacy/OnlineStatusHelper;"
private const val SOCKET_TYPE = "Lcom/zing/zalocore/connection/socket/NativeSocket;"
private const val CHAT_VIEW_TYPE = "Lcom/zing/zalo/ui/chat/ChatView;"
private const val MAIN_TAB_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/MainTabView;"
private const val ACTION_BAR_TYPE = "Lcom/zing/zalo/zdesign/component/header/ZdsActionBar;"
private const val ROBOTO_TEXT_VIEW_TYPE = "Lcom/zing/zalo/ui/widget/RobotoTextView;"

private fun isExtensionClass(classDef: ClassDef): Boolean {
    if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
        return true
    }
    return false
}

private fun sameSignature(candidate: Method, target: Method): Boolean {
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

private fun findMutableMethod(classDef: ClassDef, target: Method): MutableMethod {
    val mutCls = mutableClassDefBy(classDef)
    for (m in mutCls.methods) {
        if (sameSignature(m, target) == true) {
            return m
        }
    }
    error("Mutable method not found: ${classDef.type}->${target.name}")
}

private fun findMutableMethodByName(classDescriptor: String, name: String): MutableMethod {
    val mutCls = mutableClassDefBy(classDescriptor)
    for (m in mutCls.methods) {
        if (m.name == name) {
            return m
        }
    }
    error("Bridge method not found: $classDescriptor->$name")
}

private fun clearMethodInstructions(method: MutableMethod) {
    val impl = method.implementation
    if (impl == null) {
        error("Method has no implementation: ${method.definingClass}->${method.name}")
    }
    val count = impl.instructions.size
    for (i in 0 until count) {
        impl.removeInstruction(0)
    }
}

private fun methodInvokesDefiningClass(method: Method, definingClass: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true && ref.definingClass == definingClass) {
            return true
        }
    }
    return false
}

private fun methodInvokesH0String(method: Method): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true &&
            (ref.name == "H0" || ref.name == "G0") &&
            ref.returnType == "V" &&
            ref.parameterTypes.size == 1 &&
            ref.parameterTypes[0].toString() == "Ljava/lang/String;"
        ) {
            return true
        }
    }
    return false
}

@Suppress("unused")
val viewOnlineStatusPrivatelyPatch = bytecodePatch(
    name = "Lock online status",
    description = "Stop updating your online status to the server until turned off or you interact (recommended with Hide seen status).",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("view_online_privately")

        val preferenceMatches = ArrayList<Pair<ClassDef, Method>>()
        val setterMatches = ArrayList<Pair<ClassDef, Method>>()
        val onlineListMatches = ArrayList<Pair<ClassDef, Method>>()
        val lastSeenMatches = ArrayList<Pair<ClassDef, Method>>()
        val friendListMatches = ArrayList<Pair<ClassDef, Method>>()
        val chatRefreshMatches = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            if (isExtensionClass(classDef) == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                val impl = m.implementation
                if (impl == null) {
                    continue
                }
                val isPublic = AccessFlags.PUBLIC.isSet(m.accessFlags)
                val isStatic = AccessFlags.STATIC.isSet(m.accessFlags)
                val isFinal = AccessFlags.FINAL.isSet(m.accessFlags)
                val params = m.parameterTypes

                if (isPublic == true && isStatic == true && m.returnType == "Z" && params.isEmpty() == true) {
                    if (methodHasAllStrings(m, listOf("PRIVACY_SETTINGS_SHOW_ONLINE_STATUS_")) == true) {
                        preferenceMatches.add(classDef to m)
                    }
                }
                if (isPublic == true && isStatic == true && m.returnType == "V" && params.size == 2 &&
                    params[0].toString() == "I" && params[1].toString() == "I"
                ) {
                    if (methodHasAllStrings(m, listOf("PRIVACY_SETTINGS_SHOW_ONLINE_STATUS_")) == true) {
                        setterMatches.add(classDef to m)
                    }
                }
                if (m.returnType == "V" && params.size == 1 && params[0].toString() == "Ljava/lang/Object;") {
                    if (methodHasAllStrings(m, listOf("data", "onlines", "userId")) == true &&
                        methodInvokes(m, "Ljava/util/HashSet;", "clear") == true
                    ) {
                        onlineListMatches.add(classDef to m)
                    }
                    if (methodHasAllStrings(m, listOf("onlines", "userId", "ownerStatus")) == true) {
                        friendListMatches.add(classDef to m)
                    }
                }
                if (methodHasAllStrings(m, listOf("timestamp", "settingOnlineStatus")) == true) {
                    lastSeenMatches.add(classDef to m)
                }
                if (isPublic == true && isFinal == true && m.returnType == "V" && params.isEmpty() == true) {
                    if (methodInvokes(m, "Ljava/util/ArrayList;", "isEmpty") == true &&
                        methodInvokes(m, "Ljava/lang/System;", "currentTimeMillis") == true &&
                        methodHasAllLiterals(m, listOf(60000L)) == true &&
                        methodInvokesDefiningClass(m, MAIN_TAB_VIEW_TYPE) == true &&
                        methodInvokesH0String(m) == true
                    ) {
                        chatRefreshMatches.add(classDef to m)
                    }
                }
            }
        }

        if (preferenceMatches.size != 1) {
            error("Expected 1 OnlineSharingPreference match, found ${preferenceMatches.size}")
        }
        val preference = preferenceMatches[0].second

        if (setterMatches.size != 1) {
            error("Expected 1 OnlineSharingSetter match, found ${setterMatches.size}")
        }
        val sharingSetter = setterMatches[0].second

        val incomingMethods = ArrayList<Pair<MutableMethod, Int>>()
        classDefForEach { classDef ->
            if (isExtensionClass(classDef) == true) {
                return@classDefForEach
            }
            for (original in classDef.methods) {
                val impl = original.implementation
                if (impl == null) {
                    continue
                }
                val insns = impl.instructions.toList()
                val gateIndexes = ArrayList<Int>()
                for (index in 0 until insns.size) {
                    val insn = insns[index]
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val call = insn.reference
                    if ((call is MethodReference) == true &&
                        call.definingClass == preference.definingClass &&
                        call.name == preference.name &&
                        call.parameterTypes.isEmpty() == true &&
                        call.returnType == "Z"
                    ) {
                        gateIndexes.add(index)
                    }
                }
                if (gateIndexes.isEmpty() == true) {
                    continue
                }
                val hasSettingString = methodHasAllStrings(original, listOf("SETTING_SHOW_ONLINE_FRIEND_WITH_STATUS"))
                val isStringToLong = original.parameterTypes.size == 1 &&
                    original.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    original.returnType == "J"
                val isStaticTimeVoid = original.parameterTypes.isEmpty() == true &&
                    original.returnType == "V" &&
                    AccessFlags.STATIC.isSet(original.accessFlags) == true &&
                    methodInvokes(original, "Ljava/lang/System;", "currentTimeMillis") == true

                var incoming = false
                if (hasSettingString == true || isStringToLong == true || isStaticTimeVoid == true) {
                    incoming = true
                }
                if (incoming == false) {
                    continue
                }
                if (gateIndexes.size != 1) {
                    error("Expected 1 online gate in ${classDef.type}->${original.name}, found ${gateIndexes.size}")
                }
                val gateIndex = gateIndexes[0]
                if (insns[gateIndex].opcode != Opcode.INVOKE_STATIC) {
                    error("Expected INVOKE_STATIC at gate in ${classDef.type}->${original.name}")
                }
                if (insns[gateIndex + 1].opcode != Opcode.MOVE_RESULT) {
                    error("Expected MOVE_RESULT after gate in ${classDef.type}->${original.name}")
                }
                val mutableMethod = findMutableMethod(classDef, original)
                incomingMethods.add(mutableMethod to gateIndex)
            }
        }
        if (incomingMethods.size != 5) {
            error("Expected 5 incoming online-status gates, found ${incomingMethods.size}")
        }

        val originalSharing = findMutableMethodByName(ONLINE_STATUS, "originalOnlineSharing")
        clearMethodInstructions(originalSharing)
        originalSharing.addInstructions(
            0,
            """
            invoke-static {}, ${preference.definingClass}->${preference.name}()Z
            move-result v0
            return v0
            """.trimIndent(),
        )

        for (pair in incomingMethods) {
            pair.first.replaceInstruction(
                pair.second,
                "invoke-static {}, $ONLINE_STATUS->shouldFetchOnlineStatus()Z",
            )
        }

        if (onlineListMatches.size != 1) {
            error("Expected 1 OnlineListResponse match, found ${onlineListMatches.size}")
        }
        val response = findMutableMethod(onlineListMatches[0].first, onlineListMatches[0].second)
        val responseInsns = response.implementation!!.instructions.toList()
        var onlineSetClearIndex = -1
        for (index in 0 until responseInsns.size) {
            val insn = responseInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true &&
                call.definingClass == "Ljava/util/HashSet;" &&
                call.name == "clear"
            ) {
                onlineSetClearIndex = index
                break
            }
        }
        if (onlineSetClearIndex < 0) {
            error("HashSet.clear not found in OnlineListResponse")
        }
        var dataIndex = -1
        for (index in onlineSetClearIndex - 1 downTo 0) {
            val insn = responseInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true &&
                call.definingClass == "Lorg/json/JSONObject;" &&
                call.name == "getJSONObject" &&
                call.parameterTypes.size == 1 &&
                call.parameterTypes[0].toString() == "Ljava/lang/String;"
            ) {
                dataIndex = index
                break
            }
        }
        if (dataIndex < 0) {
            error("JSONObject.getJSONObject not found before HashSet.clear")
        }
        if (responseInsns[dataIndex + 1].opcode != Opcode.MOVE_RESULT_OBJECT) {
            error("Expected MOVE_RESULT_OBJECT after getJSONObject")
        }
        val dataRegister = (responseInsns[dataIndex + 1] as OneRegisterInstruction).registerA
        if (dataRegister > 15) {
            error("dataRegister out of range: $dataRegister")
        }
        response.addInstructions(
            dataIndex + 2,
            "invoke-static {v$dataRegister}, $ONLINE_STATUS->traceOnlineResponse(Lorg/json/JSONObject;)V",
        )

        if (friendListMatches.size != 1) {
            error("Expected 1 FriendListResponse match, found ${friendListMatches.size}")
        }
        val friendResponse = findMutableMethod(friendListMatches[0].first, friendListMatches[0].second)
        val friendInsns = friendResponse.implementation!!.instructions.toList()
        var onlineArrayIndex = -1
        for (index in 1 until friendInsns.size) {
            val insn = friendInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == false ||
                call.definingClass != "Lorg/json/JSONObject;" ||
                call.name != "isNull"
            ) {
                continue
            }
            val prev = friendInsns[index - 1]
            if ((prev is ReferenceInstruction) == false) {
                continue
            }
            val prevRef = prev.reference
            if ((prevRef is StringReference) == true && prevRef.string == "onlines") {
                if (onlineArrayIndex >= 0) {
                    error("Multiple onlines isNull calls found in FriendListResponse")
                }
                onlineArrayIndex = index
            }
        }
        if (onlineArrayIndex < 0) {
            error("onlines isNull call not found in FriendListResponse")
        }
        val onlineArrayCall = friendInsns[onlineArrayIndex] as FiveRegisterInstruction
        if (onlineArrayCall.registerCount != 2) {
            error("Unexpected registerCount for onlines isNull call")
        }
        friendResponse.replaceInstruction(
            onlineArrayIndex,
            "invoke-static {v${onlineArrayCall.registerC}}, $ONLINE_STATUS->traceFriendListResponse(Lorg/json/JSONObject;)V",
        )
        friendResponse.addInstructions(
            onlineArrayIndex + 1,
            "invoke-static {v${onlineArrayCall.registerC}}, $ONLINE_STATUS->updateChatOnlineUsers(Lorg/json/JSONObject;)V\n" +
                "invoke-virtual {v${onlineArrayCall.registerC}, v${onlineArrayCall.registerD}}, Lorg/json/JSONObject;->isNull(Ljava/lang/String;)Z",
        )

        if (lastSeenMatches.size != 1) {
            error("Expected 1 LastSeenResponse match, found ${lastSeenMatches.size}")
        }
        val lastSeen = findMutableMethod(lastSeenMatches[0].first, lastSeenMatches[0].second)
        val lastSeenInsns = lastSeen.implementation!!.instructions.toList()
        var timestampIndex = -1
        for (index in 0 until lastSeenInsns.size) {
            val insn = lastSeenInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val ref = insn.reference
            if ((ref is StringReference) == true && ref.string == "timestamp") {
                if (timestampIndex >= 0) {
                    error("Multiple timestamp strings found in LastSeenResponse")
                }
                timestampIndex = index
            }
        }
        if (timestampIndex < 0) {
            error("timestamp string not found in LastSeenResponse")
        }
        val timestampInstruction = lastSeenInsns[timestampIndex] as OneRegisterInstruction
        val timestampCall = lastSeenInsns[timestampIndex + 1] as FiveRegisterInstruction
        val timestampReference = (lastSeenInsns[timestampIndex + 1] as ReferenceInstruction).reference as MethodReference
        if (timestampReference.definingClass != "Lorg/json/JSONObject;" || timestampReference.name != "optLong") {
            error("Expected JSONObject.optLong after timestamp string")
        }
        if (timestampCall.registerCount != 2 || timestampCall.registerC > 15) {
            error("Unexpected register setup for timestamp optLong call")
        }
        lastSeen.replaceInstruction(
            timestampIndex,
            "invoke-static {v${timestampCall.registerC}}, $ONLINE_STATUS->traceLastSeenResponse(Lorg/json/JSONObject;)V",
        )
        lastSeen.addInstructions(
            timestampIndex + 1,
            "const-string v${timestampInstruction.registerA}, \"timestamp\"",
        )

        val socket = mutableClassDefBy(SOCKET_TYPE)
        socket.accessFlags = socket.accessFlags or AccessFlags.PUBLIC.value
        var stateBridge: Method? = null
        for (m in socket.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "I" &&
                methodInvokes(m, SOCKET_TYPE, "nativeChangedStateApplication") == true
            ) {
                if (stateBridge != null) {
                    error("Multiple NativeSocket stateBridge methods found")
                }
                stateBridge = m
            }
        }
        if (stateBridge == null) {
            error("NativeSocket stateBridge method not found")
        }

        var stateHooks = 0
        for (m in socket.methods) {
            val impl = m.implementation
            if (impl == null) {
                continue
            }
            val insns = impl.instructions.toList()
            for (index in insns.size - 1 downTo 0) {
                val insn = insns[index]
                if ((insn is ReferenceInstruction) == false) {
                    continue
                }
                val call = insn.reference
                if ((call is MethodReference) == false || call.definingClass != SOCKET_TYPE) {
                    continue
                }
                if (call.name != "nativeChangedStateApplication" && call.name != "nativeInitSocket") {
                    continue
                }
                val invoke = insn as FiveRegisterInstruction
                val register: Int
                val originalCall: String
                if (call.name == "nativeInitSocket") {
                    if (invoke.registerCount != 4 ||
                        call.parameterTypes.size != 3 ||
                        call.parameterTypes[0].toString() != "I" ||
                        call.parameterTypes[1].toString() != "I" ||
                        call.parameterTypes[2].toString() != "I"
                    ) {
                        error("Unexpected nativeInitSocket signature")
                    }
                    register = invoke.registerF
                    originalCall = "invoke-direct {v${invoke.registerC}, v${invoke.registerD}, v${invoke.registerE}, v${invoke.registerF}}, $SOCKET_TYPE->nativeInitSocket(III)V"
                } else {
                    if (invoke.registerCount != 1 ||
                        call.parameterTypes.size != 1 ||
                        call.parameterTypes[0].toString() != "I"
                    ) {
                        error("Unexpected nativeChangedStateApplication signature")
                    }
                    register = invoke.registerC
                    originalCall = "invoke-static {v$register}, $SOCKET_TYPE->nativeChangedStateApplication(I)V"
                }
                if (register > 15) {
                    error("Socket state register out of range: $register")
                }
                m.replaceInstruction(
                    index,
                    "invoke-static {v$register}, $ONLINE_STATUS->mapOnlineState(I)I",
                )
                m.addInstructions(index + 1, "move-result v$register\n$originalCall")
                stateHooks = stateHooks + 1
            }
        }
        if (stateHooks != 2) {
            error("Expected 2 socket activity hooks, found $stateHooks")
        }

        val publishState = findMutableMethodByName(ONLINE_STATUS, "publishOnlineState")
        clearMethodInstructions(publishState)
        publishState.addInstructions(
            0,
            "invoke-static {p0}, $SOCKET_TYPE->${stateBridge.name}(I)V\nreturn-void",
        )

        val applySharing = findMutableMethodByName(ONLINE_STATUS, "applyOriginalOnlineSharing")
        clearMethodInstructions(applySharing)
        applySharing.addInstructions(
            0,
            "const/16 v0, 0x1b\ninvoke-static {v0, p0}, ${sharingSetter.definingClass}->${sharingSetter.name}(II)V\nreturn-void",
        )

        val available = findMutableMethodByName(ONLINE_STATUS, "isOnlinePatchAvailable")
        clearMethodInstructions(available)
        available.addInstructions(0, "const/4 v0, 0x1\nreturn v0")

        val chatView = mutableClassDefBy(CHAT_VIEW_TYPE)
        if (chatRefreshMatches.size != 1) {
            error("Expected 1 ChatOnlineListRefresh match, found ${chatRefreshMatches.size}")
        }
        val onlineRepository = mutableClassDefBy(chatRefreshMatches[0].first)
        val refresh = findMutableMethod(chatRefreshMatches[0].first, chatRefreshMatches[0].second)
        val refreshInsns = refresh.implementation!!.instructions.toList()
        if (refresh.implementation!!.registerCount < 5) {
            error("ChatOnlineListRefresh registerCount < 5")
        }

        var tabIndex = -1
        for (index in 0 until refreshInsns.size) {
            val insn = refreshInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true && call.definingClass == MAIN_TAB_VIEW_TYPE) {
                tabIndex = index
                break
            }
        }
        if (tabIndex < 0) {
            error("MainTabView call not found in ChatOnlineListRefresh")
        }

        var networkIndex = -1
        for (index in tabIndex + 1 until refreshInsns.size) {
            val insn = refreshInsns[index]
            if (insn.opcode != Opcode.INVOKE_STATIC || (insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true &&
                call.parameterTypes.isEmpty() == true &&
                call.returnType == "Z"
            ) {
                networkIndex = index
                break
            }
        }
        if (networkIndex <= tabIndex) {
            error("Network check not found after MainTabView call")
        }

        var dispatchIndex = -1
        for (index in 0 until refreshInsns.size) {
            val insn = refreshInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true &&
                (call.name == "H0" || call.name == "G0") &&
                call.returnType == "V" &&
                call.parameterTypes.size == 1 &&
                call.parameterTypes[0].toString() == "Ljava/lang/String;"
            ) {
                if (dispatchIndex >= 0) {
                    error("Multiple H0(String)V calls found in ChatOnlineListRefresh")
                }
                dispatchIndex = index
            }
        }
        if (dispatchIndex <= networkIndex) {
            error("H0 dispatch call not found after network check")
        }

        refresh.addInstructions(
            dispatchIndex,
            "invoke-static {}, $ONLINE_STATUS->traceChatOnlineDispatch()V",
        )
        refresh.addInstructionsWithLabels(
            tabIndex,
            """
            invoke-static {}, $ONLINE_STATUS->isChatOnlineRefresh()Z
            move-result v0
            if-nez v0, :ht_chat_network
            """.trimIndent(),
            ExternalLabel("ht_chat_network", refreshInsns[networkIndex]),
        )

        var throttleIndex = -1
        for (index in 0 until refreshInsns.size) {
            val insn = refreshInsns[index]
            if (insn.opcode == Opcode.CONST_WIDE_32 &&
                (insn is WideLiteralInstruction) == true &&
                insn.wideLiteral == 60000L
            ) {
                if (throttleIndex >= 0) {
                    error("Multiple 60000L constants found in ChatOnlineListRefresh")
                }
                throttleIndex = index
            }
        }
        if (throttleIndex < 0 || throttleIndex >= tabIndex) {
            error("Throttle constant 60000L not found before tabIndex")
        }
        val throttleRegister = (refreshInsns[throttleIndex] as OneRegisterInstruction).registerA
        refresh.replaceInstruction(
            throttleIndex,
            "invoke-static {}, $ONLINE_STATUS->onlineRefreshInterval()J",
        )
        refresh.addInstructions(throttleIndex + 1, "move-result-wide v$throttleRegister")
        refresh.addInstructions(
            0,
            "invoke-static {p0}, $ONLINE_STATUS->traceChatOnlineGate(Ljava/lang/Object;)V",
        )

        val requestBridge = findMutableMethodByName(ONLINE_STATUS, "requestChatOnlineList")
        if (requestBridge.implementation!!.registerCount < 1) {
            error("requestChatOnlineList registerCount < 1")
        }
        clearMethodInstructions(requestBridge)
        requestBridge.addInstructions(
            0,
            """
            invoke-static {}, ${onlineRepository.type}->n()${onlineRepository.type}
            move-result-object v0
            invoke-virtual {v0}, ${onlineRepository.type}->${refresh.name}()V
            return-void
            """.trimIndent(),
        )

        var chatArguments: MutableMethod? = null
        for (m in chatView.methods) {
            if (m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/os/Bundle;" &&
                methodHasAllStrings(m, listOf("Wrong chat argument: UID is null or empty. Current uid empty? ")) == true
            ) {
                if (chatArguments != null) {
                    error("Multiple ChatView chatArguments methods found")
                }
                chatArguments = m
            }
        }
        if (chatArguments == null) {
            error("ChatView chatArguments method not found")
        }
        if (chatArguments.implementation!!.registerCount < 4) {
            error("ChatView chatArguments registerCount < 4")
        }
        chatArguments.addInstructions(
            0,
            "invoke-static {p0, p1}, $ONLINE_STATUS->setChatPresenceTarget(Ljava/lang/Object;Landroid/os/Bundle;)V",
        )

        var subtitleMethod: MutableMethod? = null
        for (m in chatView.methods) {
            if (m.parameterTypes.isEmpty() == true &&
                m.returnType == ROBOTO_TEXT_VIEW_TYPE &&
                methodInvokes(m, ACTION_BAR_TYPE, "getMiddleSubTitleItem") == true
            ) {
                if (subtitleMethod != null) {
                    error("Multiple ChatView subtitleMethod matches found")
                }
                subtitleMethod = m
            }
        }
        if (subtitleMethod == null) {
            error("ChatView subtitleMethod not found")
        }
        val subtitleInsns = subtitleMethod.implementation!!.instructions.toList()
        var subtitleGetterIndex = -1
        for (index in 0 until subtitleInsns.size) {
            val insn = subtitleInsns[index]
            if ((insn is ReferenceInstruction) == false) {
                continue
            }
            val call = insn.reference
            if ((call is MethodReference) == true &&
                call.name == "getMiddleSubTitleItem" &&
                call.parameterTypes.isEmpty() == true
            ) {
                if (subtitleGetterIndex >= 0) {
                    error("Multiple getMiddleSubTitleItem calls found")
                }
                subtitleGetterIndex = index
            }
        }
        if (subtitleGetterIndex < 0) {
            error("getMiddleSubTitleItem call not found")
        }
        if (subtitleInsns[subtitleGetterIndex + 1].opcode != Opcode.MOVE_RESULT_OBJECT) {
            error("Expected MOVE_RESULT_OBJECT after getMiddleSubTitleItem")
        }
        val subtitleRegister = (subtitleInsns[subtitleGetterIndex + 1] as OneRegisterInstruction).registerA
        if (subtitleRegister > 15) {
            error("subtitleRegister out of range: $subtitleRegister")
        }
        subtitleMethod.addInstructions(
            subtitleGetterIndex + 2,
            "invoke-static {p0, v$subtitleRegister}, $ONLINE_STATUS->bindChatSubtitle(Ljava/lang/Object;Landroid/widget/TextView;)V",
        )

        var subtitleSetter: MutableMethod? = null
        for (m in chatView.methods) {
            if (m.parameterTypes.size == 2 &&
                m.parameterTypes[0].toString() == "Ljava/lang/CharSequence;" &&
                m.returnType == "V" &&
                methodHasAllStrings(m, listOf("tip.csc.headername")) == true
            ) {
                if (subtitleSetter != null) {
                    error("Multiple ChatView subtitleSetter matches found")
                }
                subtitleSetter = m
            }
        }
        if (subtitleSetter == null) {
            error("ChatView subtitleSetter not found")
        }
        val setterInsns = subtitleSetter.implementation!!.instructions.toList()
        if (subtitleSetter.implementation!!.registerCount != 5) {
            error("Expected subtitleSetter registerCount == 5, found ${subtitleSetter.implementation!!.registerCount}")
        }
        var clearIndex = -1
        for (index in 0 until setterInsns.size) {
            val insn = setterInsns[index]
            if (insn.opcode == Opcode.CONST_16 &&
                (insn is WideLiteralInstruction) == true &&
                insn.wideLiteral == 8L
            ) {
                if (clearIndex >= 0) {
                    error("Multiple const/16 0x8 found in subtitleSetter")
                }
                clearIndex = index
            }
        }
        if (clearIndex < 0) {
            error("const/16 0x8 not found in subtitleSetter")
        }
        val clearValue = (setterInsns[clearIndex] as OneRegisterInstruction).registerA
        val hideCall = setterInsns[clearIndex + 1] as FiveRegisterInstruction
        val hideReference = (setterInsns[clearIndex + 1] as ReferenceInstruction).reference as MethodReference
        if (hideReference.name != "setVisibility" || hideCall.registerD != clearValue) {
            error("Expected setVisibility using clearValue register")
        }
        if (setterInsns[clearIndex + 4].opcode != Opcode.RETURN_VOID) {
            error("Expected RETURN_VOID at clearIndex + 4")
        }
        subtitleSetter.replaceInstruction(
            clearIndex,
            "invoke-static {v${hideCall.registerC}}, $ONLINE_STATUS->retainChatOnlineSubtitle(Landroid/widget/TextView;)Z",
        )
        subtitleSetter.addInstructionsWithLabels(
            clearIndex + 1,
            """
            move-result v$clearValue
            if-nez v$clearValue, :ht_subtitle_retained
            const/16 v$clearValue, 0x8
            """.trimIndent(),
            ExternalLabel("ht_subtitle_retained", setterInsns[clearIndex + 4]),
        )
    }
}
