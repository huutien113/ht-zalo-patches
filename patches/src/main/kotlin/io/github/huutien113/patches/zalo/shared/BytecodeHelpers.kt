package io.github.huutien113.patches.zalo.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.util.smali.toInstructions
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

internal const val SETTINGS_REGISTRY_CLASS = "Lio/github/huutien113/extension/zalo/settings/SettingsRegistry;"
internal const val SETTINGS_BRIDGE_CLASS = "Lio/github/huutien113/extension/zalo/settings/SettingsBridge;"

internal fun methodHasAllStrings(method: Method, required: List<String>): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    if (required.isEmpty() == true) {
        return true
    }
    val found = HashSet<String>()
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is StringReference) == true) {
            val str = ref.string
            if (required.contains(str) == true) {
                found.add(str)
                if (found.size == required.size) {
                    return true
                }
            }
        }
    }
    return false
}

internal fun methodHasContainsString(method: Method, substring: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is StringReference) == true && ref.string.contains(substring) == true) {
            return true
        }
    }
    return false
}

internal fun methodHasAnyString(method: Method, candidates: List<String>): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    if (candidates.isEmpty() == true) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is StringReference) == true && candidates.contains(ref.string) == true) {
            return true
        }
    }
    return false
}

internal fun methodHasAllLiterals(method: Method, required: List<Long>): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    if (required.isEmpty() == true) {
        return true
    }
    val found = HashSet<Long>()
    for (insn in impl.instructions) {
        if ((insn is WideLiteralInstruction) == true) {
            val value = insn.wideLiteral
            if (required.contains(value) == true) {
                found.add(value)
                if (found.size == required.size) {
                    return true
                }
            }
        }
    }
    return false
}

internal fun methodUsesFieldName(method: Method, fieldName: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is FieldReference) == true && ref.name == fieldName) {
            return true
        }
    }
    return false
}

internal fun methodInvokes(method: Method, definingClass: String, methodName: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true && ref.definingClass == definingClass && ref.name == methodName) {
            return true
        }
    }
    return false
}

internal fun methodUsesFieldDefiningClass(method: Method, definingClass: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is FieldReference) == true && ref.definingClass == definingClass) {
            return true
        }
    }
    return false
}

internal fun methodInvokesName(method: Method, methodName: String): Boolean {
    val impl = method.implementation
    if (impl == null) {
        return false
    }
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true && ref.name == methodName) {
            return true
        }
    }
    return false
}

internal fun methodLocalCount(method: Method): Int {
    val impl = method.implementation
    if (impl == null) {
        return 0
    }
    var paramRegs = 0
    if (AccessFlags.STATIC.isSet(method.accessFlags) == false) {
        paramRegs = paramRegs + 1
    }
    for (param in method.parameterTypes) {
        val t = param.toString()
        if (t == "J" || t == "D") {
            paramRegs = paramRegs + 2
        } else {
            paramRegs = paramRegs + 1
        }
    }
    return impl.registerCount - paramRegs
}

internal fun addEntryWithContinueLabel(method: MutableMethod, continueLabel: String, smaliWithoutLabel: String) {
    val impl = method.implementation
    if (impl == null) {
        error("Method ${method.definingClass}->${method.name} has no implementation")
    }
    val firstInsn = impl.instructions.firstOrNull()
    if (firstInsn == null) {
        error("Method ${method.definingClass}->${method.name} has no instructions")
    }
    method.addInstructionsWithLabels(
        0,
        smaliWithoutLabel,
        ExternalLabel(continueLabel, firstInsn),
    )
}

