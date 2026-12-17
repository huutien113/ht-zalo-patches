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
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val PRIVACY_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/privacy/PrivacyHookHelper;"
private const val NATIVE_SOCKET_TYPE = "Lcom/zing/zalocore/connection/socket/NativeSocket;"
private const val MAIN_TAB_SEARCH_BAR_TYPE = "Lcom/zing/zalo/ui/maintab/MainTabSearchBar;"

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

@Suppress("unused")
val nightOwlModePatch = bytecodePatch(
    name = "Night Owl mode",
    description = "Adds Night Owl scheduled stealth mode under Privacy settings.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(
        bypassSignaturePatch,
        settingsPatch,
        socketSendHookPatch,
        typingHooksPatch,
        seenHooksPatch,
        deliveryHooksPatch,
        storyHooksPatch,
    )
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("night_owl")

        var setPrivacyTarget: Pair<ClassDef, Method>? = null
        var getLocalOnlineTarget: Pair<ClassDef, Method>? = null
        var setLocalOnlineTarget: Pair<ClassDef, Method>? = null

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                val params = m.parameterTypes
                if (setPrivacyTarget == null &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 3 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "I" &&
                    params[2].toString() == "Ljava/lang/String;" &&
                    methodHasAllLiterals(m, listOf(273L)) == true
                ) {
                    setPrivacyTarget = classDef to m
                } else if (getLocalOnlineTarget == null &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Z" &&
                    params.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("PRIVACY_SETTINGS_SHOW_ONLINE_STATUS_")) == true
                ) {
                    getLocalOnlineTarget = classDef to m
                } else if (setLocalOnlineTarget == null &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    params.size == 2 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "I" &&
                    methodHasAllStrings(m, listOf("PRIVACY_SETTINGS_SHOW_ONLINE_STATUS_")) == true
                ) {
                    setLocalOnlineTarget = classDef to m
                }
            }
        }

        val resolvedSetPrivacy = setPrivacyTarget
        if (resolvedSetPrivacy == null) {
            error("NightOwl setPrivacy273 method not found")
        }
        injectSettingsMeta("setPrivacyClass", descriptorToClassName(resolvedSetPrivacy.first.type))
        injectSettingsMeta("setPrivacyMethod", resolvedSetPrivacy.second.name)

        val resolvedGetLocalOnline = getLocalOnlineTarget
        if (resolvedGetLocalOnline == null) {
            error("NightOwl getLocalOnline method not found")
        }
        injectSettingsMeta("getLocalOnlineClass", descriptorToClassName(resolvedGetLocalOnline.first.type))
        injectSettingsMeta("getLocalOnlineMethod", resolvedGetLocalOnline.second.name)

        val getLocalOnlineMutableClass = mutableClassDefBy(resolvedGetLocalOnline.first)
        var getLocalOnlineHooked = false
        for (m in getLocalOnlineMutableClass.methods) {
            if (methodMatchesSignature(m, resolvedGetLocalOnline.second) == true) {
                if (methodLocalCount(m) < 1) {
                    error("NightOwl getLocalOnline method has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "continue_get_local_online",
                    """
                    invoke-static {}, $PRIVACY_HELPER_CLASS->shouldSpoofLocalOnline()Z
                    move-result v0
                    if-eqz v0, :continue_get_local_online
                    const/4 v0, 0x1
                    return v0
                    """.trimIndent(),
                )
                getLocalOnlineHooked = true
                break
            }
        }
        if (getLocalOnlineHooked == false) {
            error("NightOwl getLocalOnline mutable hook failed")
        }

        val resolvedSetLocalOnline = setLocalOnlineTarget
        if (resolvedSetLocalOnline == null) {
            error("NightOwl setLocalOnline method not found")
        }
        injectSettingsMeta("setLocalOnlineClass", descriptorToClassName(resolvedSetLocalOnline.first.type))
        injectSettingsMeta("setLocalOnlineMethod", resolvedSetLocalOnline.second.name)

        val setLocalOnlineMutableClass = mutableClassDefBy(resolvedSetLocalOnline.first)
        var setLocalOnlineHooked = false
        for (m in setLocalOnlineMutableClass.methods) {
            if (methodMatchesSignature(m, resolvedSetLocalOnline.second) == true) {
                if (methodLocalCount(m) < 1) {
                    error("NightOwl setLocalOnline method has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "continue_set_local_online",
                    """
                    invoke-static/range {p0 .. p1}, $PRIVACY_HELPER_CLASS->shouldBlockSetLocalOnline(II)Z
                    move-result v0
                    if-eqz v0, :continue_set_local_online
                    return-void
                    """.trimIndent(),
                )
                setLocalOnlineHooked = true
                break
            }
        }
        if (setLocalOnlineHooked == false) {
            error("NightOwl setLocalOnline mutable hook failed")
        }

        val nativeSocketMutable = mutableClassDefBy(NATIVE_SOCKET_TYPE)
        var onStateChangedHooked = false
        for (m in nativeSocketMutable.methods) {
            if (m.name == "onStateChanged" &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "I" &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "[B"
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p1}, $PRIVACY_HELPER_CLASS->onSocketStateEnter(II)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $PRIVACY_HELPER_CLASS->onSocketStateExit()V",
                )
                onStateChangedHooked = true
            }
        }
        if (onStateChangedHooked == false) {
            error("NativeSocket.onStateChanged(II[B)V static method not found")
        }

        val searchBarMutable = mutableClassDefBy(MAIN_TAB_SEARCH_BAR_TYPE)
        var searchBarHooked = false
        for (m in searchBarMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0].toString() == "Ljava/util/List;" &&
                m.parameterTypes[1].toString() == "Z"
            ) {
                if (methodLocalCount(m) < 1) {
                    error("MainTabSearchBar apply prompts method has no local register")
                }
                injectSettingsMeta("searchBarApplyMethod", m.name)
                addEntryWithContinueLabel(
                    m,
                    "continue_search_bar",
                    """
                    invoke-static/range {p0 .. p1}, $PRIVACY_HELPER_CLASS->onSearchBarPrompts(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;
                    move-result-object v0
                    if-eqz v0, :continue_search_bar
                    move-object/from16 p1, v0
                    const/4 v0, 0x0
                    move/from16 p2, v0
                    """.trimIndent(),
                )
                searchBarHooked = true
                break
            }
        }
        if (searchBarHooked == false) {
            error("MainTabSearchBar (Ljava/util/List;Z)V method not found")
        }
    }
}
