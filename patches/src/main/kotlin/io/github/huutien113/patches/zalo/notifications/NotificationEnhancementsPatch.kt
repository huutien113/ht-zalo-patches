package io.github.huutien113.patches.zalo.notifications

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val NOTIFICATION_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/notifications/NotificationHelper;"
private const val ZALO_RECEIVER_TYPE = "Lcom/zing/zalo/receiver/ZaloReceiver;"
private const val QUICK_MARK_READ_ACTION = "android.intent.action.ACTION_QUICK_MARK_AS_READ"

private data class MarkReadTriple(
    val factoryClass: String,
    val factoryMethod: String,
    val requestClass: String,
    val execMethod: String,
    val execParamType: String,
)

private fun extractMarkReadTripleFromInstructions(insns: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>): MarkReadTriple? {
    var factoryClass: String? = null
    var factoryMethod: String? = null
    var factoryReturnType: String? = null
    var requestClass: String? = null
    var execMethod: String? = null
    var execParamType: String? = null

    for (insn in insns) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == false) {
            continue
        }
        if (insn.opcode == Opcode.INVOKE_STATIC &&
            ref.parameterTypes.isEmpty() == true &&
            ref.returnType.startsWith("L") == true &&
            ref.returnType.startsWith("Ljava/") == false &&
            ref.returnType.startsWith("Landroid/") == false &&
            ref.returnType.startsWith("Lkotlin/") == false &&
            ref.definingClass.startsWith("Ljava/") == false &&
            ref.definingClass.startsWith("Landroid/") == false
        ) {
            factoryClass = ref.definingClass
            factoryMethod = ref.name
            factoryReturnType = ref.returnType
        } else if (insn.opcode == Opcode.INVOKE_DIRECT &&
            ref.name == "<init>" &&
            ref.returnType == "V" &&
            ref.parameterTypes.size == 1 &&
            ref.parameterTypes[0].toString() == "Ljava/util/List;" &&
            ref.definingClass.startsWith("Ljava/") == false &&
            ref.definingClass.startsWith("Landroid/") == false
        ) {
            requestClass = ref.definingClass
        } else if (insn.opcode == Opcode.INVOKE_VIRTUAL &&
            factoryReturnType != null &&
            ref.parameterTypes.size == 1
        ) {
            val p0 = ref.parameterTypes[0].toString()
            if (p0 == "Ljava/lang/Object;" || (requestClass != null && p0 == requestClass)) {
                execMethod = ref.name
                execParamType = p0
            }
        }
    }

    if (factoryClass != null && factoryMethod != null && requestClass != null && execMethod != null && execParamType != null) {
        return MarkReadTriple(factoryClass, factoryMethod, requestClass, execMethod, execParamType)
    }
    return null
}

