package io.github.huutien113.patches.zalo.ads

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings

internal const val ADS_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ads/AdsTrackingHelper;"

internal fun methodMatchesSignature(candidate: Method, target: Method): Boolean {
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

internal val serviceMapFilterPatch = bytecodePatch {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf("/group/ads", "/zpads/inboxnative/getads", "/api/qos/uploadcalllog"),
                    ) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("ServiceMap path method not found")
        }
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    addBeforeAllObjectReturns(m) { reg ->
                        if (reg > 255) {
                            error("Return register $reg exceeds 255 in ${m.definingClass}->${m.name}")
                        }
                        """
                        invoke-static/range {v$reg .. v$reg}, $ADS_HELPER_CLASS->filterServiceMapPath(Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v$reg
                        """.trimIndent()
                    }
                }
            }
        }
    }
}
