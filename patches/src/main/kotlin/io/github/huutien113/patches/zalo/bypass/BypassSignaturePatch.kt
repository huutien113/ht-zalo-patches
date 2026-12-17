package io.github.huutien113.patches.zalo.bypass

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO

private const val EXTENSION_CLASS = "Lio/github/huutien113/extension/zalo/ZaloSignatureBypass;"
private const val MAIN_APPLICATION_CLASS = "Lcom/zing/zalo/MainApplication;"

private val CONTEXT_BASE_TYPES = setOf(
    "Landroid/content/Context;",
    "Landroid/content/ContextWrapper;",
    "Landroid/app/ContextImpl;",
    "Landroid/app/Application;",
    "Landroid/app/Activity;",
    "Landroid/app/Service;",
    "Landroid/view/ContextThemeWrapper;",
    "Landroid/app/IntentService;",
    "Landroid/app/JobService;",
    "Landroidx/appcompat/app/AppCompatActivity;",
    "Landroidx/fragment/app/FragmentActivity;",
    "Landroidx/activity/ComponentActivity;",
    "Lcom/zing/zalo/MainApplication;",
    "Lcom/zing/zalo/startup/StartupApplication;",
)

private class InstructionReplacement(
    val methodName: String,
    val returnType: String,
    val paramTypes: List<String>,
    val instructionIndex: Int,
    val smali: String,
)

private class ClassReplacementBatch(
    val classDef: ClassDef,
    val items: List<InstructionReplacement>,
)

private fun isContextSubclass(
    classType: String,
    cache: HashMap<String, Boolean>,
): Boolean {
    val cached = cache[classType]
    if (cached != null) {
        return cached
    }
    val visited = ArrayList<String>()
    var current: String? = classType
    var result = false
    for (hop in 0 until 24) {
        if (current == null) {
            break
        }
        val known = cache[current]
        if (known != null) {
            result = known
            break
        }
        if (CONTEXT_BASE_TYPES.contains(current) == true) {
            result = true
            break
        }
        visited.add(current)
        val def = classDefByOrNull(current)
        if (def == null) {
            break
        }
        current = def.superclass
    }
    for (i in 0 until visited.size) {
        cache[visited[i]] = result
    }
    return result
}

private fun resolveReplacementTarget(
    ref: MethodReference,
    isStaticInvoke: Boolean,
    contextCache: HashMap<String, Boolean>,
): Pair<String, Boolean>? {
    if (ref.parameterTypes.isEmpty() == false) {
        return null
    }
    val definingClass = ref.definingClass
    val name = ref.name
    val returnType = ref.returnType

    if (definingClass == "Landroid/content/pm/Signature;") {
        if (name == "toByteArray" && returnType == "[B") {
            return "$EXTENSION_CLASS->signatureToByteArray(Landroid/content/pm/Signature;)[B" to true
        }
        if (name == "toCharsString" && returnType == "Ljava/lang/String;") {
            return "$EXTENSION_CLASS->signatureToCharsString(Landroid/content/pm/Signature;)Ljava/lang/String;" to true
        }
        if (name == "hashCode" && returnType == "I") {
            return "$EXTENSION_CLASS->signatureHashCode(Landroid/content/pm/Signature;)I" to true
        }
        return null
    }

    if (definingClass == "Landroid/app/ActivityThread;") {
        if (name == "currentPackageName" && returnType == "Ljava/lang/String;") {
            return "$EXTENSION_CLASS->currentPackageName()Ljava/lang/String;" to false
        }
        if (name == "currentProcessName" && returnType == "Ljava/lang/String;") {
            return "$EXTENSION_CLASS->currentProcessName()Ljava/lang/String;" to false
        }
        return null
    }

    if (isStaticInvoke == false && name == "getPackageName" && returnType == "Ljava/lang/String;") {
        if (isContextSubclass(definingClass, contextCache) == true) {
            return "$EXTENSION_CLASS->getPackageName(Landroid/content/Context;)Ljava/lang/String;" to true
        }
    }

    return null
}

