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
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

@Suppress("unused")
val disableTrackingPatch = bytecodePatch(
    name = "Disable tracking & logging",
    description = "Disables Firebase transport logging, Zalo QoS endpoints, and tracking uploads.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, serviceMapFilterPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("disable_tracking")

        val firebaseTargets = ArrayList<Pair<ClassDef, Method>>()
        val trackingServiceTargets = ArrayList<Pair<ClassDef, Method>>()
        val trackingV3Targets = ArrayList<Pair<ClassDef, Method>>()
        val trackingUploadTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                val params = m.parameterTypes
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 2 &&
                    methodHasAllStrings(
                        m,
                        listOf("Null status", "Uploader", "GDT_CLIENT_METRICS", "CctTransportBackend"),
                    ) == true
                ) {
                    firebaseTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/lang/String;" &&
                    params.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf("service_map", "type=?", "last_used ASC", "http://", "_id=?"),
                    ) == true
                ) {
                    trackingServiceTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.name == "run" &&
                    m.returnType == "V" &&
                    params.isEmpty() == true &&
                    methodHasAllStrings(
                        m,
                        listOf("MIME-version", "multipart/form-data; boundary=ZiNgMeEmAiL", "error_message"),
                    ) == true
                ) {
                    trackingV3Targets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 4 &&
                    params[0].toString() == "I" &&
                    params[1].toString() == "[B" &&
                    params[2].toString() == "I" &&
                    methodHasAllStrings(
                        m,
                        listOf("/tracking", "STR_URL_UPLOAD_ZALO_TRACKING_BY_TYPE_%d"),
                    ) == true
                ) {
                    trackingUploadTargets.add(classDef to m)
                }
            }
        }

        if (firebaseTargets.isEmpty() == true) {
            error("DisableTracking Firebase logging method not found")
        }
        if (trackingServiceTargets.isEmpty() == true) {
            error("DisableTracking service_map method not found")
        }
        if (trackingV3Targets.isEmpty() == true) {
            error("DisableTracking tracking-v3 runnable method not found")
        }
        if (trackingUploadTargets.isEmpty() == true) {
            error("DisableTracking tracking upload method not found")
        }

        for (pair in firebaseTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(0, "return-void")
                }
            }
        }

        for (pair in trackingServiceTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("Tracking service_map method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p0 .. p0}, $ADS_HELPER_CLASS->shouldBlockTrackingServiceEnum(Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_tracking_service
                        const-string v0, ""
                        return-object v0
                        :continue_tracking_service
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in trackingV3Targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("Tracking v3 runnable method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p0 .. p0}, $ADS_HELPER_CLASS->isTrackingV3Runnable(Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_tracking_v3
                        return-void
                        :continue_tracking_v3
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in trackingUploadTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(0, "return-void")
                }
            }
        }
    }
}
