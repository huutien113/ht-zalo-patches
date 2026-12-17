package io.github.huutien113.patches.zalo.backup

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount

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

private fun methodInvokesAny(method: Method, targetKeys: Set<String>): Boolean {
    val impl = method.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true) {
            val key = "${ref.definingClass}->${ref.name}"
            if (targetKeys.contains(key) == true) {
                return true
            }
        }
    }
    return false
}

private fun methodInvokesClassBoolNoArg(method: Method, definingClass: String): Boolean {
    val impl = method.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true &&
            ref.definingClass == definingClass &&
            ref.returnType == "Z" &&
            ref.parameterTypes.isEmpty() == true
        ) {
            return true
        }
    }
    return false
}

@Suppress("unused")
val restoreGoogleDriveBackupPatch = bytecodePatch(
    name = "Restore Google Drive backup",
    description = "Restores Google Drive message/media backup options and removes Drive media age limits.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val oldGDriveTargets = ArrayList<Pair<ClassDef, Method>>()
        val zCloudClasses = ArrayList<ClassDef>()
        val planGetters = HashSet<String>()
        val ageLimitTargets = ArrayList<Pair<ClassDef, Method>>()
        val driveMediaDirectTargets = ArrayList<Pair<ClassDef, Method>>()
        val xmlPrefSetTargets = ArrayList<Pair<ClassDef, Method>>()

        val smlBackupManagerStrings = listOf(
            "AUTO_BACKUP_PENDING_TIME",
            "SMLBackupManager",
            "BACKUP_RESTORE_SKIP_REASON_",
            "Auto-backup setting: ",
            "Wifi-only mode: ",
            "Backup Info: ",
            "Last restore TS: ",
        )
        val smlZCloudStrings = listOf(
            "?e2esession=",
            "&version=",
            "SMLZCloud",
            " failed. Retrying in ",
        )

        classDefForEach { classDef ->
            if (AccessFlags.PUBLIC.isSet(classDef.accessFlags) == true &&
                AccessFlags.FINAL.isSet(classDef.accessFlags) == true &&
                classHasAllStrings(classDef, smlBackupManagerStrings) == true
            ) {
                for (m in classDef.methods) {
                    if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                        m.returnType == "Z" &&
                        m.parameterTypes.isEmpty() == true &&
                        methodHasAllLiterals(m, listOf(2L, 3L)) == true
                    ) {
                        oldGDriveTargets.add(classDef to m)
                    }
                }
            }

            if (AccessFlags.PUBLIC.isSet(classDef.accessFlags) == true &&
                AccessFlags.ABSTRACT.isSet(classDef.accessFlags) == true &&
                classHasAllStrings(classDef, smlZCloudStrings) == true
            ) {
                zCloudClasses.add(classDef)
            }

            val isXmlPrefClass = classHasAllStrings(classDef, listOf(XML_PREF_LOG_STRING))
            for (m in classDef.methods) {
                if (m.implementation == null) {
                    continue
                }
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("ZALO_CLOUD_SUBSCRIPTION_PLAN_")) == true
                ) {
                    planGetters.add("${classDef.type}->${m.name}")
                }

                val ret = m.returnType
                if ((ret == "I" || ret == "J" || ret == "Ljava/lang/Integer;" || ret == "Ljava/lang/Long;") &&
                    methodHasAllStrings(m, listOf("BACKUP_MEDIA_LIMIT_TIME_DAY")) == true
                ) {
                    ageLimitTargets.add(classDef to m)
                }

                val params = m.parameterTypes
                if (params.size == 3 &&
                    params[0].toString() == "Ljava/lang/String;" &&
                    params[1].toString() == "Z" &&
                    params[2].toString() == "Z"
                ) {
                    if (methodHasAllStrings(m, listOf("ENABLE_BACKUP_MEDIA")) == true) {
                        driveMediaDirectTargets.add(classDef to m)
                    } else if (isXmlPrefClass == true &&
                        AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                        m.returnType == "V"
                    ) {
                        xmlPrefSetTargets.add(classDef to m)
                    }
                }
            }
        }

        if (oldGDriveTargets.isEmpty() == true) {
            error("RestoreGoogleDriveBackup SMLBackupManager target not found")
        }
        for (pair in oldGDriveTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("SMLBackupManager ShowGDriveBackup has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }

        val newGDriveTargets = ArrayList<Pair<ClassDef, Method>>()
        for (zCloudCls in zCloudClasses) {
            val hop1Methods = HashSet<String>()
            for (m in zCloudCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "Z" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodInvokesAny(m, planGetters) == true &&
                    methodInvokesClassBoolNoArg(m, zCloudCls.type) == true
                ) {
                    hop1Methods.add("${zCloudCls.type}->${m.name}")
                }
            }
            for (m in zCloudCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "Z" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodInvokesAny(m, hop1Methods) == true
                ) {
                    newGDriveTargets.add(zCloudCls to m)
                }
            }
        }
        if (newGDriveTargets.isEmpty() == true) {
            error("RestoreGoogleDriveBackup SMLZCloud target not found")
        }
        for (pair in newGDriveTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("SMLZCloud ShowGDriveBackup has no local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x1
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }

        if (ageLimitTargets.isEmpty() == true) {
            error("RestoreGoogleDriveBackup BackupAgeLimit target not found")
        }
        for (pair in ageLimitTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    val ret = m.returnType
                    if (ret == "I") {
                        if (methodLocalCount(m) < 1) {
                            error("BackupAgeLimit int method has no local register")
                        }
                        m.addInstructions(
                            0,
                            """
                            const/4 v0, 0x0
                            return v0
                            """.trimIndent(),
                        )
                    } else if (ret == "J") {
                        if (methodLocalCount(m) < 2) {
                            error("BackupAgeLimit long method has fewer than 2 local registers")
                        }
                        m.addInstructions(
                            0,
                            """
                            const-wide/16 v0, 0x0
                            return-wide v0
                            """.trimIndent(),
                        )
                    } else if (ret == "Ljava/lang/Integer;") {
                        if (methodLocalCount(m) < 1) {
                            error("BackupAgeLimit Integer method has no local register")
                        }
                        m.addInstructions(
                            0,
                            """
                            const/4 v0, 0x0
                            invoke-static {v0}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                            move-result-object v0
                            return-object v0
                            """.trimIndent(),
                        )
                    } else if (ret == "Ljava/lang/Long;") {
                        if (methodLocalCount(m) < 2) {
                            error("BackupAgeLimit Long method has fewer than 2 local registers")
                        }
                        m.addInstructions(
                            0,
                            """
                            const-wide/16 v0, 0x0
                            invoke-static {v0, v1}, Ljava/lang/Long;->valueOf(J)Ljava/lang/Long;
                            move-result-object v0
                            return-object v0
                            """.trimIndent(),
                        )
                    }
                }
            }
        }

        var driveMediaHooked = 0
        for (pair in driveMediaDirectTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("DriveMediaBackup direct method has no local register")
                    }
                    val pBoolReg = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) 1 else 2
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x1
                        move/from16 p$pBoolReg, v0
                        """.trimIndent(),
                    )
                    driveMediaHooked = driveMediaHooked + 1
                }
            }
        }

        for (pair in xmlPrefSetTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 2) {
                        error("DriveMediaBackup XML pref setter has fewer than 2 local registers")
                    }
                    val firstInsn = m.implementation!!.instructions.first()
                    m.addInstructionsWithLabels(
                        0,
                        """
                        const-string v0, "ENABLE_BACKUP_MEDIA"
                        move-object/from16 v1, p0
                        invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :cont_drive_media_set
                        const/4 v0, 0x1
                        move/from16 p1, v0
                        """.trimIndent(),
                        ExternalLabel("cont_drive_media_set", firstInsn),
                    )
                    driveMediaHooked = driveMediaHooked + 1
                }
            }
        }

        if (driveMediaHooked == 0) {
            error("RestoreGoogleDriveBackup DriveMediaBackup target not found")
        }
    }
}
