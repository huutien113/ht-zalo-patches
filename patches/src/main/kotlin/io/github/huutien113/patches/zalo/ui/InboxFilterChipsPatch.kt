package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val INBOX_FILTER_HELPER = "Lio/github/huutien113/extension/zalo/ui/InboxFilterHelper;"
private const val RECYCLER_VIEW_TYPE = "Landroidx/recyclerview/widget/RecyclerView;"
private const val ZALO_ACTIVITY_TYPE = "Lcom/zing/zalo/activity/ZaloActivity;"

@Suppress("unused")
val inboxFilterChipsPatch = bytecodePatch(
    name = "Inbox filter chips",
    description = "Adds All / Chats / Groups / OA / Strangers filter chips above the inbox list.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("inbox_filter_chips")

        var adapterClassDef: ClassDef? = null
        var themeControllerDirectClass: String? = null
        var themeControllerDirectMethod: String? = null
        var themeControllerFallbackClass: String? = null
        var themeControllerFallbackMethod: String? = null

        classDefForEach { classDef ->
            var classHasThemeKey = false
            var classDarkModeMethod: String? = null

            for (m in classDef.methods) {
                if (adapterClassDef == null &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Landroid/view/ViewGroup;" &&
                    m.parameterTypes[1].toString() == "I" &&
                    methodHasAllStrings(m, listOf("TAB_MSG_ITEM_MINI_CHAT_KEY", "TAB_MSG_ITEM_KEY")) == true
                ) {
                    adapterClassDef = classDef
                }

                if (themeControllerDirectClass == null) {
                    val isPublicStaticFinalIntZeroArg = AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                        AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                        m.returnType == "I" &&
                        m.parameterTypes.isEmpty() == true

                    if (isPublicStaticFinalIntZeroArg == true) {
                        if (methodHasAllStrings(m, listOf("SAVE_SETTING_THEME_SELECTED_POSITION")) == true) {
                            themeControllerDirectClass = classDef.type
                            themeControllerDirectMethod = m.name
                        } else if (classDarkModeMethod == null) {
                            classDarkModeMethod = m.name
                        }
                    }
                    if (classHasThemeKey == false &&
                        methodHasAllStrings(m, listOf("SAVE_SETTING_THEME_SELECTED_POSITION")) == true
                    ) {
                        classHasThemeKey = true
                    }
                }
            }

            if (themeControllerDirectClass == null &&
                themeControllerFallbackClass == null &&
                classHasThemeKey == true &&
                classDarkModeMethod != null &&
                AccessFlags.PUBLIC.isSet(classDef.accessFlags) == true &&
                AccessFlags.ABSTRACT.isSet(classDef.accessFlags) == true
            ) {
                themeControllerFallbackClass = classDef.type
                themeControllerFallbackMethod = classDarkModeMethod
            }
        }

        if (adapterClassDef == null) {
            error("InboxFilterChips adapter class not found")
        }
        injectSettingsMeta("inboxAdapterClass", descriptorToClassName(adapterClassDef!!.type))

        val adapterMutable = mutableClassDefBy(adapterClassDef!!)
        val listParamTypes = setOf("Ljava/util/List;", "Ljava/util/ArrayList;")
        var listHooks = 0
        for (m in adapterMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                listParamTypes.contains(m.parameterTypes[0].toString()) == true &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 3) {
                    error("Inbox adapter list method ${m.definingClass}->${m.name} has fewer than 3 locals")
                }
                val paramType = m.parameterTypes[0].toString()
                val castLine = if (paramType == "Ljava/util/ArrayList;") {
                    "check-cast v0, Ljava/util/ArrayList;\n"
                } else {
                    ""
                }
                m.addInstructions(
                    0,
                    """
                    const-string v0, "${m.name}"
                    move-object/from16 v1, p0
                    move-object/from16 v2, p1
                    invoke-static {v1, v2, v0}, $INBOX_FILTER_HELPER->onAdapterListUpdate(Ljava/lang/Object;Ljava/util/List;Ljava/lang/String;)Ljava/util/List;
                    move-result-object v0
                    if-eqz v0, :continue_inbox_list
                    ${castLine}move-object/from16 p1, v0
                    :continue_inbox_list
                    """.trimIndent(),
                )
                listHooks = listHooks + 1
            }
        }
        if (listHooks == 0) {
            error("InboxFilterChips no List update method on ${adapterClassDef!!.type}")
        }

        val recyclerMutable = mutableClassDefBy(RECYCLER_VIEW_TYPE)
        var setAdapterHooked = false
        for (m in recyclerMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.name == "setAdapter" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    "invoke-static/range {p0 .. p1}, $INBOX_FILTER_HELPER->onSetAdapterEnter(Ljava/lang/Object;Ljava/lang/Object;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $INBOX_FILTER_HELPER->onSetAdapterExit()V",
                )
                setAdapterHooked = true
            }
        }
        if (setAdapterHooked == false) {
            error("RecyclerView.setAdapter not found")
        }

        val themeClass = themeControllerDirectClass ?: themeControllerFallbackClass
        val themeMethod = themeControllerDirectMethod ?: themeControllerFallbackMethod
        if (themeClass != null && themeMethod != null) {
            injectSettingsMeta("themeControllerClass", descriptorToClassName(themeClass))
            injectSettingsMeta("themeControllerMethod", themeMethod)
        }

        var zaloActivityOpenView3Method: String? = null
        var curActivityType: String? = ZALO_ACTIVITY_TYPE
        for (hop in 0 until 6) {
            if (curActivityType == null || curActivityType == "Ljava/lang/Object;") {
                break
            }
            val clsDef = classDefByOrNull(curActivityType) ?: break
            for (m in clsDef.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/Class;" &&
                    m.parameterTypes[1].toString() == "Landroid/os/Bundle;" &&
                    m.parameterTypes[2].toString() == "I"
                ) {
                    zaloActivityOpenView3Method = m.name
                    break
                }
            }
            if (zaloActivityOpenView3Method != null) {
                break
            }
            curActivityType = clsDef.superclass
        }
        if (zaloActivityOpenView3Method != null) {
            injectSettingsMeta("zaloActivityOpenView3Method", zaloActivityOpenView3Method)
        }
    }
}
