package io.github.huutien113.patches.zalo.profile

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val MEDIA_BACKUP_HELPER = "Lio/github/huutien113/extension/zalo/media/MediaBackupHelper;"
private const val XML_PREF_LOG_STRING = "get XML preference -> force to db, need clean code: %s"

private fun methodMatchesSignature(candidate: Method, target: Method): Boolean {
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

@Suppress("unused")
val restoreProfileMusicPatch = bytecodePatch(
    name = "Restore profile music",
    description = "Restores Zing MP3 profile music selection instead of ZStyle.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Z" &&
                    m.parameterTypes.size == 4 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[1].toString() == "Z" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    m.parameterTypes[3].toString() == "Z" &&
                    methodHasAllStrings(m, listOf(XML_PREF_LOG_STRING)) == true
                ) {
                    targets.add(classDef to m)
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("RestoreProfileMusic target method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("RestoreProfileMusic method ${m.definingClass}->${m.name} has no local register")
                    }
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        invoke-static/range {p0 .. p0}, $MEDIA_BACKUP_HELPER->overrideProfileMusicPref(Ljava/lang/String;)I
                        move-result v0
                        if-ltz v0, :cont_profile_music
                        return v0
                        """.trimIndent(),
                        ExternalLabel("cont_profile_music", firstInsn),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }
        if (hookedCount == 0) {
            error("RestoreProfileMusic mutable target method not found")
        }
    }
}