@Suppress("unused")
val bypassSignaturePatch = bytecodePatch(
    name = "Bypass signature check",
    description = "Pure Morphe bypass for Zalo signature and package/process checks.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    extendWith("extensions/zalo.mpe")

    execute {
        val mainAppClass = mutableClassDefBy(MAIN_APPLICATION_CLASS)
        var attachedInit = false
        for (method in mainAppClass.methods) {
            if (method.name == "attachBaseContext" && method.returnType == "V") {
                val params = method.parameterTypes
                if (params.size == 1 && params[0].toString() == "Landroid/content/Context;") {
                    method.addInstruction(
                        0,
                        "invoke-static/range {p1 .. p1}, $EXTENSION_CLASS->init(Landroid/content/Context;)V",
                    )
                    attachedInit = true
                    break
                }
            }
        }
        if (attachedInit == false) {
            error("MainApplication.attachBaseContext(Context) not found")
        }

        val contextCache = HashMap<String, Boolean>()
        val batches = ArrayList<ClassReplacementBatch>()

        classDefForEach { classDef ->
            val classType = classDef.type
            if (classType.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            if (classType.startsWith("Lorg/lsposed/hiddenapibypass/") == true) {
                return@classDefForEach
            }

            val classItems = ArrayList<InstructionReplacement>()
            for (method in classDef.methods) {
                val impl = method.implementation
                if (impl == null) {
                    continue
                }
                val instructions = impl.instructions.toList()
                val paramTypes = ArrayList<String>(method.parameterTypes.size)
                for (p in method.parameterTypes) {
                    paramTypes.add(p.toString())
                }
                for (idx in 0 until instructions.size) {
                    val insn = instructions[idx]
                    val opcode = insn.opcode
                    var isStaticInvoke = false
                    var isSupportedInvoke = false
                    if (opcode == Opcode.INVOKE_STATIC || opcode == Opcode.INVOKE_STATIC_RANGE) {
                        isStaticInvoke = true
                        isSupportedInvoke = true
                    } else if (
                        opcode == Opcode.INVOKE_VIRTUAL ||
                        opcode == Opcode.INVOKE_VIRTUAL_RANGE ||
                        opcode == Opcode.INVOKE_INTERFACE ||
                        opcode == Opcode.INVOKE_INTERFACE_RANGE
                    ) {
                        isSupportedInvoke = true
                    }
                    if (isSupportedInvoke == false) {
                        continue
                    }
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    val resolved = resolveReplacementTarget(ref, isStaticInvoke, contextCache)
                    if (resolved == null) {
                        continue
                    }
                    val staticTarget = resolved.first
                    val takesReceiverArg = resolved.second
                    val smali: String
                    if (takesReceiverArg == false) {
                        smali = "invoke-static {}, $staticTarget"
                    } else {
                        val reg: Int
                        if (insn is FiveRegisterInstruction) {
                            reg = insn.registerC
                        } else if (insn is RegisterRangeInstruction) {
                            reg = insn.startRegister
                        } else {
                            continue
                        }
                        if (reg <= 15) {
                            smali = "invoke-static {v$reg}, $staticTarget"
                        } else {
                            smali = "invoke-static/range {v$reg .. v$reg}, $staticTarget"
                        }
                    }
                    classItems.add(
                        InstructionReplacement(
                            methodName = method.name,
                            returnType = method.returnType,
                            paramTypes = paramTypes,
                            instructionIndex = idx,
                            smali = smali,
                        ),
                    )
                }
            }
            if (classItems.isEmpty() == false) {
                batches.add(ClassReplacementBatch(classDef = classDef, items = classItems))
            }
        }

        for (b in 0 until batches.size) {
            val batch = batches[b]
            val mutableClass = mutableClassDefBy(batch.classDef)
            for (k in 0 until batch.items.size) {
                val item = batch.items[k]
                for (m in mutableClass.methods) {
                    if (m.name == item.methodName && m.returnType == item.returnType) {
                        val mParams = m.parameterTypes
                        if (mParams.size == item.paramTypes.size) {
                            var match = true
                            for (pIdx in 0 until mParams.size) {
                                if (mParams[pIdx].toString() != item.paramTypes[pIdx]) {
                                    match = false
                                    break
                                }
                            }
                            if (match == true) {
                                m.replaceInstruction(item.instructionIndex, item.smali)
                                break
                            }
                        }
                    }
                }
            }
        }
    }
}
