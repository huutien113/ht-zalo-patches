package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.builder.BuilderSwitchPayload
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodInvokesName
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CHAT_VIEW = "Lcom/zing/zalo/ui/chat/ChatView;"
private const val CHAT_INPUT_BAR = "Lcom/zing/zalo/ui/chat/widget/inputbar/ChatInputBar;"
private const val FRAME_LAYOUT = "Landroid/widget/FrameLayout;"
private const val LINEAR_LAYOUT = "Landroid/widget/LinearLayout;"
private const val MENTION_SPAN = "Lcom/zing/zalo/social/presentation/callback_span/MentionSpan;"
private const val MESSAGE_ID = "Lcom/zing/zalo/data/entity/chat/message/MessageId;"
private const val STRING = "Ljava/lang/String;"

private const val RICH_TEXT_CONFIG = "Lio/github/huutien113/extension/zalo/chat/richtext/RichTextConfig;"
private const val RICH_TEXT_SEND = "Lio/github/huutien113/extension/zalo/chat/richtext/RichTextSend;"
private const val RICH_TEXT_TOOLBAR = "Lio/github/huutien113/extension/zalo/chat/richtext/RichTextToolbar;"
private const val RICH_TEXT_CLIPBOARD = "Lio/github/huutien113/extension/zalo/chat/richtext/RichTextClipboard;"

private fun getMethodRef(insn: Instruction): MethodReference? {
    if ((insn is ReferenceInstruction) == false) {
        return null
    }
    val ref = insn.reference
    if ((ref is MethodReference) == false) {
        return null
    }
    return ref
}

private fun getFieldRef(insn: Instruction): FieldReference? {
    if ((insn is ReferenceInstruction) == false) {
        return null
    }
    val ref = insn.reference
    if ((ref is FieldReference) == false) {
        return null
    }
    return ref
}

private fun getStringLiteral(insn: Instruction): String? {
    if ((insn is ReferenceInstruction) == false) {
        return null
    }
    val ref = insn.reference
    if ((ref is StringReference) == false) {
        return null
    }
    return ref.string
}

private fun isObjectType(descriptor: String): Boolean {
    return descriptor.startsWith("L") == true && descriptor.endsWith(";") == true
}

private fun findMethodIndex(classDef: ClassDef, target: Method): MutableMethod {
    val mutCls = mutableClassDefBy(classDef)
    for (m in mutCls.methods) {
        if (m.name == target.name &&
            m.returnType == target.returnType &&
            m.parameterTypes.map { it.toString() } == target.parameterTypes.map { it.toString() }
        ) {
            return m
        }
    }
    error("Rich text: mutable method not found for ${classDef.type}->${target.name}")
}

private fun registerOperands(insn: Instruction): List<Int> {
    if (insn is FiveRegisterInstruction) {
        val list = ArrayList<Int>()
        val all = intArrayOf(insn.registerC, insn.registerD, insn.registerE, insn.registerF, insn.registerG)
        var i = 0
        while (i < insn.registerCount && i < all.size) {
            list.add(all[i])
            i = i + 1
        }
        return list
    }
    if (insn is RegisterRangeInstruction) {
        val list = ArrayList<Int>()
        var r = insn.startRegister
        val end = insn.startRegister + insn.registerCount
        while (r < end) {
            list.add(r)
            r = r + 1
        }
        return list
    }
    if (insn is ThreeRegisterInstruction) {
        return listOf(insn.registerA, insn.registerB, insn.registerC)
    }
    if (insn is TwoRegisterInstruction) {
        return listOf(insn.registerA, insn.registerB)
    }
    if (insn is OneRegisterInstruction) {
        return listOf(insn.registerA)
    }
    return emptyList()
}

private fun usesRegister(insn: Instruction, register: Int): Boolean {
    return registerOperands(insn).contains(register) == true
}

