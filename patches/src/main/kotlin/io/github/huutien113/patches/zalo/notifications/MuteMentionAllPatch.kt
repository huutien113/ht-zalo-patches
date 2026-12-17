package io.github.huutien113.patches.zalo.notifications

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
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val NOTIFICATION_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/notifications/NotificationHelper;"

@Suppress("unused")
val muteMentionAllPatch = bytecodePatch(
    name = "Mute @All in muted groups",
    description = "Blocks @All notifications in muted group chats.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("mute_mention_all")

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (m.returnType == "Z" &&
                    m.parameterTypes.size == 2 &&
                    methodHasAllStrings(m, listOf("canEnterNotificationFlow skip by empty uid: ")) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }

        if (targets.isEmpty() == true) {
            error("MuteMentionAll notification gate method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second.name &&
                    m.returnType == "Z" &&
                    m.parameterTypes == pair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 2) {
                        error("MuteMentionAll method ${m.definingClass}->${m.name} has fewer than 2 local registers")
                    }
                    val p0IsStatic = AccessFlags.STATIC.isSet(m.accessFlags)
                    var regIndex = if (p0IsStatic == true) 0 else 1
                    val arg0Reg = "p$regIndex"
                    val t0 = m.parameterTypes[0].toString()
                    regIndex = regIndex + if (t0 == "J" || t0 == "D") 2 else 1
                    val arg1Reg = "p$regIndex"

                    m.addInstructions(
                        0,
                        """
                        move-object/from16 v0, $arg0Reg
                        move-object/from16 v1, $arg1Reg
                        invoke-static {v0, v1}, $NOTIFICATION_HELPER_CLASS->shouldBlockMentionAll(Ljava/lang/Object;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_mute_mention_all
                        const/4 v0, 0x0
                        return v0
                        :continue_mute_mention_all
                        """.trimIndent(),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }

        if (hookedCount == 0) {
            error("MuteMentionAll failed to hook any method")
        }
    }
}
