package io.github.huutien113.patches.zalo.backup

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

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

private fun classHasAllStrings(classDef: ClassDef, required: List<String>): Boolean {
    for (req in required) {
        var found = false
        for (m in classDef.methods) {
            if (methodHasAllStrings(m, listOf(req)) == true) {
                found = true
                break
            }
        }
        if (found == false) {
            return false
        }
    }
    return true
}

@Suppress("unused")
val backupIntervalPatch = bytecodePatch(
    name = "Custom backup sync interval",
    description = "Allows customizing the message sync interval in hours.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("backup_interval")

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (classHasAllStrings(classDef, listOf(XML_PREF_LOG_STRING)) == true) {
                for (m in classDef.methods) {
                    if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                        m.returnType == "J" &&
                        m.parameterTypes.size == 3 &&
                        m.parameterTypes[0].toString() == "J" &&
                        m.parameterTypes[1].toString() == "Z" &&
                        m.parameterTypes[2].toString() == "Ljava/lang/String;"
                    ) {
                        targets.add(classDef to m)
                    }
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("BackupInterval target method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 5) {
                        error("BackupInterval method ${m.definingClass}->${m.name} has fewer than 5 local registers")
                    }
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        invoke-static/range {p3 .. p3}, $MEDIA_BACKUP_HELPER->overrideBackupInterval(Ljava/lang/String;)J
                        move-result-wide v0
                        const-wide/16 v2, 0x0
                        cmp-long v4, v0, v2
                        if-lez v4, :cont_backup_int
                        return-wide v0
                        """.trimIndent(),
                        ExternalLabel("cont_backup_int", firstInsn),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }
        if (hookedCount == 0) {
            error("BackupInterval mutable target method not found")
        }
    }
}
