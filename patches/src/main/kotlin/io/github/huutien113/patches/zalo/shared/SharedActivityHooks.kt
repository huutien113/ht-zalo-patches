package io.github.huutien113.patches.zalo.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch

private const val ACTIVITY_RESULT_BRIDGE = "Lio/github/huutien113/extension/zalo/settings/ActivityResultBridge;"
private const val MAIN_APPLICATION_TYPE = "Lcom/zing/zalo/MainApplication;"
private const val ZALO_ACTIVITY_TYPE = "Lcom/zing/zalo/activity/ZaloActivity;"

val activityResultHookPatch = bytecodePatch(
    description = "Hooks MainApplication.onCreate and ZaloActivity activity/permission result dispatchers.",
) {
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val mainAppMutable = mutableClassDefBy(MAIN_APPLICATION_TYPE)
        var appOnCreateHooked = false
        for (m in mainAppMutable.methods) {
            if (m.name == "onCreate" &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstruction(
                    0,
                    "invoke-static/range {p0 .. p0}, $ACTIVITY_RESULT_BRIDGE->installLifecycle(Ljava/lang/Object;)V",
                )
                appOnCreateHooked = true
                break
            }
        }
        if (appOnCreateHooked == false) {
            error("MainApplication.onCreate()V not found")
        }

        val activityMutable = mutableClassDefBy(ZALO_ACTIVITY_TYPE)
        var activityResultHooked = false
        var permResultHooked = false

        for (m in activityMutable.methods) {
            if (m.implementation == null) {
                continue
            }
            if (m.name == "onActivityResult" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "I" &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "Landroid/content/Intent;"
            ) {
                if (methodLocalCount(m) >= 1) {
                    addEntryWithContinueLabel(
                        m,
                        "cont_activity_result",
                        """
                        invoke-static/range {p0 .. p3}, $ACTIVITY_RESULT_BRIDGE->dispatchActivityResult(Landroid/app/Activity;IILandroid/content/Intent;)Z
                        move-result v0
                        if-eqz v0, :cont_activity_result
                        return-void
                        """.trimIndent(),
                    )
                } else {
                    m.addInstruction(
                        0,
                        "invoke-static/range {p0 .. p3}, $ACTIVITY_RESULT_BRIDGE->dispatchActivityResultVoid(Landroid/app/Activity;IILandroid/content/Intent;)V",
                    )
                }
                activityResultHooked = true
            } else if (m.name == "onRequestPermissionsResult" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "I" &&
                m.parameterTypes[1].toString() == "[Ljava/lang/String;" &&
                m.parameterTypes[2].toString() == "[I"
            ) {
                if (methodLocalCount(m) >= 1) {
                    addEntryWithContinueLabel(
                        m,
                        "cont_perm_result",
                        """
                        invoke-static/range {p0 .. p3}, $ACTIVITY_RESULT_BRIDGE->dispatchPermissionResult(Landroid/app/Activity;I[Ljava/lang/String;[I)Z
                        move-result v0
                        if-eqz v0, :cont_perm_result
                        return-void
                        """.trimIndent(),
                    )
                } else {
                    m.addInstruction(
                        0,
                        "invoke-static/range {p0 .. p3}, $ACTIVITY_RESULT_BRIDGE->dispatchPermissionResultVoid(Landroid/app/Activity;I[Ljava/lang/String;[I)V",
                    )
                }
                permResultHooked = true
            }
        }

        if (activityResultHooked == false) {
            error("ZaloActivity.onActivityResult(int, int, Intent)V not found")
        }
        if (permResultHooked == false) {
            error("ZaloActivity.onRequestPermissionsResult(int, String[], int[])V not found")
        }
    }
}
