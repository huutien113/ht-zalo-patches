package io.github.huutien113.patches.zalo.unlock

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.methodInvokesName
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName

@Suppress("unused")
val unlockZCloudPatch = bytecodePatch(
    name = "Unlock ZCloud",
    description = "Unlocks ZCloud subscription features and unlimited validity.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        var smlZCloudClass: ClassDef? = null
        classDefForEach { classDef ->
            if (smlZCloudClass != null) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("ZALO_CLOUD_SUBSCRIPTION_PLAN_")) == true
                ) {
                    smlZCloudClass = classDef
                    return@classDefForEach
                }
            }
        }

        val targetClass = smlZCloudClass ?: error("UnlockZCloud subscription class not found")
        val mutCls = mutableClassDefBy(targetClass)

        var planCount = 0
        var timeIntCount = 0
        var timeLongCount = 0
        var checkValidVoidCount = 0
        var workingBoolCount = 0
        var checkValidObjCount = 0

        for (m in mutCls.methods) {
            if (m.implementation == null) {
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "I" &&
                m.parameterTypes.isEmpty() == true &&
                methodHasAllStrings(m, listOf("ZALO_CLOUD_SUBSCRIPTION_PLAN_")) == true
            ) {
                if (methodLocalCount(m) < 1) {
                    error("UnlockZCloud plan method has fewer than 1 local register")
                }
                m.addInstructions(
                    0,
                    """
                    const/4 v0, 0x0
                    return v0
                    """.trimIndent(),
                )
                planCount = planCount + 1
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "I" &&
                m.parameterTypes.isEmpty() == true &&
                (methodHasAllLiterals(m, listOf(86400000L)) == true ||
                    (methodUsesFieldName(m, "MILLISECONDS") == true && methodInvokesName(m, "toDays") == true))
            ) {
                if (methodLocalCount(m) < 1) {
                    error("UnlockZCloud time int method has fewer than 1 local register")
                }
                m.addInstructions(
                    0,
                    """
                    const v0, 0x7fffffff
                    return v0
                    """.trimIndent(),
                )
                timeIntCount = timeIntCount + 1
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "J" &&
                m.parameterTypes.size == 1 &&
                (methodHasAllLiterals(m, listOf(86400000L, 2592000000L)) == true ||
                    (methodUsesFieldName(m, "MILLISECONDS") == true &&
                        methodUsesFieldName(m, "DAYS") == true &&
                        methodInvokesName(m, "toDays") == true))
            ) {
                if (methodLocalCount(m) < 2) {
                    error("UnlockZCloud time long method has fewer than 2 local registers")
                }
                m.addInstructions(
                    0,
                    """
                    const-wide v0, 0x7fffffffffffffffL
                    return-wide v0
                    """.trimIndent(),
                )
                timeLongCount = timeLongCount + 1
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "I" &&
                methodHasAllStrings(m, listOf("ZALO_CLOUD_SUBSCRIPTION_PLAN_")) == true
            ) {
                m.addInstructions(0, "return-void")
                checkValidVoidCount = checkValidVoidCount + 1
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Z" &&
                m.parameterTypes.isEmpty() == true
            ) {
                if (methodLocalCount(m) < 1) {
                    error("UnlockZCloud working bool method has fewer than 1 local register")
                }
                m.addInstructions(
                    0,
                    """
                    const/4 v0, 0x1
                    return v0
                    """.trimIndent(),
                )
                workingBoolCount = workingBoolCount + 1
                continue
            }

            if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "Ljava/lang/Object;" &&
                m.parameterTypes.size == 1 &&
                methodHasContainsString(m, "createFamily") == false
            ) {
                if (methodLocalCount(m) < 1) {
                    error("UnlockZCloud check valid object method has fewer than 1 local register")
                }
                m.addInstructions(
                    0,
                    """
                    sget-object v0, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
                    return-object v0
                    """.trimIndent(),
                )
                checkValidObjCount = checkValidObjCount + 1
            }
        }

        if (planCount == 0 || timeIntCount == 0 || timeLongCount == 0 || checkValidVoidCount == 0 || workingBoolCount == 0 || checkValidObjCount == 0) {
            error("UnlockZCloud missing targets: plan=$planCount timeInt=$timeIntCount timeLong=$timeLongCount checkVoid=$checkValidVoidCount bool=$workingBoolCount checkObj=$checkValidObjCount")
        }
    }
}
