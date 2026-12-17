package io.github.huutien113.patches.zalo.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val TIMELINE_VIEW_TYPE = "Lcom/zing/zalo/social/presentation/timeline/view/TimelineView;"
private const val MESSAGES_VIEW_TYPE = "Lcom/zing/zalo/ui/maintab/msg/MessagesView;"

@Suppress("unused")
val hideAdsPatch = bytecodePatch(
    name = "Hide chat & timeline ads",
    description = "Hides chat list ads, ZCloud banner, and timeline ZInstant ads.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, serviceMapFilterPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_ads")

        val inflateTargets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.parameterTypes.size == 2 &&
                    m.parameterTypes[0].toString() == "Landroid/view/ViewGroup;" &&
                    m.parameterTypes[1].toString() == "I" &&
                    methodHasAllStrings(m, listOf("TAB_MSG_ITEM_MINI_CHAT_KEY", "TAB_MSG_ITEM_KEY")) == true &&
                    methodUsesFieldName(m, "warning_low_storage_banner") == true &&
                    methodUsesFieldName(m, "latest_mention_description_footer") == true
                ) {
                    inflateTargets.add(classDef to m)
                }
            }
        }
        if (inflateTargets.isEmpty() == true) {
            error("HideAds InflateModule method not found")
        }
        for (pair in inflateTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p2 .. p2}, $ADS_HELPER_CLASS->onInflateModuleEnter(I)V",
                    )
                    addBeforeAllObjectReturns(m) { reg ->
                        "invoke-static/range {v$reg .. v$reg}, $ADS_HELPER_CLASS->onInflateModuleExit(Ljava/lang/Object;)V"
                    }
                }
            }
        }

        val timelineMutable = mutableClassDefBy(TIMELINE_VIEW_TYPE)
        var timelineHooked = false
        for (m in timelineMutable.methods) {
            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[1].toString() == "Landroid/view/View;"
            ) {
                val pView = if (m.parameterTypes[0].toString() == "J" || m.parameterTypes[0].toString() == "D") {
                    "p3"
                } else {
                    "p2"
                }
                m.addInstructions(
                    0,
                    "invoke-static/range {$pView .. $pView}, $ADS_HELPER_CLASS->onTimelineBindEnter(Landroid/view/View;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $ADS_HELPER_CLASS->onTimelineBindExit()V",
                )
                timelineHooked = true
            }
        }
        if (timelineHooked == false) {
            error("HideAds TimelineView bind method not found")
        }

        val messagesMutable = mutableClassDefBy(MESSAGES_VIEW_TYPE)
        var bannerHooked = false
        for (m in messagesMutable.methods) {
            if (m.returnType == "Landroid/view/View;" &&
                methodUsesFieldName(m, "fixed_banner_container") == true
            ) {
                addBeforeAllObjectReturns(m) { reg ->
                    "invoke-static/range {v$reg .. v$reg}, $ADS_HELPER_CLASS->hideZcloudBanner(Landroid/view/View;)V"
                }
                bannerHooked = true
            }
        }
        if (bannerHooked == false) {
            error("ZCloudBanner MessagesView method not found")
        }
    }
}
