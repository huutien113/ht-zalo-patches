package io.github.huutien113.patches.zalo.unlock

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAnyString
import io.github.huutien113.patches.zalo.shared.methodHasContainsString

private const val UI_HELPER_CLASS = "Lio/github/huutien113/extension/zalo/ui/UiTweaksHelper;"

@Suppress("unused")
val unlockZStylePatch = bytecodePatch(
    name = "Unlock ZStyle",
    description = "Unlocks ZStyle profile themes and customization.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val zStyleModelTypes = HashSet<String>()
        val holderClasses = ArrayList<ClassDef>()
        var zStyleFieldName: String? = null

        classDefForEach { classDef ->
            var isHolder = false
            for (m in classDef.methods) {
                if (m.name == "toString" &&
                    m.returnType == "Ljava/lang/String;" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasContainsString(m, "zStylePackageId=") == true
                ) {
                    zStyleModelTypes.add(classDef.type)
                    if (zStyleFieldName == null && m.implementation != null) {
                        for (insn in m.implementation!!.instructions) {
                            if (insn.opcode == Opcode.IGET && (insn is ReferenceInstruction) == true) {
                                val ref = insn.reference
                                if ((ref is FieldReference) == true &&
                                    ref.definingClass == classDef.type &&
                                    ref.type == "I"
                                ) {
                                    zStyleFieldName = ref.name
                                    break
                                }
                            }
                        }
                    }
                }
                if (isHolder == false &&
                    methodHasAnyString(m, listOf("SaveLastTimeAutoLogin", "CurrentUID(mem=")) == true
                ) {
                    isHolder = true
                }
            }
            if (isHolder == true) {
                holderClasses.add(classDef)
            }
        }

        if (zStyleModelTypes.isEmpty() == true) {
            error("UnlockZStyle model class not found")
        }
        if (holderClasses.isEmpty() == true) {
            error("UnlockZStyle holder class not found")
        }
        if (zStyleFieldName != null) {
            injectSettingsMeta("zStyleField", zStyleFieldName!!)
        }

        var hookCount = 0
        for (holder in holderClasses) {
            val mutCls = mutableClassDefBy(holder)
            for (m in mutCls.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.parameterTypes.isEmpty() == true &&
                    zStyleModelTypes.contains(m.returnType) == true &&
                    m.implementation != null
                ) {
                    addBeforeAllObjectReturns(m) { reg ->
                        "invoke-static/range {v$reg .. v$reg}, $UI_HELPER_CLASS->applyZStyle(Ljava/lang/Object;)V"
                    }
                    hookCount = hookCount + 1
                }
            }
        }

        if (hookCount == 0) {
            error("UnlockZStyle getter method not found")
        }
    }
}
