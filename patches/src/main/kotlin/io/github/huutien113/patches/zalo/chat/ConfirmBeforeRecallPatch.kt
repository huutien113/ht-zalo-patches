package io.github.huutien113.patches.zalo.chat

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val CHAT_TWEAKS_HELPER = "Lio/github/huutien113/extension/zalo/chat/ChatTweaksHelper;"
private const val CHAT_VIEW_TYPE = "Lcom/zing/zalo/ui/chat/ChatView;"

private fun isDialogReturnType(retType: String): Boolean {
    if (retType.startsWith("L") == false || retType.endsWith(";") == false) {
        return false
    }
    var curType: String? = retType
    var isDialog = false
    for (hop in 0 until 16) {
        if (curType == null || curType == "Ljava/lang/Object;") {
            break
        }
        if (curType == "Landroid/view/View;" || curType == "Landroid/app/Activity;") {
            return false
        }
        if (curType == "Landroid/app/Dialog;") {
            isDialog = true
        }
        val curDef = classDefByOrNull(curType) ?: break
        for (iface in curDef.interfaces) {
            if (iface == "Landroid/view/KeyEvent\$Callback;" || iface == "Landroid/content/DialogInterface;") {
                isDialog = true
            }
        }
        curType = curDef.superclass
    }
    return isDialog
}

private fun builderHasContextConstructor(builderDef: ClassDef): Boolean {
    for (m in builderDef.methods) {
        if (m.name == "<init>" &&
            m.parameterTypes.size == 1 &&
            m.parameterTypes[0].toString() == "Landroid/content/Context;"
        ) {
            return true
        }
    }
    return false
}

private fun methodInvokesExact(method: Method, target: MethodReference): Boolean {
    val impl = method.implementation ?: return false
    for (insn in impl.instructions) {
        if ((insn is ReferenceInstruction) == false) {
            continue
        }
        val ref = insn.reference
        if ((ref is MethodReference) == true &&
            ref.definingClass == target.definingClass &&
            ref.name == target.name &&
            ref.returnType == target.returnType &&
            ref.parameterTypes.size == target.parameterTypes.size
        ) {
            return true
        }
    }
    return false
}

@Suppress("unused")
val confirmBeforeRecallPatch = bytecodePatch(
    name = "Confirm before recall",
    description = "Shows a confirmation dialog before recalling a message.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("native_recall_confirm")

        val targets = ArrayList<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            for (m in classDef.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(m, listOf("csc_msgmenu_recall")) == true
                ) {
                    val p0Type = m.parameterTypes[0].toString()
                    if (p0Type.startsWith("L") == true || p0Type.startsWith("[") == true) {
                        targets.add(classDef to m)
                    }
                }
            }
        }
        if (targets.isEmpty() == true) {
            error("ConfirmBeforeRecall target method not found")
        }

        var recallMethodName: String? = null
        for (pair in targets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.name == pair.second.name &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == pair.second.parameterTypes[0].toString()
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("ConfirmBeforeRecall method ${m.definingClass}->${m.name} has no local register")
                    }
                    addEntryWithContinueLabel(
                        m,
                        "cont_recall_confirm",
                        """
                        invoke-static/range {p0 .. p1}, $CHAT_TWEAKS_HELPER->shouldInterceptRecall(Ljava/lang/Object;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :cont_recall_confirm
                        return-void
                        """.trimIndent(),
                    )
                    recallMethodName = m.name
                }
            }
        }
        if (recallMethodName == null) {
            error("ConfirmBeforeRecall mutable method not found")
        }
        injectSettingsMeta("recallMethodName", recallMethodName!!)

        val chatViewDef = classDefByOrNull(CHAT_VIEW_TYPE)
        if (chatViewDef != null) {
            var foundBuilderClass: String? = null
            var foundShowMethod: String? = null
            for (m in chatViewDef.methods) {
                if (methodHasAllStrings(m, listOf("vitrihientai")) == false) {
                    continue
                }
                val impl = m.implementation ?: continue
                for (insn in impl.instructions) {
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val mRef = insn.reference
                    if ((mRef is MethodReference) == false) {
                        continue
                    }
                    if (mRef.parameterTypes.isEmpty() == false || mRef.returnType == "V") {
                        continue
                    }
                    if (isDialogReturnType(mRef.returnType) == false) {
                        continue
                    }
                    val builderDef = classDefByOrNull(mRef.definingClass) ?: continue
                    if (builderHasContextConstructor(builderDef) == false) {
                        continue
                    }
                    for (bm in builderDef.methods) {
                        if (AccessFlags.STATIC.isSet(bm.accessFlags) == false &&
                            bm.returnType == "V" &&
                            bm.parameterTypes.isEmpty() == true &&
                            methodInvokesExact(bm, mRef) == true
                        ) {
                            foundBuilderClass = descriptorToClassName(builderDef.type)
                            foundShowMethod = bm.name
                            break
                        }
                    }
                    if (foundBuilderClass != null && foundShowMethod != null) {
                        break
                    }
                }
                if (foundBuilderClass != null && foundShowMethod != null) {
                    break
                }
            }
            if (foundBuilderClass != null && foundShowMethod != null) {
                injectSettingsMeta("zaloDialogBuilderClass", foundBuilderClass!!)
                injectSettingsMeta("zaloDialogShowMethod", foundShowMethod!!)
            }
        }
    }
}
