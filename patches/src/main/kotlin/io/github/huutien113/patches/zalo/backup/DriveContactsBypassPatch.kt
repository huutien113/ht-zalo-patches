package io.github.huutien113.patches.zalo.backup

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount

private const val ACCOUNT_MANAGER_TYPE = "Landroid/accounts/AccountManager;"
private const val MANAGE_GOOGLE_ACCOUNT_VIEW_TYPE = "Lcom/zing/zalo/ui/backuprestore/drive/ManageGoogleAccountView;"
private const val SYNC_GOOGLE_ACCOUNT_BASE_VIEW_TYPE = "Lcom/zing/zalo/ui/backuprestore/drive/SyncGoogleAccountBaseView;"
private const val SYNC_GOOGLE_ACCOUNT_MEDIA_RESTORE_VIEW_TYPE = "Lcom/zing/zalo/ui/backuprestore/drive/SyncGoogleAccountMediaRestoreView;"

@Suppress("unused")
val driveContactsBypassPatch = bytecodePatch(
    name = "Bypass Drive contacts permission",
    description = "Bypass Google Drive backup and restore contacts permission prompts.",
    default = false,
) {
    dependsOn(bypassSignaturePatch)
    compatibleWith(COMPATIBILITY_ZALO)

    execute {
        val manageClass = mutableClassDefBy(MANAGE_GOOGLE_ACCOUNT_VIEW_TYPE)
        var contactsGateClass: String? = null
        var contactsGateMethod: String? = null
        var contactsGateParamType: String? = null

        for (m in manageClass.methods) {
            if (m.returnType != "V" || m.parameterTypes.size != 3) {
                continue
            }
            if (m.parameterTypes[0].toString() != "I" ||
                m.parameterTypes[1].toString() != "[Ljava/lang/String;" ||
                m.parameterTypes[2].toString() != "[I"
            ) {
                continue
            }
            if (methodHasAllLiterals(m, listOf(150L)) == false ||
                methodHasAllStrings(m, listOf("android.permission.READ_CONTACTS")) == false
            ) {
                continue
            }
            val impl = m.implementation ?: continue
            for (insn in impl.instructions) {
                if ((insn is ReferenceInstruction) == false) {
                    continue
                }
                val ref = insn.reference
                if ((ref is MethodReference) == false) {
                    continue
                }
                if (ref.returnType == "Z" &&
                    ref.parameterTypes.size == 1 &&
                    ref.definingClass.startsWith("L") == true &&
                    ref.definingClass.startsWith("Landroid/") == false &&
                    ref.definingClass.startsWith("Ljava/") == false &&
                    ref.definingClass.startsWith("Landroidx/") == false
                ) {
                    val targetClass = mutableClassDefBy(ref.definingClass)
                    for (cand in targetClass.methods) {
                        if (cand.name == ref.name &&
                            cand.returnType == "Z" &&
                            AccessFlags.STATIC.isSet(cand.accessFlags) == true &&
                            cand.parameterTypes.size == 1 &&
                            cand.parameterTypes[0].toString() == ref.parameterTypes[0].toString() &&
                            cand.implementation != null
                        ) {
                            contactsGateClass = ref.definingClass
                            contactsGateMethod = ref.name
                            contactsGateParamType = ref.parameterTypes[0].toString()
                            break
                        }
                    }
                    if (contactsGateClass != null) {
                        break
                    }
                }
            }
            if (contactsGateClass != null) {
                break
            }
        }

        val resolvedGateClass = contactsGateClass ?: error("Drive contacts permission helper class not found")
        val resolvedGateMethod = contactsGateMethod ?: error("Drive contacts permission helper method not found")
        val resolvedGateParam = contactsGateParamType ?: error("Drive contacts permission helper param type not found")

        val gateClassMutable = mutableClassDefBy(resolvedGateClass)
        var patchedContactsGate = false
        for (m in gateClassMutable.methods) {
            if (m.name == resolvedGateMethod &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "Z" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == resolvedGateParam &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("Drive contacts permission helper has no local register")
                }
                m.addInstructions(
                    0,
                    """
                    const/4 v0, 0x1
                    return v0
                    """.trimIndent(),
                )
                patchedContactsGate = true
                break
            }
        }
        if (patchedContactsGate == false) {
            error("Failed to patch Drive contacts permission helper")
        }

        val syncBaseClass = mutableClassDefBy(SYNC_GOOGLE_ACCOUNT_BASE_VIEW_TYPE)
        var basePickerName: String? = null
        for (m in syncBaseClass.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                methodHasAllStrings(m, listOf("com.google", "authAccount")) == true &&
                methodInvokes(m, ACCOUNT_MANAGER_TYPE, "addAccount") == true
            ) {
                basePickerName = m.name
                break
            }
        }
        val resolvedBasePicker = basePickerName ?: error("SyncGoogleAccountBaseView picker method not found")

        val restoreViewClass = mutableClassDefBy(SYNC_GOOGLE_ACCOUNT_MEDIA_RESTORE_VIEW_TYPE)
        var redirectedLookup = false
        for (m in restoreViewClass.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                methodHasAllStrings(m, listOf("com.google")) == true &&
                methodInvokes(m, ACCOUNT_MANAGER_TYPE, "getAccountsByType") == true &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    """
                    invoke-virtual/range {p0 .. p1}, $SYNC_GOOGLE_ACCOUNT_BASE_VIEW_TYPE->$resolvedBasePicker(Ljava/lang/String;)V
                    return-void
                    """.trimIndent(),
                )
                redirectedLookup = true
                break
            }
        }
        if (redirectedLookup == false) {
            error("SyncGoogleAccountMediaRestoreView account lookup method not found")
        }
    }
}