private fun touchesWidePair(insn: Instruction, register: Int): Boolean {
    val name = insn.opcode.name
    val isWide = name.contains("WIDE") == true || name.contains("LONG") == true || name.contains("DOUBLE") == true
    if (isWide == false) {
        return false
    }
    for (op in registerOperands(insn)) {
        if (op == register || op + 1 == register) {
            return true
        }
    }
    return false
}

private fun writesRegister(insn: Instruction, register: Int): Boolean {
    if (insn.opcode.setsRegister() == false) {
        return false
    }
    if ((insn is OneRegisterInstruction) == false) {
        return false
    }
    val target = insn.registerA
    if (target == register) {
        return true
    }
    if (insn.opcode.setsWideRegister() == true && target + 1 == register) {
        return true
    }
    return false
}

private fun requireFallThrough(method: MutableMethod, index: Int) {
    val impl = method.implementation
    if (impl == null) {
        error("Rich text: ${method.definingClass}->${method.name} has no implementation")
    }
    for (insn in impl.instructions) {
        if (insn is BuilderOffsetInstruction) {
            if (insn.target.location.index == index) {
                error("Rich text: ${method.definingClass}->${method.name} instruction $index is a branch target")
            }
        } else if (insn is BuilderSwitchPayload) {
            for (elem in insn.switchElements) {
                if (elem.target.location.index == index) {
                    error("Rich text: ${method.definingClass}->${method.name} instruction $index is a switch target")
                }
            }
        }
    }
}

private fun findInstructionSequence(
    instructions: List<Instruction>,
    predicate: (Instruction) -> Boolean,
): Int {
    var i = 0
    while (i < instructions.size) {
        if (predicate(instructions[i]) == true) {
            return i
        }
        i = i + 1
    }
    return -1
}

private fun findCallAfterString(
    instructions: List<Instruction>,
    str: String,
    window: Int,
    paramTypes: List<String>,
    returnType: String,
): MethodReference? {
    var i = 0
    while (i < instructions.size) {
        if (getStringLiteral(instructions[i]) == str) {
            val end = Math.min(instructions.size, i + window + 1)
            var j = i + 1
            while (j < end) {
                val insn = instructions[j]
                if (insn.opcode == Opcode.INVOKE_STATIC) {
                    val mRef = getMethodRef(insn)
                    if (mRef != null &&
                        mRef.returnType == returnType &&
                        mRef.parameterTypes.map { it.toString() } == paramTypes
                    ) {
                        return mRef
                    }
                }
                j = j + 1
            }
        }
        i = i + 1
    }
    return null
}

private fun replaceConfigStub(configClass: app.morphe.patcher.util.proxy.mutableTypes.MutableClass, name: String, body: String) {
    val stub = configClass.methods.single { it.name == name }
    val impl = stub.implementation ?: error("Rich text: missing implementation for $name")
    if (impl.registerCount != 2) {
        error("Unexpected $name stub registers: ${impl.registerCount}")
    }
    val oldSize = impl.instructions.size
    stub.addInstructions(0, body.trimIndent())
    stub.removeInstructions(impl.instructions.size - oldSize, oldSize)
}

