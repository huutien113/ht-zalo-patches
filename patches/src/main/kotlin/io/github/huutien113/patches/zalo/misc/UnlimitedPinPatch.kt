package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val UNLIMITED_PIN_COUNT_HEX = "0x270f"
private const val PIN_PREF_KEY = "MAX_ITEM_PIN_PREF"
private const val PIN_OTHER_KEY = "features@pin_setting@maxPinOther"
private const val UNLIMITED_PIN_HELPER = "Lio/github/huutien113/extension/zalo/misc/UnlimitedPinHelper;"

@Suppress("unused")
val unlimitedPinPatch = bytecodePatch(
    name = "Unlimited pinned conversations",
    description = "Remove limits on pinned conversations and community creation quota.",
    default = false,
) {
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")
    compatibleWith(COMPATIBILITY_ZALO)

    execute {
        var prefClassType: String? = null
        var prefMethodName: String? = null

        var maxPinWrapperClassType: String? = null
        var maxPinWrapperMethodName: String? = null

        var remoteConfigClassType: String? = null
        var remoteConfigIntMethodName: String? = null

        var communityQuotaClassType: String? = null

        var quotaConfigClassType: String? = null
        var quotaParseMethodName: String? = null

        classDefForEach { classDef ->
            val classType = classDef.type
            if (classType.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }

            var isRemoteConfigClass = false
            for (m in classDef.methods) {
                if (methodHasContainsString(m, "init with uid=") == true) {
                    isRemoteConfigClass = true
                }
                if (methodHasAllStrings(m, listOf("features@business_account@community_config@dialog_create_community_limit_quota@title@vi")) == true) {
                    communityQuotaClassType = classType
                }
            }

            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("get XML preference -> force to db, need clean code: %s")) == true
                ) {
                    prefClassType = classType
                    prefMethodName = m.name
                }

                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf(PIN_OTHER_KEY)) == true &&
                    methodHasAllLiterals(m, listOf(50L)) == true
                ) {
                    maxPinWrapperClassType = classType
                    maxPinWrapperMethodName = m.name
                }

                if (isRemoteConfigClass == true &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[1].toString() == "I"
                ) {
                    remoteConfigClassType = classType
                    remoteConfigIntMethodName = m.name
                }

                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Lorg/json/JSONObject;" &&
                    methodHasAllStrings(m, listOf("owned_community_quota", "enable_create_upgrade_community")) == true
                ) {
                    quotaConfigClassType = classType
                    quotaParseMethodName = m.name
                }
            }
        }

        val resolvedPrefClass = prefClassType ?: error("Pin XML preference class not found")
        val resolvedPrefMethod = prefMethodName ?: error("Pin XML preference method not found")
        val prefMutable = mutableClassDefBy(resolvedPrefClass)
        var hookedPref = false
        for (m in prefMutable.methods) {
            if (m.name == resolvedPrefMethod &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "I" &&
                m.parameterTypes.size == 3 &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("Pin XML preference method has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_unlimited_pin_pref",
                    """
                    const-string v0, "$PIN_PREF_KEY"
                    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :cont_unlimited_pin_pref
                    const/16 v0, $UNLIMITED_PIN_COUNT_HEX
                    return v0
                    """.trimIndent(),
                )
                hookedPref = true
                break
            }
        }
        if (hookedPref == false) {
            error("Pin XML preference hook failed")
        }

        val resolvedMaxPinClass = maxPinWrapperClassType ?: error("maxPinOther wrapper class not found")
        val resolvedMaxPinMethod = maxPinWrapperMethodName ?: error("maxPinOther wrapper method not found")
        val maxPinMutable = mutableClassDefBy(resolvedMaxPinClass)
        var hookedMaxPinWrapper = false
        for (m in maxPinMutable.methods) {
            if (m.name == resolvedMaxPinMethod &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "I" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("maxPinOther wrapper method has no local register")
                }
                m.addInstructions(
                    0,
                    """
                    const/16 v0, $UNLIMITED_PIN_COUNT_HEX
                    return v0
                    """.trimIndent(),
                )
                hookedMaxPinWrapper = true
                break
            }
        }
        if (hookedMaxPinWrapper == false) {
            error("maxPinOther wrapper hook failed")
        }

        val resolvedRemoteClass = remoteConfigClassType ?: error("Remote config class not found")
        val resolvedRemoteMethod = remoteConfigIntMethodName ?: error("Remote config int method not found")
        val remoteMutable = mutableClassDefBy(resolvedRemoteClass)
        var hookedRemoteConfig = false
        for (m in remoteMutable.methods) {
            if (m.name == resolvedRemoteMethod &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "I" &&
                m.parameterTypes.size == 2 &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("Remote config int method has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_unlimited_pin_remote",
                    """
                    const-string v0, "$PIN_OTHER_KEY"
                    invoke-virtual {v0, p0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :cont_unlimited_pin_remote
                    const/16 v0, $UNLIMITED_PIN_COUNT_HEX
                    return v0
                    """.trimIndent(),
                )
                hookedRemoteConfig = true
                break
            }
        }
        if (hookedRemoteConfig == false) {
            error("Remote config int hook failed")
        }

        val resolvedCommunityClass = communityQuotaClassType ?: error("Community quota helper class not found")
        val communityMutable = mutableClassDefBy(resolvedCommunityClass)
        var hookedQuotaCount = false
        var hookedQuotaEnabled = false
        var prefixSourceClass: String? = null
        var prefixSourceMethod: String? = null

        for (m in communityMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false || m.parameterTypes.isEmpty() == false || m.implementation == null) {
                continue
            }
            if (m.returnType == "I") {
                if (methodLocalCount(m) < 1) {
                    error("Community quota count method has no local register")
                }
                val impl = m.implementation
                if (impl != null && prefixSourceClass == null) {
                    for (insn in impl.instructions) {
                        if ((insn is ReferenceInstruction) == true) {
                            val ref = insn.reference
                            if ((ref is MethodReference) == true &&
                                ref.returnType == "I" &&
                                ref.parameterTypes.isEmpty() == true &&
                                ref.definingClass.startsWith("L") == true &&
                                ref.definingClass.startsWith("Ljava/") == false
                            ) {
                                prefixSourceClass = ref.definingClass
                                prefixSourceMethod = ref.name
                                break
                            }
                        }
                    }
                }
                m.addInstructions(
                    0,
                    """
                    const/16 v0, $UNLIMITED_PIN_COUNT_HEX
                    return v0
                    """.trimIndent(),
                )
                hookedQuotaCount = true
            } else if (m.returnType == "Z") {
                if (methodLocalCount(m) < 1) {
                    error("Community quota boolean method has no local register")
                }
                m.addInstructions(
                    0,
                    """
                    const/4 v0, 0x1
                    return v0
                    """.trimIndent(),
                )
                hookedQuotaEnabled = true
            }
        }
        if (hookedQuotaCount == false) {
            error("Community quota count method not found")
        }
        if (hookedQuotaEnabled == false) {
            error("Community quota boolean method not found")
        }

        val resolvedQuotaConfigClass = quotaConfigClassType ?: error("Community quota config owner class not found")
        val resolvedQuotaParseMethod = quotaParseMethodName ?: error("Community quota config parse method not found")
        val quotaConfigMutable = mutableClassDefBy(resolvedQuotaConfigClass)
        for (m in quotaConfigMutable.methods) {
            if (m.name != resolvedQuotaParseMethod || m.parameterTypes.size != 1 || m.returnType != "V") {
                continue
            }
            val impl = m.implementation ?: error("Community quota parse method has no implementation")

            val insns = impl.instructions.toList()
            var containerType: String? = null
            var enableFieldName: String? = null
            var quotaFieldName: String? = null
            var seenEnableKey = false
            var seenQuotaKey = false

            for (idx in 0 until insns.size) {
                val insn = insns[idx]
                if ((insn is ReferenceInstruction) == false) {
                    continue
                }
                val ref = insn.reference
                if (ref is StringReference) {
                    if (ref.string == "enable_create_upgrade_community") {
                        seenEnableKey = true
                    } else if (ref.string == "owned_community_quota") {
                        seenQuotaKey = true
                    }
                } else if (ref is FieldReference && ref.type == "Ljava/util/HashMap;") {
                    if (seenEnableKey == true && enableFieldName == null) {
                        containerType = ref.definingClass
                        enableFieldName = ref.name
                        seenEnableKey = false
                    } else if (seenQuotaKey == true && quotaFieldName == null) {
                        containerType = ref.definingClass
                        quotaFieldName = ref.name
                        seenQuotaKey = false
                    }
                }
            }

            val resolvedContainerType = containerType ?: error("Community quota container class not found")
            val resolvedEnableField = enableFieldName ?: error("Community enable HashMap field not found")
            val resolvedQuotaField = quotaFieldName ?: error("Community quota HashMap field not found")

            var holderFieldName: String? = null
            for (field in quotaConfigMutable.fields) {
                if (field.type == resolvedContainerType) {
                    holderFieldName = field.name
                    break
                }
            }
            val resolvedHolderField = holderFieldName ?: error("Community quota holder field not found")

            m.addInstruction(
                0,
                "invoke-static/range {p0 .. p0}, $UNLIMITED_PIN_HELPER->onQuotaParseEnter(Ljava/lang/Object;)V",
            )
            addBeforeAllVoidReturns(
                m,
                "invoke-static {}, $UNLIMITED_PIN_HELPER->onQuotaParseExit()V",
            )
            injectSettingsMeta("upHolderField", resolvedHolderField)
            injectSettingsMeta("upEnableField", resolvedEnableField)
            injectSettingsMeta("upQuotaField", resolvedQuotaField)
            if (prefixSourceClass != null && prefixSourceMethod != null) {
                injectSettingsMeta("upPrefixClass", descriptorToClassName(prefixSourceClass!!))
                injectSettingsMeta("upPrefixMethod", prefixSourceMethod!!)
            }
            break
        }
    }
}
