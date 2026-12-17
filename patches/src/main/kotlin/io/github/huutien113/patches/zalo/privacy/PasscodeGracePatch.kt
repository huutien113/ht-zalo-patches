package io.github.huutien113.patches.zalo.privacy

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
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val GROUP_CHAT_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/chat/GroupAndChatExtrasHelper;"

@Suppress("unused")
val passcodeGracePatch = bytecodePatch(
    name = "Extend passcode grace period",
    description = "Extends the delay before Zalo asks for passcode again.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("passcode_grace")

        val targets = ArrayList<Pair<ClassDef, String>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    methodHasAllStrings(m, listOf("get XML preference -> force to db, need clean code: %s")) == true
                ) {
                    targets.add(classDef to m.name)
                }
            }
        }

        if (targets.isEmpty() == true) {
            error("PasscodeGrace int pref target method not found")
        }

        var hookedCount = 0
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (m.name == pair.second &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                    m.parameterTypes[2].toString() == "Z" &&
                    m.implementation != null
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("PasscodeGrace int pref method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "continue_passcode_grace",
                        """
                        invoke-static/range {p1 .. p1}, $GROUP_CHAT_HELPER_CLASS->overridePasscodeGracePref(Ljava/lang/String;)I
                        move-result v0
                        if-ltz v0, :continue_passcode_grace
                        return v0
                        """.trimIndent(),
                    )
                    hookedCount = hookedCount + 1
                }
            }
        }

        if (hookedCount == 0) {
            error("PasscodeGrace int pref hook failed")
        }
    }
}