internal fun addBeforeAllVoidReturns(method: MutableMethod, smali: String) {
    val impl = method.implementation
    if (impl == null) {
        error("Method ${method.definingClass}->${method.name} has no implementation")
    }
    val indices = ArrayList<Int>()
    val list = impl.instructions
    for (i in 0 until list.size) {
        if (list[i].opcode == Opcode.RETURN_VOID) {
            indices.add(i)
        }
    }
    if (indices.isEmpty() == true) {
        error("No return-void in ${method.definingClass}->${method.name}")
    }
    val listSize = list.size
    for (i in indices.size - 1 downTo 0) {
        val idx = indices[i]
        val wasLast = idx == listSize - 1
        val compiled = smali.toInstructions(method)
        if (compiled.isEmpty() == true) {
            error("Empty smali passed to addBeforeAllVoidReturns in ${method.definingClass}->${method.name}")
        }
        method.replaceInstruction(idx, compiled[0])
        for (j in 1 until compiled.size) {
            if (wasLast == true) {
                method.addInstruction(compiled[j])
            } else {
                method.addInstruction(idx + j, compiled[j])
            }
        }
        val retInsn = BuilderInstruction10x(Opcode.RETURN_VOID)
        if (wasLast == true) {
            method.addInstruction(retInsn)
        } else {
            method.addInstruction(idx + compiled.size, retInsn)
        }
    }
}

internal fun addBeforeAllObjectReturns(method: MutableMethod, buildSmali: (Int) -> String) {
    val impl = method.implementation
    if (impl == null) {
        error("Method ${method.definingClass}->${method.name} has no implementation")
    }
    val indices = ArrayList<Int>()
    val regs = ArrayList<Int>()
    val list = impl.instructions
    for (i in 0 until list.size) {
        val insn = list[i]
        if (insn.opcode == Opcode.RETURN_OBJECT && (insn is OneRegisterInstruction) == true) {
            indices.add(i)
            regs.add(insn.registerA)
        }
    }
    if (indices.isEmpty() == true) {
        error("No return-object in ${method.definingClass}->${method.name}")
    }
    val listSize = list.size
    for (i in indices.size - 1 downTo 0) {
        val idx = indices[i]
        val reg = regs[i]
        val wasLast = idx == listSize - 1
        val compiled = buildSmali(reg).toInstructions(method)
        if (compiled.isEmpty() == true) {
            error("Empty smali passed to addBeforeAllObjectReturns in ${method.definingClass}->${method.name}")
        }
        method.replaceInstruction(idx, compiled[0])
        for (j in 1 until compiled.size) {
            if (wasLast == true) {
                method.addInstruction(compiled[j])
            } else {
                method.addInstruction(idx + j, compiled[j])
            }
        }
        val retInsn = BuilderInstruction11x(Opcode.RETURN_OBJECT, reg)
        if (wasLast == true) {
            method.addInstruction(retInsn)
        } else {
            method.addInstruction(idx + compiled.size, retInsn)
        }
    }
}

internal fun descriptorToClassName(descriptor: String): String {
    var trimmed = descriptor
    if (trimmed.startsWith("L") == true && trimmed.endsWith(";") == true && trimmed.length > 2) {
        trimmed = trimmed.substring(1, trimmed.length - 1)
    }
    return trimmed.replace('/', '.')
}

private fun findRegisterConfigMethod(): MutableMethod {
    val registryClass = mutableClassDefBy(SETTINGS_REGISTRY_CLASS)
    for (m in registryClass.methods) {
        if (m.name == "registerBuiltInConfig" && m.returnType == "V" && m.parameterTypes.isEmpty() == true) {
            if (methodLocalCount(m) < 2) {
                error("SettingsRegistry.registerBuiltInConfig has fewer than 2 registers")
            }
            return m
        }
    }
    error("SettingsRegistry.registerBuiltInConfig() not found")
}

internal fun registerDynamicSettingPatch(patchKey: String) {
    val m = findRegisterConfigMethod()
    m.addInstructions(
        0,
        """
        const-string v0, "$patchKey"
        invoke-static {v0}, $SETTINGS_REGISTRY_CLASS->enablePatch(Ljava/lang/String;)V
        """.trimIndent(),
    )
}

internal fun injectSettingsMeta(key: String, value: String) {
    val m = findRegisterConfigMethod()
    m.addInstructions(
        0,
        """
        const-string v0, "$key"
        const-string v1, "$value"
        invoke-static {v0, v1}, $SETTINGS_BRIDGE_CLASS->setMeta(Ljava/lang/String;Ljava/lang/String;)V
        """.trimIndent(),
    )
}
