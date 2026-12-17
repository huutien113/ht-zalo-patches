package io.github.huutien113.patches.zalo.privacy

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"
private const val ZALO_WEB_VIEW_TYPE = "Lcom/zing/zalo/ui/zviews/ZaloWebView;"

@Suppress("unused")
val openLinksExternallyPatch = bytecodePatch(
    name = "Open links externally",
    description = "Adds a setting toggle to open external web links in your default browser instead of Zalo WebView.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("open_links_externally")

        val webViewMutable = mutableClassDefBy(ZALO_WEB_VIEW_TYPE)
        var redirectHooked = 0
        for (m in webViewMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "Landroid/net/Uri;" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/net/Uri;"
            ) {
                val impl = m.implementation
                    ?: error("ZaloWebView redirect method ${m.name} has no implementation")
                if (methodLocalCount(m) < 1) {
                    error("ZaloWebView redirect method ${m.name} has no local register")
                }
                val p0Idx = impl.registerCount - 1
                if (p0Idx > 255) {
                    error("ZaloWebView redirect p0 register index exceeds 255: $p0Idx")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_webview_redirect",
                    """
                    invoke-static {}, $CHAT_TWEAKS_HELPER->isOpenLinksExternallyEnabled()Z
                    move-result v0
                    if-eqz v0, :cont_webview_redirect
                    return-object p0
                    """.trimIndent(),
                )
                redirectHooked = redirectHooked + 1
            }
        }
        if (redirectHooked == 0) {
            error("ZaloWebView static Uri(Uri) method not found")
        }

        val dispatchTargets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (classDef.type == ZALO_WEB_VIEW_TYPE ||
                classDef.type.startsWith("Lio/github/huutien113/extension/") == true
            ) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 6
                ) {
                    val params = m.parameterTypes
                    val p0Type = params[0].toString()
                    if ((p0Type.startsWith("L") == true || p0Type.startsWith("[") == true) &&
                        params[1].toString() == "Ljava/lang/String;" &&
                        params[2].toString() == "Landroid/os/Bundle;" &&
                        params[3].toString() == "Z" &&
                        params[4].toString() == "I"
                    ) {
                        dispatchTargets.add(classDef to m)
                    }
                }
            }
        }
        if (dispatchTargets.isEmpty() == true) {
            error("OpenLinksExternally dispatch method not found")
        }

        var dispatchHooked = 0
        for (pair in dispatchTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 6 &&
                    m.parameterTypes[0].toString() == pair.second.parameterTypes[0].toString() &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Landroid/os/Bundle;" &&
                    m.parameterTypes[3].toString() == "Z" &&
                    m.parameterTypes[4].toString() == "I" &&
                    m.parameterTypes[5].toString() == pair.second.parameterTypes[5].toString()
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("OpenLinksExternally dispatch method ${m.definingClass}->${m.name} has no local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "cont_open_external",
                        """
                        invoke-static/range {p0 .. p2}, $CHAT_TWEAKS_HELPER->tryOpenExternalLink(Ljava/lang/Object;Ljava/lang/String;Landroid/os/Bundle;)Z
                        move-result v0
                        if-eqz v0, :cont_open_external
                        return-void
                        """.trimIndent(),
                    )
                    dispatchHooked = dispatchHooked + 1
                }
            }
        }
        if (dispatchHooked == 0) {
            error("OpenLinksExternally mutable dispatch method not found")
        }
    }
}
