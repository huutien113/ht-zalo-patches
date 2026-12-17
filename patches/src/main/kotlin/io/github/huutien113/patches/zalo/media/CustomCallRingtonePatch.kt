package io.github.huutien113.patches.zalo.media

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
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CUSTOM_RINGTONE_HELPER = "Lio/github/huutien113/extension/zalo/media/CustomRingtoneHelper;"

private fun methodSignatureMatches(a: Method, b: Method): Boolean {
    if (a.name != b.name || a.returnType != b.returnType) {
        return false
    }
    val pa = a.parameterTypes
    val pb = b.parameterTypes
    if (pa.size != pb.size) {
        return false
    }
    for (i in 0 until pa.size) {
        if (pa[i].toString() != pb[i].toString()) {
            return false
        }
    }
    return true
}

@Suppress("unused")
val customCallRingtonePatch = bytecodePatch(
    name = "Custom call ringtone",
    description = "Replaces incoming call ringtone with saved or trimmed custom audio files.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, activityResultHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("custom_call_ringtone")

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (classDef.type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.implementation != null &&
                    methodHasAllStrings(m, listOf("audio", "vibrate_when_ringing")) == true &&
                    methodInvokes(m, "Landroid/media/AudioManager;", "getRingerMode") == true &&
                    methodInvokes(m, "Landroid/content/Context;", "getSystemService") == true &&
                    methodHasAllLiterals(m, listOf(33L)) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("CustomCallRingtone target method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodSignatureMatches(m, pair.second) == true && m.implementation != null) {
                    val p1Reg = m.implementation!!.registerCount - 1
                    if (p1Reg > 255) {
                        error("CustomCallRingtone parameter register p1 exceeds 255 in ${m.definingClass}->${m.name}")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p1 .. p1}, $CUSTOM_RINGTONE_HELPER->resolveRingtoneUri(Ljava/lang/String;)Ljava/lang/String;
                        move-result-object p1
                        """.trimIndent(),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }
        if (hookedCount == 0) {
            error("CustomCallRingtone hooked 0 methods")
        }
    }
}
