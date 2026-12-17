package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val GROUP_CHAT_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/chat/GroupAndChatExtrasHelper;"

@Suppress("unused")
val ttlOverridePatch = bytecodePatch(
    name = "Override disappearing messages TTL",
    description = "Overrides disappearing message timer when enabled.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("ttl_override")

        val targetClasses = ArrayList<ClassDef>()
        classDefForEach { classDef ->
            var hasInit = false
            var hasTtlStrings = false
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("LAST_TIME_LOAD_TTL_CONFIG_")) == true
                ) {
                    hasInit = true
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "Ljava/lang/String;" &&
                    methodHasAllLiterals(m, listOf(86400000L, 3600000L, 60000L, 1000L)) == true
                ) {
                    hasTtlStrings = true
                }
            }
            if (hasInit == true && hasTtlStrings == true) {
                targetClasses.add(classDef)
            }
        }

        if (targetClasses.isEmpty() == true) {
            error("TTL config class not found")
        }

        var hookedCount = 0
        for (cls in targetClasses) {
            val mutCls = mutableClassDefBy(cls)
            for (m in mutCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "J" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 2) {
                        error("TTL target method ${m.definingClass}->${m.name} has fewer than 2 local registers")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "cont_ttl",
                        """
                        invoke-static {}, $GROUP_CHAT_HELPER_CLASS->shouldOverrideTtl()Z
                        move-result v0
                        if-eqz v0, :cont_ttl
                        invoke-static {}, $GROUP_CHAT_HELPER_CLASS->getOverrideTtlMs()J
                        move-result-wide v0
                        return-wide v0
                        """.trimIndent(),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }

        if (hookedCount == 0) {
            error("TTL getter target methods not found")
        }
    }
}