@Suppress("unused")
val richTextFormattingPatch = bytecodePatch(
    name = "Rich text formatting",
    description = "Adds a formatting toolbar to the message composer for bold, italic, underline, size, color and lists.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("rich_text_formatting")

        var gatePair: Pair<ClassDef, Method>? = null
        var gateInstanceOfIdx = -1
        var sendPair: Pair<ClassDef, Method>? = null
        var styleRemoteInt: MethodReference? = null
        var styleRemoteString: MethodReference? = null
        var stylePairCount = 0
        var paramsPair: Pair<ClassDef, Method>? = null
        var paramsJsonIdx = -1
        var copyPair: Pair<ClassDef, Method>? = null

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                val impl = m.implementation ?: continue
                val flags = m.accessFlags
                val params = m.parameterTypes
                val paramCount = params.size

                if (gatePair == null &&
                    m.returnType == "Z" &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    AccessFlags.FINAL.isSet(flags) == true &&
                    paramCount == 0 &&
                    methodHasAllStrings(m, listOf("rtf")) == true &&
                    methodInvokes(m, "Landroid/text/TextUtils;", "equals") == true &&
                    methodInvokesName(m, "isEmpty") == true
                ) {
                    val code = impl.instructions.toList()
                    val instIdx = findInstructionSequence(code) { it.opcode == Opcode.INSTANCE_OF }
                    val castIdx = if (instIdx >= 0) {
                        var found = -1
                        var k = instIdx + 1
                        while (k < code.size) {
                            if (code[k].opcode == Opcode.CHECK_CAST) {
                                found = k
                                break
                            }
                            k = k + 1
                        }
                        found
                    } else {
                        -1
                    }
                    if (instIdx >= 0 && castIdx >= 0) {
                        gatePair = classDef to m
                        gateInstanceOfIdx = instIdx
                    }
                }

                if (sendPair == null &&
                    m.returnType == "V" &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    paramCount == 9 &&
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
                    sendPair = classDef to m
                }

                if (isObjectType(m.returnType) == true &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    AccessFlags.STATIC.isSet(flags) == true &&
                    paramCount == 1 &&
                    params[0].toString() == STRING &&
                    methodHasAllStrings(
                        m,
                        listOf("chat@message@rtf_configs@rtf_font_size_min", "chat@message@rtf_configs@rtf_font_color_whitelist"),
                    ) == true
                ) {
                    val code = impl.instructions.toList()
                    val rInt = findCallAfterString(
                        code,
                        "chat@message@rtf_configs@rtf_font_size_min",
                        2,
                        listOf(STRING, "I"),
                        "I",
                    )
                    val rStr = findCallAfterString(
                        code,
                        "chat@message@rtf_configs@rtf_font_color_whitelist",
                        2,
                        listOf(STRING, STRING),
                        STRING,
                    )
                    if (rInt != null && rStr != null) {
                        styleRemoteInt = rInt
                        styleRemoteString = rStr
                        stylePairCount = stylePairCount + 1
                    }
                }

                if (paramsPair == null &&
                    m.returnType == "V" &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    AccessFlags.FINAL.isSet(flags) == true &&
                    paramCount == 0 &&
                    methodHasAllStrings(m, listOf("rtf", "styles")) == true
                ) {
                    val code = impl.instructions.toList()
                    var jsonInitIdx = -1
                    var hasStaticJsonParser = false
                    var i = 0
                    while (i < code.size) {
                        val insn = code[i]
                        val mRef = getMethodRef(insn)
                        if (mRef != null) {
                            if (jsonInitIdx < 0 &&
                                mRef.definingClass == "Lorg/json/JSONObject;" &&
                                mRef.name == "<init>" &&
                                mRef.parameterTypes.map { it.toString() } == listOf(STRING)
                            ) {
                                jsonInitIdx = i
                            }
                            if (insn.opcode == Opcode.INVOKE_STATIC &&
                                isObjectType(mRef.returnType) == true &&
                                mRef.parameterTypes.map { it.toString() } == listOf("Lorg/json/JSONObject;")
                            ) {
                                hasStaticJsonParser = true
                            }
                        }
                        i = i + 1
                    }
                    if (jsonInitIdx >= 0 && hasStaticJsonParser == true) {
                        paramsPair = classDef to m
                        paramsJsonIdx = jsonInitIdx
                    }
                }

                if (copyPair == null &&
                    m.returnType == "V" &&
                    AccessFlags.PUBLIC.isSet(flags) == true &&
                    AccessFlags.STATIC.isSet(flags) == true &&
                    AccessFlags.FINAL.isSet(flags) == true &&
                    paramCount == 2 &&
                    isObjectType(params[0].toString()) == true &&
                    isObjectType(params[1].toString()) == true &&
                    methodHasAllStrings(m, listOf("ChatDialogView")) == true &&
                    methodInvokes(m, "Ljava/util/ArrayList;", "size") == true &&
                    methodInvokes(m, "Ljava/util/ArrayList;", "toArray") == true
                ) {
                    val code = impl.instructions.toList()
                    var hasMsgIdField = false
                    var hasCharSeqCast = false
                    for (insn in code) {
                        if (insn.opcode == Opcode.IGET_OBJECT) {
                            val fRef = getFieldRef(insn)
                            if (fRef != null && fRef.definingClass == MESSAGE_ID && fRef.type == STRING) {
                                hasMsgIdField = true
                            }
                        } else if (insn.opcode == Opcode.CHECK_CAST && (insn is ReferenceInstruction) == true) {
                            val tRef = insn.reference
                            if (tRef is TypeReference && tRef.type == "[Ljava/lang/CharSequence;") {
                                hasCharSeqCast = true
                            }
                        }
                    }
                    if (hasMsgIdField == true && hasCharSeqCast == true) {
                        copyPair = classDef to m
                    }
                }
            }
        }

        val chatViewDef = classDefByOrNull(CHAT_VIEW) ?: error("Rich text: ChatView not found")
        var flattenMethodOrig: Method? = null
        for (m in chatViewDef.methods) {
            if (m.returnType == STRING &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0].toString() == "Landroid/text/Editable;" &&
                isObjectType(m.parameterTypes[1].toString()) == true &&
                methodInvokes(m, "Landroid/text/Spanned;", "getSpans") == true &&
                methodHasAllStrings(m, listOf("1000310")) == true
            ) {
                flattenMethodOrig = m
                break
            }
        }

        val inputBarDef = classDefByOrNull(CHAT_INPUT_BAR) ?: error("Rich text: ChatInputBar not found")
        var initMethodOrig: Method? = null
        var initSplitIdx = -1
        var rightFuncMethodOrig: Method? = null
        for (m in inputBarDef.methods) {
            val impl = m.implementation ?: continue
            if (initMethodOrig == null &&
                m.name == "<init>" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.CONSTRUCTOR.isSet(m.accessFlags) == true &&
                m.parameterTypes.size == 5 &&
                m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                m.parameterTypes[1].toString() == STRING &&
                isObjectType(m.parameterTypes[2].toString()) == true &&
                isObjectType(m.parameterTypes[3].toString()) == true &&
                isObjectType(m.parameterTypes[4].toString()) == true
            ) {
                val code = impl.instructions.toList()
                val idx = findInstructionSequence(code) { insn ->
                    val mRef = getMethodRef(insn)
                    mRef != null &&
                        mRef.definingClass == "Landroid/view/ViewGroup;" &&
                        mRef.name == "setMotionEventSplittingEnabled"
                }
                if (idx >= 0) {
                    initMethodOrig = m
                    initSplitIdx = idx
                }
            }

            if (rightFuncMethodOrig == null &&
                m.name == "setupLayoutRightFunctions" &&
                m.returnType == "V" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                m.parameterTypes.size == 1 &&
                isObjectType(m.parameterTypes[0].toString()) == true &&
                methodInvokes(m, "Landroid/view/ViewGroup;", "removeAllViews") == true
            ) {
                val code = impl.instructions.toList()
                val hasAddView = code.any { insn ->
                    val mRef = getMethodRef(insn)
                    mRef != null &&
                        mRef.definingClass == "Landroid/view/ViewGroup;" &&
                        mRef.name == "addView" &&
                        mRef.parameterTypes.map { it.toString() } == listOf("Landroid/view/View;", "I", "I")
                }
                if (hasAddView == true) {
                    rightFuncMethodOrig = m
                }
            }
        }

        val gateFound = gatePair ?: error("Rich text: RichTextGate method not found")
        val sendFound = sendPair ?: error("Rich text: SendTextMessage method not found")
        val flattenOrig = flattenMethodOrig ?: error("Rich text: FlattenComposer method not found")
        if (stylePairCount != 1 || styleRemoteInt == null || styleRemoteString == null) {
            error("Rich text: TextStyleParse method not uniquely found (count=$stylePairCount)")
        }
        val initOrig = initMethodOrig ?: error("Rich text: ChatInputBar.<init> not found")
        val rightFuncOrig = rightFuncMethodOrig ?: error("Rich text: setupLayoutRightFunctions not found")
        val paramsFound = paramsPair ?: error("Rich text: RichTextParams method not found")
        val copyFound = copyPair ?: error("Rich text: MessageCopy method not found")

        val gate = gateFound.second
        val message = gate.definingClass
        val gateCode = gate.implementation!!.instructions.toList()
        val instRef = (gateCode[gateInstanceOfIdx] as ReferenceInstruction).reference as TypeReference
        val textContent = instRef.type
        val content = mutableClassDefBy(textContent).superclass
            ?: error("Rich text: superclass of $textContent not found")

        var contentField: String? = null
        for (insn in gateCode) {
            if (insn.opcode == Opcode.IGET_OBJECT) {
                val fRef = getFieldRef(insn)
                if (fRef != null && fRef.definingClass == message && fRef.type == content) {
                    contentField = "${fRef.definingClass}->${fRef.name}:${fRef.type}"
                    break
                }
            }
        }
        if (contentField == null) {
            error("Rich text: content field not found in $message->${gate.name}")
        }
        val hasJsonCtor = mutableClassDefBy(textContent).methods.any {
            it.name == "<init>" && it.parameterTypes.map { t -> t.toString() } == listOf("Lorg/json/JSONObject;")
        }
        if (hasJsonCtor == false) {
            error("Rich text: $textContent missing <init>(JSONObject)")
        }

        val configClass = mutableClassDefBy(RICH_TEXT_CONFIG)
        replaceConfigStub(
            configClass,
            "remoteInt",
            """
            invoke-static {p0, p1}, $styleRemoteInt
            move-result p0
            return p0
            """,
        )
        replaceConfigStub(
            configClass,
            "remoteString",
            """
            invoke-static {p0, p1}, $styleRemoteString
            move-result-object p0
            return-object p0
            """,
        )

        val flatten = findMethodIndex(chatViewDef, flattenOrig)
        val flattenCode = flatten.implementation!!.instructions.toList()
        val mentionFields = HashSet<String>()
        for (insn in flattenCode) {
            val fRef = getFieldRef(insn)
            if (fRef != null && fRef.definingClass == MENTION_SPAN) {
                mentionFields.add("${fRef.name}:${fRef.type}")
            }
        }
        val requiredMentionFields = listOf("b:I", "c:I", "e:$STRING", "f:$STRING")
        if (mentionFields.containsAll(requiredMentionFields) == false) {
            error("Rich text: mention span fields changed ($mentionFields)")
        }
        val publicMentionFields = classDefBy(MENTION_SPAN).fields
            .filter { AccessFlags.PUBLIC.isSet(it.accessFlags) == true }
            .map { "${it.name}:${it.type}" }
            .toSet()
        if (publicMentionFields.containsAll(requiredMentionFields) == false) {
            error("Rich text: MentionSpan required public fields missing ($publicMentionFields)")
        }

        val returnIndex = flattenCode.indices.single { idx ->
            flattenCode[idx].opcode == Opcode.RETURN_OBJECT &&
                idx >= 2 &&
                flattenCode[idx - 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
                getMethodRef(flattenCode[idx - 2])?.let { ref ->
                    ref.definingClass == "Ljava/lang/StringBuilder;" && ref.name == "toString"
                } == true
        }
        val resultRegister = flatten.getInstruction<OneRegisterInstruction>(returnIndex).registerA
        if (flatten.getInstruction<OneRegisterInstruction>(returnIndex - 1).registerA != resultRegister) {
            error("Rich text: flatten return register mismatch")
        }
        requireFallThrough(flatten, 0)
        requireFallThrough(flatten, returnIndex)
        flatten.addInstruction(
            returnIndex,
            "invoke-static {v$resultRegister}, $RICH_TEXT_SEND->afterFlatten(Ljava/lang/String;)V",
        )
        flatten.addInstruction(
            0,
            "invoke-static {p1}, $RICH_TEXT_SEND->beforeFlatten(Landroid/text/Editable;)V",
        )

        val send = findMethodIndex(sendFound.first, sendFound.second)
        val sendCode = send.implementation!!.instructions.toList()
        val buildIndex = sendCode.indexOfFirst { insn ->
            insn.opcode == Opcode.INVOKE_VIRTUAL &&
                getMethodRef(insn)?.let { ref ->
                    ref.returnType == message && ref.parameterTypes.isEmpty() == true
                } == true
        }
        if (buildIndex < 0) {
            error("Rich text: builder.build() not found in send method")
        }
        if (sendCode[buildIndex + 1].opcode != Opcode.MOVE_RESULT_OBJECT) {
            error("Rich text: expected move-result-object after build()")
        }
        val messageRegister = send.getInstruction<OneRegisterInstruction>(buildIndex + 1).registerA
        val layoutIndex = buildIndex + 2
        val layoutInsn = sendCode[layoutIndex]
        val layoutRef = getMethodRef(layoutInsn)
        if (layoutInsn.opcode != Opcode.INVOKE_VIRTUAL ||
            layoutRef == null ||
            layoutRef.definingClass != message ||
            layoutRef.parameterTypes.isEmpty() == false ||
            layoutRef.returnType != "V"
        ) {
            error("Rich text: unexpected layout instruction at send hook")
        }
        if (send.getInstruction<FiveRegisterInstruction>(layoutIndex).registerC != messageRegister) {
            error("Rich text: layout receiver does not match message register")
        }
        if (send.implementation!!.registerCount != 15) {
            error("Rich text: unexpected registerCount in send method (${send.implementation!!.registerCount})")
        }
        if (messageRegister == 3 || messageRegister == 4) {
            error("Rich text: message register collides with scratch registers v3/v4")
        }
        for (register in listOf(3, 4)) {
            val tail = sendCode.drop(layoutIndex)
            val firstUse = tail.indexOfFirst { insn -> usesRegister(insn, register) == true }
            if (firstUse < 0) {
                error("Rich text: v$register is never written after the send hook")
            }
            for (k in 0..firstUse) {
                if (touchesWidePair(tail[k], register) == true) {
                    error("Rich text: wide ${tail[k].opcode} touches v$register before it is written")
                }
            }
            val next = tail[firstUse]
            if (next.opcode != Opcode.CONST_4 && next.opcode != Opcode.CONST_STRING) {
                error("Rich text: v$register is not free at the send hook (${next.opcode})")
            }
            if ((next as OneRegisterInstruction).registerA != register) {
                error("Rich text: first write of v$register has unexpected operand")
            }
        }
        requireFallThrough(send, layoutIndex)
        send.addInstructionsWithLabels(
            layoutIndex,
            """
            invoke-static {p1}, $RICH_TEXT_SEND->buildRtfContent(Ljava/lang/String;)Lorg/json/JSONObject;
            move-result-object v3
            if-eqz v3, :ht_rtf_skip
            new-instance v4, $textContent
            invoke-direct {v4, v3}, $textContent-><init>(Lorg/json/JSONObject;)V
            iput-object v4, v$messageRegister, $contentField
            """.trimIndent(),
            ExternalLabel("ht_rtf_skip", send.getInstruction(layoutIndex)),
        )

        val init = findMethodIndex(inputBarDef, initOrig)
        val initCode = init.implementation!!.instructions.toList()
        val rowIndex = initSplitIdx - 1
        val rowRead = initCode[rowIndex]
        val rowFieldRef = getFieldRef(rowRead)
        if (rowRead.opcode != Opcode.IGET_OBJECT ||
            rowFieldRef == null ||
            rowFieldRef.definingClass != CHAT_INPUT_BAR ||
            rowFieldRef.type != FRAME_LAYOUT
        ) {
            error("Rich text: unexpected input bar constructor tail (${rowRead.opcode})")
        }
        val rowTwoReg = rowRead as TwoRegisterInstruction
        if (init.getInstruction<FiveRegisterInstruction>(initSplitIdx).registerC != rowTwoReg.registerA) {
            error("Rich text: input bar row register mismatch")
        }
        val barRegister = rowTwoReg.registerB
        val thisRegister = init.implementation!!.registerCount - 6
        val firstInsn = initCode[0]
        if (firstInsn.opcode != Opcode.MOVE_OBJECT_FROM16 ||
            (firstInsn as TwoRegisterInstruction).registerA != barRegister ||
            firstInsn.registerB != thisRegister
        ) {
            error("Rich text: input bar this register changed")
        }
        for (k in 1 until rowIndex) {
            if (writesRegister(initCode[k], barRegister) == true) {
                error("Rich text: v$barRegister is not this at input bar hook")
            }
        }
        requireFallThrough(init, rowIndex)
        init.addInstruction(
            rowIndex,
            "invoke-static {v$barRegister}, $RICH_TEXT_TOOLBAR->onInputBarCreated($FRAME_LAYOUT)V",
        )

        val rightFunctions = findMethodIndex(inputBarDef, rightFuncOrig)
        val rightCode = rightFunctions.implementation!!.instructions.toList()
        val rfFirst = rightCode[0]
        val rfFieldRef = getFieldRef(rfFirst)
        if (rfFirst.opcode != Opcode.IGET_OBJECT ||
            rfFieldRef == null ||
            rfFieldRef.definingClass != CHAT_INPUT_BAR ||
            rfFieldRef.type != LINEAR_LAYOUT ||
            (rfFirst as TwoRegisterInstruction).registerB != rightFunctions.implementation!!.registerCount - 2
        ) {
            error("Rich text: unexpected right-functions prologue")
        }
        val groupRegister = rfFirst.registerA
        for (k in 1 until rightCode.size) {
            if (writesRegister(rightCode[k], groupRegister) == true) {
                error("Rich text: v$groupRegister is reassigned in setupLayoutRightFunctions")
            }
        }
        val rightReturn = rightCode.indices.single { rightCode[it].opcode == Opcode.RETURN_VOID }
        rightFunctions.replaceInstruction(
            rightReturn,
            "invoke-static {p0, v$groupRegister}, $RICH_TEXT_TOOLBAR->onRightFunctions($FRAME_LAYOUT$LINEAR_LAYOUT)V",
        )
        rightFunctions.addInstruction(rightReturn + 1, "return-void")

        val sendOriginal = sendFound.second
        val sendOriginalCode = sendOriginal.implementation!!.instructions.toList()
        val textParameter = sendOriginal.implementation!!.registerCount - 9
        val buildCall = getMethodRef(sendOriginalCode[buildIndex])!!
        val builderText = sendOriginalCode.take(buildIndex).mapNotNull { insn ->
            if (insn.opcode != Opcode.IPUT_OBJECT) {
                return@mapNotNull null
            }
            if ((insn as TwoRegisterInstruction).registerA != textParameter) {
                return@mapNotNull null
            }
            val fRef = getFieldRef(insn)
            if (fRef != null && fRef.definingClass == buildCall.definingClass && fRef.type == STRING) {
                "${fRef.definingClass}->${fRef.name}:${fRef.type}"
            } else {
                null
            }
        }.single()
        val builderMethod = classDefBy(buildCall.definingClass).methods.single {
            it.name == buildCall.name && it.parameterTypes.isEmpty() == true && it.returnType == message
        }
        val builderCode = builderMethod.implementation!!.instructions.toList()
        val textField = builderCode.indices.mapNotNull { idx ->
            val read = builderCode[idx]
            val write = builderCode.getOrNull(idx + 1) ?: return@mapNotNull null
            if (read.opcode != Opcode.IGET_OBJECT || write.opcode != Opcode.IPUT_OBJECT) {
                return@mapNotNull null
            }
            val source = getFieldRef(read) ?: return@mapNotNull null
            if ("${source.definingClass}->${source.name}:${source.type}" != builderText) {
                return@mapNotNull null
            }
            if ((write as TwoRegisterInstruction).registerA != (read as TwoRegisterInstruction).registerA) {
                return@mapNotNull null
            }
            val dest = getFieldRef(write)
            if (dest != null && dest.definingClass == message && dest.type == STRING) {
                "${dest.definingClass}->${dest.name}:${dest.type}"
            } else {
                null
            }
        }.single()

        val paramsParse = paramsFound.second
        if (paramsParse.definingClass != textContent) {
            error("Rich text: params parser is not on $textContent")
        }
        val paramsCode = paramsParse.implementation!!.instructions.toList()
        val paramsRead = paramsCode[paramsJsonIdx - 1]
        if (paramsRead.opcode != Opcode.IGET_OBJECT ||
            (paramsRead as TwoRegisterInstruction).registerA != (paramsCode[paramsJsonIdx] as FiveRegisterInstruction).registerD
        ) {
            error("Rich text: params are not read right before new JSONObject(String)")
        }
        val paramsRef = getFieldRef(paramsRead)!!
        val actionRef = gateCode.first { insn ->
            insn.opcode == Opcode.IGET_OBJECT && getFieldRef(insn)?.type == STRING
        }.let { getFieldRef(it)!! }
        if (paramsRef.definingClass != content || paramsRef.type != STRING || paramsRef.name == actionRef.name) {
            error("Rich text: unexpected params field $paramsRef")
        }
        val paramsField = "${paramsRef.definingClass}->${paramsRef.name}:${paramsRef.type}"

        val copy = findMethodIndex(copyFound.first, copyFound.second)
        if (copy.parameterTypes.first().toString() != message) {
            error("Rich text: copy entry does not take $message")
        }
        if (copy.implementation!!.registerCount - 2 < 2) {
            error("Rich text: copy entry has no scratch registers")
        }
        requireFallThrough(copy, 0)
        copy.addInstructionsWithLabels(
            0,
            """
            if-eqz p0, :ht_copy_skip
            const/4 v0, 0x0
            invoke-virtual {p0}, $message->${gate.name}()Z
            move-result v1
            if-eqz v1, :ht_copy_plain
            iget-object v0, p0, $contentField
            iget-object v0, v0, $paramsField
            :ht_copy_plain
            iget-object v1, p0, $textField
            invoke-static {v1, v0}, $RICH_TEXT_CLIPBOARD->onMessageCopy(Ljava/lang/String;Ljava/lang/String;)V
            """.trimIndent(),
            ExternalLabel("ht_copy_skip", copy.getInstruction(0)),
        )

        var scaleSendPair: Pair<ClassDef, Method>? = null
        classDefForEach { classDef ->
            if (scaleSendPair != null) {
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
                    scaleSendPair = Pair(classDef, m)
                    break
                }
            }
        }

        if (scaleSendPair != null) {
            val sendDef = scaleSendPair!!.first
            val sendTarget = scaleSendPair!!.second
            val llngType = sendTarget.parameterTypes[4].toString()
            injectSettingsMeta("richTextLlngClass", descriptorToClassName(llngType))
            val mutSendMethod = findMethodIndex(sendDef, sendTarget)
            mutSendMethod.addInstructions(
                0,
                """
                invoke-static/range {p5 .. p5}, $RICH_TEXT_SEND->applyTextScale(Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object p5
                check-cast p5, $llngType
                """.trimIndent(),
            )
        }
    }
}