@Suppress("unused")
val notificationEnhancementsPatch = bytecodePatch(
    name = "Notification enhancements",
    description = "Adds mark as read actions, filters promo notifications, enables stranger notifications, and hides call hangup toasts.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("notification_enhancements")

        val promoEnumTypes = HashSet<String>()
        val promoDispatchers = ArrayList<Method>()
        val notificationPosters = ArrayList<Pair<ClassDef, Method>>()
        val strangerNotiTargets = ArrayList<Pair<ClassDef, Method>>()
        var hangupToastField: FieldReference? = null
        val hangupToastOwners = ArrayList<Method>()

        classDefForEach { classDef ->
            for (f in classDef.staticFields) {
                if (f.name == "SOCIAL_STORY" || f.name == "ZALO_VIDEO") {
                    if (f.type.startsWith("L") == true && f.type.endsWith(";") == true) {
                        val fieldCls = classDefByOrNull(f.type)
                        if (fieldCls != null && AccessFlags.ENUM.isSet(fieldCls.accessFlags) == true) {
                            promoEnumTypes.add(f.type)
                        }
                    }
                }
                if (hangupToastField == null && f.name == "str_call_other_hangup_toast" && f.type == "I") {
                    hangupToastField = f
                }
            }

            for (m in classDef.methods) {
                if (m.returnType == "V" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("EXTRA_KEY_TYPE")) == true &&
                    (methodUsesFieldName(m, "SOCIAL_STORY") == true || methodUsesFieldName(m, "ZALO_VIDEO") == true)
                ) {
                    promoDispatchers.add(m)
                }

                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Landroid/app/Notification;" &&
                    methodHasAllStrings(
                        m,
                        listOf(
                            "notify_skipped",
                            "uid_changed",
                            "com.zing.zalo.intent.action.DELETE_NOTIFICATION",
                            "EXTRA_DATA_WRAP_NOTIFICATION_AUTO_CANCEL",
                        ),
                    ) == true
                ) {
                    notificationPosters.add(classDef to m)
                }

                if (m.returnType == "Z" &&
                    methodHasAllStrings(m, listOf("features@notification_config@out_app_noti@show_for_stranger_box")) == true
                ) {
                    strangerNotiTargets.add(classDef to m)
                }

                if (methodUsesFieldName(m, "str_call_other_hangup_toast") == true) {
                    hangupToastOwners.add(m)
                }
            }
        }

        // Sub-hook A: Promo notification filter
        var promoHooked = 0
        val hookedChannelMethods = HashSet<String>()
        if (promoEnumTypes.isEmpty() == false && promoDispatchers.isEmpty() == false) {
            for (dispatcher in promoDispatchers) {
                val impl = dispatcher.implementation ?: continue
                for (insn in impl.instructions) {
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    if (ref.name == "<init>" || ref.name == "<clinit>" || ref.returnType != "V") {
                        continue
                    }
                    var enumParamIndex = -1
                    for (idx in 0 until ref.parameterTypes.size) {
                        if (promoEnumTypes.contains(ref.parameterTypes[idx].toString()) == true) {
                            enumParamIndex = idx
                            break
                        }
                    }
                    if (enumParamIndex < 0) {
                        continue
                    }
                    val sigKey = "${ref.definingClass}->${ref.name}(${ref.parameterTypes.joinToString("")})${ref.returnType}"
                    if (hookedChannelMethods.add(sigKey) == false) {
                        continue
                    }
                    val targetClsDef = classDefByOrNull(ref.definingClass) ?: continue
                    val mutCls = mutableClassDefBy(targetClsDef)
                    for (m in mutCls.methods) {
                        if (m.name == ref.name &&
                            m.returnType == "V" &&
                            m.parameterTypes == ref.parameterTypes &&
                            m.implementation != null
                        ) {
                            if (methodLocalCount(m) < 1) {
                                continue
                            }
                            var regIdx = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) 0 else 1
                            for (i in 0 until enumParamIndex) {
                                val pt = m.parameterTypes[i].toString()
                                regIdx = regIdx + if (pt == "J" || pt == "D") 2 else 1
                            }
                            val pReg = "p$regIdx"
                            addEntryWithContinueLabel(
                                m,
                                "continue_promo_channel",
                                """
                                invoke-static/range {$pReg .. $pReg}, $NOTIFICATION_HELPER_CLASS->shouldBlockPromoChannel(Ljava/lang/Object;)Z
                                move-result v0
                                if-eqz v0, :continue_promo_channel
                                return-void
                                """.trimIndent(),
                            )
                            promoHooked = promoHooked + 1
                        }
                    }
                }
            }
        }

        for (pair in notificationPosters) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("NotificationPoster ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p1 .. p2}, $NOTIFICATION_HELPER_CLASS->applyCooldown(ILandroid/app/Notification;)V
                        invoke-static/range {p1 .. p2}, $NOTIFICATION_HELPER_CLASS->decorateMarkRead(ILandroid/app/Notification;)V
                        """.trimIndent(),
                    )
                    addEntryWithContinueLabel(
                        m,
                        "continue_promo_filter",
                        """
                        invoke-static/range {p2 .. p2}, $NOTIFICATION_HELPER_CLASS->shouldBlockPromoNotification(Landroid/app/Notification;)Z
                        move-result v0
                        if-eqz v0, :continue_promo_filter
                        return-void
                        """.trimIndent(),
                    )
                    promoHooked = promoHooked + 1
                }
            }
        }
        if (promoHooked == 0) {
            error("NotificationEnhancements promo filter target not found")
        }

        // Sub-hook B: Stranger notifications
        if (strangerNotiTargets.isEmpty() == true) {
            error("NotificationEnhancements stranger notification gate not found")
        }
        var strangerHooked = 0
        for (pair in strangerNotiTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "Z" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("Stranger notification gate ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "continue_stranger_noti",
                        """
                        invoke-static {}, $NOTIFICATION_HELPER_CLASS->shouldShowStrangerNotifications()Z
                        move-result v0
                        if-eqz v0, :continue_stranger_noti
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                    strangerHooked = strangerHooked + 1
                }
            }
        }
        if (strangerHooked == 0) {
            error("NotificationEnhancements stranger notification gate failed to hook")
        }

        // Sub-hook C: Hide call hangup toast
        val resolvedToastField = hangupToastField ?: error("str_call_other_hangup_toast field not found")
        if (hangupToastOwners.isEmpty() == true) {
            error("str_call_other_hangup_toast owner method not found")
        }
        val toastRefs = LinkedHashMap<String, MethodReference>()
        for (owner in hangupToastOwners) {
            val impl = owner.implementation ?: continue
            for (insn in impl.instructions) {
                if ((insn is ReferenceInstruction) == false) {
                    continue
                }
                val ref = insn.reference
                if ((ref is MethodReference) == true &&
                    ref.returnType == "V" &&
                    ref.parameterTypes.size == 3 &&
                    ref.parameterTypes[0].toString() == "I" &&
                    ref.parameterTypes[1].toString() == "Landroid/content/Context;" &&
                    ref.parameterTypes[2].toString() == "Ljava/lang/String;"
                ) {
                    val key = "${ref.definingClass}->${ref.name}"
                    toastRefs[key] = ref
                }
            }
        }
        if (toastRefs.isEmpty() == true) {
            error("Call hangup toast display method not found")
        }
        var toastHooked = 0
        for (toastRef in toastRefs.values) {
            val toastClsDef = classDefByOrNull(toastRef.definingClass) ?: continue
            val mutCls = mutableClassDefBy(toastClsDef)
            for (m in mutCls.methods) {
                if (m.name == toastRef.name &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes == toastRef.parameterTypes &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 2) {
                        error("Call hangup toast method ${m.definingClass}->${m.name} has fewer than 2 local registers")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "continue_hangup_toast",
                        """
                        sget v0, ${resolvedToastField.definingClass}->${resolvedToastField.name}:I
                        move/from16 v1, p0
                        if-ne v1, v0, :continue_hangup_toast
                        invoke-static {}, $NOTIFICATION_HELPER_CLASS->shouldHideCallHangupToast()Z
                        move-result v0
                        if-eqz v0, :continue_hangup_toast
                        return-void
                        """.trimIndent(),
                    )
                    toastHooked = toastHooked + 1
                }
            }
        }
        if (toastHooked == 0) {
            error("Call hangup toast display method failed to hook")
        }

        // Sub-hook D: Mark as read from notifications
        val receiverCls = classDefByOrNull(ZALO_RECEIVER_TYPE)
            ?: error("NotificationEnhancements ZaloReceiver not found")
        var receiverHandlerMethod: Method? = null
        for (m in receiverCls.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                m.parameterTypes[1].toString() == "Landroid/content/Intent;" &&
                methodHasAllStrings(m, listOf(QUICK_MARK_READ_ACTION, "EXTRA_UID")) == true
            ) {
                receiverHandlerMethod = m
                break
            }
        }
        val resolvedReceiverHandler = receiverHandlerMethod
            ?: error("NotificationEnhancements ZaloReceiver mark-read handler method not found")

        val receiverInsns = resolvedReceiverHandler.implementation?.instructions?.toList()
            ?: error("NotificationEnhancements ZaloReceiver handler has no implementation")
        var quickReadStartIdx = -1
        for (i in 0 until receiverInsns.size) {
            val insn = receiverInsns[i]
            if (insn.opcode == Opcode.CONST_STRING && (insn is ReferenceInstruction) == true) {
                val sRef = insn.reference
                if ((sRef is StringReference) == true && sRef.string == QUICK_MARK_READ_ACTION) {
                    quickReadStartIdx = i
                    break
                }
            }
        }
        if (quickReadStartIdx < 0) {
            error("NotificationEnhancements ACTION_QUICK_MARK_AS_READ anchor not found in ZaloReceiver")
        }

        val branchInsns = ArrayList<com.android.tools.smali.dexlib2.iface.instruction.Instruction>()
        val upperIdx = Math.min(receiverInsns.size, quickReadStartIdx + 40)
        for (i in quickReadStartIdx + 1 until upperIdx) {
            val insn = receiverInsns[i]
            if (insn.opcode == Opcode.CONST_STRING && (insn is ReferenceInstruction) == true) {
                val sRef = insn.reference
                if ((sRef is StringReference) == true && sRef.string.contains("QUICK_REPLY_MESSAGE") == true) {
                    break
                }
            }
            branchInsns.add(insn)
        }

        var markReadTriple = extractMarkReadTripleFromInstructions(branchInsns)
        var singleHelperClass: String? = null
        var singleHelperMethod: String? = null
        for (insn in branchInsns) {
            if (insn.opcode == Opcode.INVOKE_STATIC && (insn is ReferenceInstruction) == true) {
                val ref = insn.reference
                if ((ref is MethodReference) == true &&
                    ref.returnType == "V" &&
                    ref.parameterTypes.size == 1 &&
                    ref.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    ref.definingClass.startsWith("Ljava/") == false &&
                    ref.definingClass.startsWith("Landroid/") == false &&
                    ref.definingClass.startsWith("Lkotlin/") == false
                ) {
                    val helperCls = classDefByOrNull(ref.definingClass) ?: continue
                    for (hm in helperCls.methods) {
                        if (hm.name == ref.name &&
                            AccessFlags.STATIC.isSet(hm.accessFlags) == true &&
                            hm.returnType == "V" &&
                            hm.parameterTypes.size == 1 &&
                            hm.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                            hm.implementation != null
                        ) {
                            singleHelperClass = helperCls.type
                            singleHelperMethod = hm.name
                            if (markReadTriple == null) {
                                markReadTriple = extractMarkReadTripleFromInstructions(hm.implementation!!.instructions.toList())
                            }
                            break
                        }
                    }
                    if (markReadTriple != null) {
                        break
                    }
                }
            }
        }

        if (markReadTriple == null && (singleHelperClass == null || singleHelperMethod == null)) {
            error("NotificationEnhancements MarkRead UseCase triple not found")
        }
        if (markReadTriple != null) {
            injectSettingsMeta("markReadFactoryClass", descriptorToClassName(markReadTriple.factoryClass))
            injectSettingsMeta("markReadFactoryMethod", markReadTriple.factoryMethod)
            injectSettingsMeta("markReadRequestClass", descriptorToClassName(markReadTriple.requestClass))
            injectSettingsMeta("markReadExecMethod", markReadTriple.execMethod)
            injectSettingsMeta("markReadExecParamType", descriptorToClassName(markReadTriple.execParamType))
        }
        if (singleHelperClass != null && singleHelperMethod != null) {
            injectSettingsMeta("markReadSingleHelperClass", descriptorToClassName(singleHelperClass))
            injectSettingsMeta("markReadSingleHelperMethod", singleHelperMethod)
        }

        val mutReceiverCls = mutableClassDefBy(receiverCls)
        var receiverHooked = false
        for (m in mutReceiverCls.methods) {
            if (m.name == resolvedReceiverHandler.name &&
                m.returnType == resolvedReceiverHandler.returnType &&
                m.parameterTypes == resolvedReceiverHandler.parameterTypes &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("ZaloReceiver handler has fewer than 1 local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "continue_mark_read_receiver",
                    """
                    invoke-static/range {p1 .. p2}, $NOTIFICATION_HELPER_CLASS->handleMarkReadReceiver(Landroid/content/Context;Landroid/content/Intent;)Z
                    move-result v0
                    if-eqz v0, :continue_mark_read_receiver
                    return-void
                    """.trimIndent(),
                )
                receiverHooked = true
            }
        }
        if (receiverHooked == false) {
            error("NotificationEnhancements ZaloReceiver mark-read hook failed")
        }
    }
}
