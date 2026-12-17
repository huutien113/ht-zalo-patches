package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val LIQUID_GLASS_HELPER = "Lio/github/huutien113/extension/zalo/ui/LiquidGlassTabBarHelper;"
private const val MAIN_TAB_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/MainTabView;"
private const val TAB_MAIN_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/widget/CustomMainTab\$TabMainView;"

private fun isThemeControllerClass(classDef: ClassDef): Boolean {
    if (AccessFlags.PUBLIC.isSet(classDef.accessFlags) == false ||
        AccessFlags.ABSTRACT.isSet(classDef.accessFlags) == false
    ) {
        return false
    }
    var hasThemeString = false
    var hasFourArgMethod = false
    for (m in classDef.methods) {
        if (hasThemeString == false &&
            methodHasAllStrings(m, listOf("SAVE_SETTING_THEME_SELECTED_POSITION")) == true
        ) {
            hasThemeString = true
        }
        if (hasFourArgMethod == false &&
            AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
            AccessFlags.STATIC.isSet(m.accessFlags) == true &&
            AccessFlags.FINAL.isSet(m.accessFlags) == true &&
            m.returnType == "V" &&
            m.parameterTypes.size == 4 &&
            m.parameterTypes[0].toString() == "I" &&
            m.parameterTypes[1].toString() == "I" &&
            m.parameterTypes[2].toString() == "Ljava/util/ArrayList;" &&
            m.parameterTypes[3].toString() == "Z"
        ) {
            hasFourArgMethod = true
        }
    }
    if (hasThemeString == true && hasFourArgMethod == true) {
        return true
    }
    return false
}

@Suppress("unused")
val liquidGlassTabBarPatch = bytecodePatch(
    name = "Liquid glass tab bar",
    description = "Replaces the bottom tab bar with a floating translucent liquid glass bar.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("liquid_glass_tabbar")

        var themeControllerType: String? = null
        var isDarkMethodName: String? = null

        classDefForEach { classDef ->
            if (themeControllerType != null) {
                return@classDefForEach
            }
            if (isThemeControllerClass(classDef) == true) {
                for (m in classDef.methods) {
                    if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                        AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                        m.returnType == "I" &&
                        m.parameterTypes.isEmpty() == true
                    ) {
                        themeControllerType = classDef.type
                        isDarkMethodName = m.name
                        break
                    }
                }
            }
        }

        if (themeControllerType == null || isDarkMethodName == null) {
            error("LiquidGlassTabBar ThemeController isDark method not found")
        }

        val helperMutable = mutableClassDefBy(LIQUID_GLASS_HELPER)
        var stubPatched = false
        for (m in helperMutable.methods) {
            if (m.name == "getDarkModeInt" &&
                m.returnType == "I" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    """
                    invoke-static {}, $themeControllerType->$isDarkMethodName()I
                    move-result v0
                    return v0
                    """.trimIndent(),
                )
                stubPatched = true
                break
            }
        }
        if (stubPatched == false) {
            error("LiquidGlassTabBarHelper.getDarkModeInt() not found")
        }

        val mainTabMutable = mutableClassDefBy(MAIN_TAB_VIEW_TYPE)
        var exactOnCreateView: MutableMethod? = null
        var fallbackOnCreateView: MutableMethod? = null
        for (m in mainTabMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Landroid/view/View;" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "Landroid/view/LayoutInflater;" &&
                m.parameterTypes[1].toString() == "Landroid/view/ViewGroup;" &&
                m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                m.implementation != null
            ) {
                if (fallbackOnCreateView == null) {
                    fallbackOnCreateView = m
                }
                if (methodHasAllStrings(m, listOf("onCreateView")) == true) {
                    exactOnCreateView = m
                    break
                }
            }
        }
        val targetOnCreateView = exactOnCreateView ?: fallbackOnCreateView
            ?: error("MainTabView.onCreateView method not found")

        addBeforeAllObjectReturns(targetOnCreateView) { reg ->
            if (reg <= 15) {
                "invoke-static {v$reg}, $LIQUID_GLASS_HELPER->onMainTabViewCreated(Landroid/view/View;)V"
            } else {
                "invoke-static/range {v$reg .. v$reg}, $LIQUID_GLASS_HELPER->onMainTabViewCreated(Landroid/view/View;)V"
            }
        }

        val tabMainMutable = mutableClassDefBy(TAB_MAIN_VIEW_TYPE)
        var progessMethod: MutableMethod? = null
        var progressMethod: MutableMethod? = null
        var fallbackFloatMethod: MutableMethod? = null
        for (m in tabMainMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "F" &&
                m.implementation != null
            ) {
                if (m.name == "setProgess") {
                    progessMethod = m
                    break
                } else if (m.name == "setProgress") {
                    progressMethod = m
                } else if (fallbackFloatMethod == null) {
                    fallbackFloatMethod = m
                }
            }
        }
        val targetTabMethod = progessMethod ?: progressMethod ?: fallbackFloatMethod
            ?: error("CustomMainTab\$TabMainView progress method not found")

        targetTabMethod.addInstructions(
            0,
            "invoke-static/range {p0 .. p1}, $LIQUID_GLASS_HELPER->onTabProgressEnter(Landroid/view/View;F)V",
        )
        addBeforeAllVoidReturns(
            targetTabMethod,
            "invoke-static {}, $LIQUID_GLASS_HELPER->onTabProgressExit()V",
        )
    }
}
