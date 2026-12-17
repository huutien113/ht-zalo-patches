package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodInvokesName

private const val NATIVE_SOCKET_TYPE = "Lcom/zing/zalocore/connection/socket/NativeSocket;"

@Suppress("unused")
val disableDohPatch = bytecodePatch(
    name = "Disable DoH",
    description = "Prevents Zalo from enabling DNS-over-HTTPS in NativeSocket.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val mutCls = mutableClassDefBy(NATIVE_SOCKET_TYPE)
        var hookedCount = 0
        for (m in mutCls.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.implementation != null &&
                methodInvokesName(m, "nativeSetDohUrl") == true
            ) {
                m.addInstructions(0, "return-void")
                hookedCount = hookedCount + 1
            }
        }
        if (hookedCount == 0) {
            error("DisableDoh target method invoking nativeSetDohUrl not found")
        }
    }
}
