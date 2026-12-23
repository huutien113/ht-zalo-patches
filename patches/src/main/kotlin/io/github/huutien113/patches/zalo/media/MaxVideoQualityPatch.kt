package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val VIDEO_CONFIG_TYPE = "Lcom/zing/zalo/config/VideoNativeCompressConfig;"
private const val VIDEO_QUALITY_HELPER = "Lio/github/huutien113/extension/zalo/media/VideoQualityHelper;"

@Suppress("unused")
val maxVideoQualityPatch = bytecodePatch(
    name = "Force max video quality (1080p 60fps)",
    description = "Raises Zalo's video compression ceiling to 1080p, 60fps, and 8 Mbps for chat and timeline uploads.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("max_video_quality")

        val configMutClass = mutableClassDefBy(VIDEO_CONFIG_TYPE)
        var hooked = false
        for (m in configMutClass.methods) {
            if (m.name == "c" &&
                AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                val insns = m.implementation!!.instructions.toList()
                var replacedCount = 0
                for (i in 0 until insns.size) {
                    val insn = insns[i]
                    if ((insn is WideLiteralInstruction) == true &&
                        insn.wideLiteral == 3000000L &&
                        (insn is OneRegisterInstruction) == true &&
                        (insn.opcode == Opcode.CONST || insn.opcode == Opcode.CONST_HIGH16)
                    ) {
                        val reg = insn.registerA
                        m.replaceInstruction(i, "const v$reg, 0x7a1200")
                        replacedCount = replacedCount + 1
                    }
                }
                if (replacedCount == 0) {
                    error("MaxVideoQuality 3000000 bitrate clamp not found in VideoNativeCompressConfig.c()")
                }
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {p0}, $VIDEO_QUALITY_HELPER->applyMaxConfig(Ljava/lang/Object;)V",
                )
                hooked = true
                break
            }
        }
        if (hooked == false) {
            error("MaxVideoQuality VideoNativeCompressConfig.c() not found")
        }
    }
}
