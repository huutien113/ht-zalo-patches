package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.peerJniHookPatch
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val videoCallVolumePatch = bytecodePatch(
    name = "Fix video call speaker volume",
    description = "Forces video calls to keep speaker audio output.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, peerJniHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("video_call_volume")

        var routerClassDef: ClassDef? = null
        var routeMethodName: String? = null
        var routeEnumType: String? = null
        var companionFieldName: String? = null
        var companionGetterName: String? = null

        var nativeStateClass: String? = null
        var nativeStateMethod: String? = null
        var nativeStateParamCount = -1

        classDefForEach { classDef ->
            if (routerClassDef == null) {
                for (m in classDef.methods) {
                    if (methodHasContainsString(m, "CallAudioManagerRouter") == true &&
                        methodHasContainsString(m, "requestAudioFocus result ") == true
                    ) {
                        routerClassDef = classDef
                        break
                    }
                }
            }

            if (nativeStateClass == null) {
                for (m in classDef.methods) {
                    if (m.name == "nativeChangedStateApplication" &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true
                    ) {
                        nativeStateClass = classDef.type
                        nativeStateMethod = m.name
                        nativeStateParamCount = m.parameterTypes.size
                        break
                    }
                }
            }
        }

        val resolvedRouter = routerClassDef ?: error("CallAudioManagerRouter class not found")

        for (m in resolvedRouter.methods) {
            if (m.returnType == "V" && m.parameterTypes.size == 1) {
                val p0Type = m.parameterTypes[0].toString()
                val p0Def = classDefByOrNull(p0Type)
                if (p0Def != null && p0Def.superclass == "Ljava/lang/Enum;") {
                    routeMethodName = m.name
                    routeEnumType = p0Type
                    break
                }
            }
        }
        val resolvedRouteMethod = routeMethodName ?: error("CallAudioManagerRouter routeTo method not found")
        val resolvedRouteEnum = routeEnumType ?: error("CallAudioManagerRouter routeEnum not found")

        for (f in resolvedRouter.fields) {
            if (f.name == "Companion") {
                val companionDef = classDefByOrNull(f.type) ?: continue
                for (cm in companionDef.methods) {
                    if (cm.parameterTypes.isEmpty() == true && cm.returnType == resolvedRouter.type) {
                        companionFieldName = f.name
                        companionGetterName = cm.name
                        break
                    }
                }
            }
            if (companionGetterName != null) {
                break
            }
        }
        val resolvedCompanionField = companionFieldName ?: error("CallAudioManagerRouter Companion field not found")
        val resolvedCompanionGetter = companionGetterName ?: error("CallAudioManagerRouter Companion getter not found")

        injectSettingsMeta("vcvRouterClass", descriptorToClassName(resolvedRouter.type))
        injectSettingsMeta("vcvRouteMethod", resolvedRouteMethod)
        injectSettingsMeta("vcvRouteEnum", descriptorToClassName(resolvedRouteEnum))
        injectSettingsMeta("vcvCompanionField", resolvedCompanionField)
        injectSettingsMeta("vcvCompanionGetter", resolvedCompanionGetter)
        if (nativeStateClass != null && nativeStateMethod != null && nativeStateParamCount >= 0) {
            injectSettingsMeta("vcvNativeStateClass", descriptorToClassName(nativeStateClass))
            injectSettingsMeta("vcvNativeStateMethod", nativeStateMethod)
            injectSettingsMeta("vcvNativeStateParamCount", nativeStateParamCount.toString())
        }
    }
}
