package io.github.huutien113.patches.zalo.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodHasAllLiterals
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodHasContainsString
import io.github.huutien113.patches.zalo.shared.methodInvokes
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldName
import org.w3c.dom.Element

private const val MICROG_HELPER = "Lio/github/huutien113/extension/zalo/misc/MicroGHelper;"
private const val MAPS_MICROG_HELPER = "Lio/github/huutien113/extension/zalo/misc/MapsMicroGHelper;"
private const val MAPS_LOCATION_SOURCE = "Lio/github/huutien113/extension/zalo/misc/MapsLocationSource;"
private const val MAPS_LOAD_FAILED = "Unable to load maps module, maps container context is null"
private const val MICROG_PACKAGE = "app.revanced.android.gms"
private const val SPOOFED_PACKAGE_NAME_META = "app.revanced.android.gms.SPOOFED_PACKAGE_NAME"
private const val SPOOFED_PACKAGE_SIGNATURE_META = "app.revanced.android.gms.SPOOFED_PACKAGE_SIGNATURE"
private const val ZALO_ORIGINAL_PACKAGE = "com.zing.zalo"
private const val ZALO_ORIGINAL_SIGNATURE_SHA1 = "9487ba76b32e9e36785fb4c3540021f85af8d7b7"

private const val ACCOUNT_MANAGER_TYPE = "Landroid/accounts/AccountManager;"
private const val CONTEXT_TYPE = "Landroid/content/Context;"
private const val ACTIVITY_TYPE = "Landroid/app/Activity;"
private const val COMPONENT_ACTIVITY_TYPE = "Landroidx/activity/ComponentActivity;"

private const val SYNC_BASE_VIEW_TYPE = "Lcom/zing/zalo/ui/backuprestore/drive/SyncGoogleAccountBaseView;"
private const val MANAGE_ACCOUNT_VIEW_TYPE = "Lcom/zing/zalo/ui/backuprestore/drive/ManageGoogleAccountView;"
private const val LAUNCHER_ACTIVITY_TYPE = "Lcom/zing/zalo/ui/ZaloLauncherActivity;"

private data class MicroGInstructionReplacement(
    val methodName: String,
    val returnType: String,
    val paramTypes: List<String>,
    val instructionIndex: Int,
    val smali: String,
)

private data class MicroGClassReplacementBatch(
    val classDef: ClassDef,
    val items: List<MicroGInstructionReplacement>,
)

private fun upsertApplicationMetaData(
    document: org.w3c.dom.Document,
    appElement: Element,
    metaName: String,
    metaValue: String,
) {
    val metaNodes = appElement.getElementsByTagName("meta-data")
    for (i in 0 until metaNodes.length) {
        val metaElement = metaNodes.item(i) as Element
        if (metaElement.getAttribute("android:name") == metaName) {
            metaElement.setAttribute("android:value", metaValue)
            return
        }
    }
    val metaElement = document.createElement("meta-data")
    metaElement.setAttribute("android:name", metaName)
    metaElement.setAttribute("android:value", metaValue)
    appElement.appendChild(metaElement)
}

private val microGManifestPatch = resourcePatch(
    description = "Adds MicroG package visibility query and spoofed package metadata to AndroidManifest.xml.",
) {
    compatibleWith(COMPATIBILITY_ZALO)

    execute {
        document("AndroidManifest.xml").use { document ->
            val manifest = document.documentElement
            val queriesNodes = document.getElementsByTagName("queries")
            val queriesElement: Element
            if (queriesNodes.length > 0) {
                queriesElement = queriesNodes.item(0) as Element
            } else {
                queriesElement = document.createElement("queries")
                manifest.appendChild(queriesElement)
            }

            var hasMicroGPackage = false
            val packageNodes = queriesElement.getElementsByTagName("package")
            for (i in 0 until packageNodes.length) {
                val pkgElement = packageNodes.item(i) as Element
                if (pkgElement.getAttribute("android:name") == MICROG_PACKAGE) {
                    hasMicroGPackage = true
                    break
                }
            }
            if (hasMicroGPackage == false) {
                val pkgElement = document.createElement("package")
                pkgElement.setAttribute("android:name", MICROG_PACKAGE)
                queriesElement.appendChild(pkgElement)
            }

            val applicationNodes = document.getElementsByTagName("application")
            if (applicationNodes.length == 0) {
                error("Application element not found in AndroidManifest.xml")
            }
            val applicationElement = applicationNodes.item(0) as Element
            upsertApplicationMetaData(
                document,
                applicationElement,
                SPOOFED_PACKAGE_NAME_META,
                ZALO_ORIGINAL_PACKAGE,
            )
            upsertApplicationMetaData(
                document,
                applicationElement,
                SPOOFED_PACKAGE_SIGNATURE_META,
                ZALO_ORIGINAL_SIGNATURE_SHA1,
            )
        }
    }
}

private fun resolveMicroGCallTarget(ref: MethodReference, isVirtualInvoke: Boolean): String? {
    if (isVirtualInvoke == false) {
        return null
    }
    val definingClass = ref.definingClass
    val name = ref.name
    val params = ref.parameterTypes
    val returnType = ref.returnType

    if (definingClass == ACCOUNT_MANAGER_TYPE) {
        if (name == "getAccountsByType" &&
            params.size == 1 &&
            params[0].toString() == "Ljava/lang/String;" &&
            returnType == "[Landroid/accounts/Account;"
        ) {
            return "$MICROG_HELPER->getAccountsByType(Landroid/accounts/AccountManager;Ljava/lang/String;)[Landroid/accounts/Account;"
        }
        if (name == "getAccountsByTypeForPackage" &&
            params.size == 2 &&
            params[0].toString() == "Ljava/lang/String;" &&
            params[1].toString() == "Ljava/lang/String;" &&
            returnType == "[Landroid/accounts/Account;"
        ) {
            return "$MICROG_HELPER->getAccountsByTypeForPackage(Landroid/accounts/AccountManager;Ljava/lang/String;Ljava/lang/String;)[Landroid/accounts/Account;"
        }
        if (name == "addAccount" &&
            params.size == 7 &&
            params[0].toString() == "Ljava/lang/String;" &&
            params[1].toString() == "Ljava/lang/String;" &&
            params[2].toString() == "[Ljava/lang/String;" &&
            params[3].toString() == "Landroid/os/Bundle;" &&
            params[4].toString() == "Landroid/app/Activity;" &&
            params[5].toString() == "Landroid/accounts/AccountManagerCallback;" &&
            params[6].toString() == "Landroid/os/Handler;" &&
            returnType == "Landroid/accounts/AccountManagerFuture;"
        ) {
            return "$MICROG_HELPER->addAccount(Landroid/accounts/AccountManager;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;Landroid/os/Bundle;Landroid/app/Activity;Landroid/accounts/AccountManagerCallback;Landroid/os/Handler;)Landroid/accounts/AccountManagerFuture;"
        }
        if (name == "invalidateAuthToken" &&
            params.size == 2 &&
            params[0].toString() == "Ljava/lang/String;" &&
            params[1].toString() == "Ljava/lang/String;" &&
            returnType == "V"
        ) {
            return "$MICROG_HELPER->invalidateAuthToken(Landroid/accounts/AccountManager;Ljava/lang/String;Ljava/lang/String;)V"
        }
        return null
    }

    if (definingClass == CONTEXT_TYPE) {
        if (name == "bindService" &&
            params.size == 3 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            params[1].toString() == "Landroid/content/ServiceConnection;" &&
            params[2].toString() == "I" &&
            returnType == "Z"
        ) {
            return "$MICROG_HELPER->bindService(Landroid/content/Context;Landroid/content/Intent;Landroid/content/ServiceConnection;I)Z"
        }
        if (name == "bindService" &&
            params.size == 4 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            params[1].toString() == "I" &&
            params[2].toString() == "Ljava/util/concurrent/Executor;" &&
            params[3].toString() == "Landroid/content/ServiceConnection;" &&
            returnType == "Z"
        ) {
            return "$MICROG_HELPER->bindService(Landroid/content/Context;Landroid/content/Intent;ILjava/util/concurrent/Executor;Landroid/content/ServiceConnection;)Z"
        }
        if (name == "bindServiceAsUser" &&
            params.size == 4 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            params[1].toString() == "Landroid/content/ServiceConnection;" &&
            params[2].toString() == "I" &&
            params[3].toString() == "Landroid/os/UserHandle;" &&
            returnType == "Z"
        ) {
            return "$MICROG_HELPER->bindServiceAsUser(Landroid/content/Context;Landroid/content/Intent;Landroid/content/ServiceConnection;ILandroid/os/UserHandle;)Z"
        }
        if (name == "startService" &&
            params.size == 1 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            returnType == "Landroid/content/ComponentName;"
        ) {
            return "$MICROG_HELPER->startService(Landroid/content/Context;Landroid/content/Intent;)Landroid/content/ComponentName;"
        }
        if (name == "startActivity" &&
            params.size == 1 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            returnType == "V"
        ) {
            return "$MICROG_HELPER->startActivity(Landroid/content/Context;Landroid/content/Intent;)V"
        }
        return null
    }

    if (definingClass == ACTIVITY_TYPE) {
        if (name == "startActivity" &&
            params.size == 1 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            returnType == "V"
        ) {
            return "$MICROG_HELPER->startActivity(Landroid/content/Context;Landroid/content/Intent;)V"
        }
        if (name == "startActivityForResult" &&
            params.size == 2 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            params[1].toString() == "I" &&
            returnType == "V"
        ) {
            return "$MICROG_HELPER->startActivityForResult(Landroid/app/Activity;Landroid/content/Intent;I)V"
        }
        return null
    }

    if (definingClass == COMPONENT_ACTIVITY_TYPE) {
        if (name == "startActivityForResult" &&
            params.size == 2 &&
            params[0].toString() == "Landroid/content/Intent;" &&
            params[1].toString() == "I" &&
            returnType == "V"
        ) {
            return "$MICROG_HELPER->startActivityForResult(Landroid/app/Activity;Landroid/content/Intent;I)V"
        }
    }

    return null
}

private fun formatStaticInvokeReplacement(insn: Instruction, targetMethod: String): String? {
    if (insn is FiveRegisterInstruction) {
        val count = insn.registerCount
        val candidates = intArrayOf(
            insn.registerC,
            insn.registerD,
            insn.registerE,
            insn.registerF,
            insn.registerG,
        )
        val regText = StringBuilder()
        for (i in 0 until count) {
            if (i > 0) {
                regText.append(", ")
            }
            regText.append("v").append(candidates[i])
        }
        return "invoke-static {$regText}, $targetMethod"
    }
    if (insn is RegisterRangeInstruction) {
        val start = insn.startRegister
        val end = start + insn.registerCount - 1
        return "invoke-static/range {v$start .. v$end}, $targetMethod"
    }
    return null
}

@Suppress("unused")
val microGSupportPatch = bytecodePatch(
    name = "MicroG support",
    description = "Adds microG-RE support for Google Drive backup, restore, and Google Maps without Google Play Services.",
    default = false,
) {
    dependsOn(bypassSignaturePatch, activityResultHookPatch, microGManifestPatch)
    extendWith("extensions/zalo.mpe")
    compatibleWith(COMPATIBILITY_ZALO)

    execute {
        val batches = ArrayList<MicroGClassReplacementBatch>()

        var googleAuthClassType: String? = null
        var getTokenMethodName: String? = null
        var clearTokenClassType: String? = null
        var clearTokenMethodName: String? = null
        val mapsLoaderTargets = ArrayList<Pair<ClassDef, Method>>()
        val googleMapClasses = ArrayList<ClassDef>()

        classDefForEach { classDef ->
            val classType = classDef.type
            if (classType.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            if (classType.startsWith("Lorg/lsposed/hiddenapibypass/") == true) {
                return@classDefForEach
            }

            val classItems = ArrayList<MicroGInstructionReplacement>()
            for (method in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(method.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(method.accessFlags) == true
                ) {
                    if (method.returnType == "Ljava/lang/String;" &&
                        method.parameterTypes.size == 4 &&
                        method.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                        method.parameterTypes[1].toString() == "Landroid/accounts/Account;" &&
                        method.parameterTypes[2].toString() == "Ljava/lang/String;" &&
                        method.parameterTypes[3].toString() == "Landroid/os/Bundle;" &&
                        methodHasAllStrings(method, listOf("Scope cannot be empty or null.")) == true
                    ) {
                        googleAuthClassType = classType
                        getTokenMethodName = method.name
                    } else if (method.returnType == "V" &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                        method.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                        methodHasContainsString(method, "Calling this from your main thread") == true
                    ) {
                        clearTokenClassType = classType
                        clearTokenMethodName = method.name
                    } else if (method.returnType == "Landroid/content/Context;" &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                        methodHasAllStrings(
                            method,
                            listOf(
                                "com.google.android.gms.maps_legacy_dynamite",
                                "com.google.android.gms.maps_core_dynamite",
                                "com.google.android.gms.maps_dynamite",
                                MAPS_LOAD_FAILED,
                            ),
                        ) == true
                    ) {
                        mapsLoaderTargets.add(classDef to method)
                    }
                }
                if (AccessFlags.PUBLIC.isSet(method.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(method.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(method.accessFlags) == false &&
                    method.parameterTypes.size == 1 &&
                    method.parameterTypes[0].toString() == "Lcom/google/android/gms/maps/model/MarkerOptions;" &&
                    methodHasAllStrings(
                        method,
                        listOf(
                            "MarkerOptions must not be null.",
                            "com.google.android.gms.maps.model.internal.IMarkerDelegate",
                        ),
                    ) == true
                ) {
                    googleMapClasses.add(classDef)
                }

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
                    val isVirtualInvoke = opcode == Opcode.INVOKE_VIRTUAL || opcode == Opcode.INVOKE_VIRTUAL_RANGE
                    if (isVirtualInvoke == false) {
                        continue
                    }
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    val targetMethod = resolveMicroGCallTarget(ref, true)
                    if (targetMethod == null) {
                        continue
                    }
                    val smali = formatStaticInvokeReplacement(insn, targetMethod)
                    if (smali == null) {
                        continue
                    }
                    classItems.add(
                        MicroGInstructionReplacement(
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
                batches.add(MicroGClassReplacementBatch(classDef = classDef, items = classItems))
            }
        }

        for (b in 0 until batches.size) {
            val batch = batches[b]
            val mutableClass = mutableClassDefBy(batch.classDef.type)
            for (i in 0 until batch.items.size) {
                val item = batch.items[i]
                for (m in mutableClass.methods) {
                    if (m.name != item.methodName || m.returnType != item.returnType) {
                        continue
                    }
                    if (m.parameterTypes.size != item.paramTypes.size) {
                        continue
                    }
                    var paramsMatch = true
                    for (p in 0 until item.paramTypes.size) {
                        if (m.parameterTypes[p].toString() != item.paramTypes[p]) {
                            paramsMatch = false
                            break
                        }
                    }
                    if (paramsMatch == true) {
                        m.replaceInstruction(item.instructionIndex, item.smali)
                        break
                    }
                }
            }
        }

        val resolvedAuthClass = googleAuthClassType ?: error("GoogleAuthUtil.getToken class not found")
        val resolvedGetTokenName = getTokenMethodName ?: error("GoogleAuthUtil.getToken method not found")
        val googleAuthMutable = mutableClassDefBy(resolvedAuthClass)

        var hookedGetToken = false
        var hookedEnsurePlay = false
        for (m in googleAuthMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == false || m.implementation == null) {
                continue
            }
            if (m.name == resolvedGetTokenName &&
                m.returnType == "Ljava/lang/String;" &&
                m.parameterTypes.size == 4
            ) {
                if (methodLocalCount(m) < 1) {
                    error("GoogleAuthUtil.getToken has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_microg_get_token",
                    """
                    invoke-static/range {p0 .. p3}, $MICROG_HELPER->getToken(Landroid/content/Context;Landroid/accounts/Account;Ljava/lang/String;Landroid/os/Bundle;)Ljava/lang/String;
                    move-result-object v0
                    if-eqz v0, :cont_microg_get_token
                    return-object v0
                    """.trimIndent(),
                )
                hookedGetToken = true
            } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                methodHasAllLiterals(m, listOf(8400000L)) == true
            ) {
                if (methodLocalCount(m) < 1) {
                    error("GoogleAuthUtil.ensurePlayServicesAvailable has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_microg_ensure_gms",
                    """
                    invoke-static {p0}, $MICROG_HELPER->isMicroGInstalled(Landroid/content/Context;)Z
                    move-result v0
                    if-eqz v0, :cont_microg_ensure_gms
                    return-void
                    """.trimIndent(),
                )
                hookedEnsurePlay = true
            }
        }
        if (hookedGetToken == false) {
            error("GoogleAuthUtil.getToken hook failed")
        }
        if (hookedEnsurePlay == false) {
            error("GoogleAuthUtil.ensurePlayServicesAvailable hook failed")
        }

        val resolvedClearClass = clearTokenClassType ?: error("GoogleAuthUtil.clearToken class not found")
        val resolvedClearName = clearTokenMethodName ?: error("GoogleAuthUtil.clearToken method not found")
        val clearTokenMutable = mutableClassDefBy(resolvedClearClass)
        var hookedClearToken = false
        for (m in clearTokenMutable.methods) {
            if (m.name == resolvedClearName &&
                AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                m.returnType == "V" &&
                m.parameterTypes.size == 2 &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("GoogleAuthUtil.clearToken has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_microg_clear_token",
                    """
                    invoke-static {p0, p1}, $MICROG_HELPER->clearToken(Landroid/content/Context;Ljava/lang/String;)Z
                    move-result v0
                    if-eqz v0, :cont_microg_clear_token
                    return-void
                    """.trimIndent(),
                )
                hookedClearToken = true
                break
            }
        }
        if (hookedClearToken == false) {
            error("GoogleAuthUtil.clearToken hook failed")
        }

        val syncBaseMutable = mutableClassDefBy(SYNC_BASE_VIEW_TYPE)
        var pickerMethodName: String? = null
        var onActivityResultMethodName: String? = null
        for (m in syncBaseMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true || m.implementation == null) {
                continue
            }
            if (m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Ljava/lang/String;" &&
                methodHasAllStrings(m, listOf("com.google", "authAccount")) == true &&
                (methodInvokes(m, ACCOUNT_MANAGER_TYPE, "addAccount") == true || methodInvokes(m, MICROG_HELPER, "addAccount") == true)
            ) {
                pickerMethodName = m.name
            } else if (m.name == "onActivityResult" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "I" &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "Landroid/content/Intent;"
            ) {
                onActivityResultMethodName = m.name
            }
        }

        val resolvedBasePicker = pickerMethodName ?: error("SyncGoogleAccountBaseView picker method not found")
        val resolvedOnActivityResult = onActivityResultMethodName ?: error("SyncGoogleAccountBaseView.onActivityResult not found")

        var refreshMethodName: String? = null
        for (m in syncBaseMutable.methods) {
            if (m.name != resolvedOnActivityResult) {
                continue
            }
            for (cand in syncBaseMutable.methods) {
                if (AccessFlags.STATIC.isSet(cand.accessFlags) == true ||
                    cand.name == resolvedBasePicker ||
                    cand.returnType != "V" ||
                    cand.parameterTypes.size != 1 ||
                    cand.parameterTypes[0].toString() != "Ljava/lang/String;"
                ) {
                    continue
                }
                if (methodInvokes(m, SYNC_BASE_VIEW_TYPE, cand.name) == true) {
                    refreshMethodName = cand.name
                    break
                }
            }
            break
        }
        val resolvedRefreshName = refreshMethodName ?: error("SyncGoogleAccountBaseView refresh method not found")

        var hookedBasePicker = false
        var hookedOnActivityResult = false
        for (m in syncBaseMutable.methods) {
            if (m.name == resolvedBasePicker && m.parameterTypes.size == 1 && m.returnType == "V") {
                if (methodLocalCount(m) < 1) {
                    error("SyncGoogleAccountBaseView picker has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_microg_base_picker",
                    """
                    invoke-static/range {p0 .. p0}, $MICROG_HELPER->tryOpenDriveAccountPicker(Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :cont_microg_base_picker
                    return-void
                    """.trimIndent(),
                )
                hookedBasePicker = true
            } else if (m.name == resolvedOnActivityResult &&
                m.returnType == "V" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0].toString() == "I" &&
                m.parameterTypes[1].toString() == "I" &&
                m.parameterTypes[2].toString() == "Landroid/content/Intent;"
            ) {
                if (methodLocalCount(m) < 1) {
                    error("SyncGoogleAccountBaseView.onActivityResult has no local register")
                }
                m.addInstructions(
                    0,
                    """
                    const-string v0, "$resolvedRefreshName"
                    invoke-static {v0}, $MICROG_HELPER->setDriveRefreshMethodName(Ljava/lang/String;)V
                    invoke-static/range {p0 .. p3}, $MICROG_HELPER->prepareAndTrackAccountActivityResult(Ljava/lang/Object;IILandroid/content/Intent;)Landroid/content/Intent;
                    move-result-object p3
                    """.trimIndent(),
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $MICROG_HELPER->scheduleAccountRefreshExit()V",
                )
                hookedOnActivityResult = true
            }
        }
        if (hookedBasePicker == false) {
            error("SyncGoogleAccountBaseView picker hook failed")
        }
        if (hookedOnActivityResult == false) {
            error("SyncGoogleAccountBaseView.onActivityResult hook failed")
        }

        val manageMutable = mutableClassDefBy(MANAGE_ACCOUNT_VIEW_TYPE)
        var hookedInvalidateList = false
        for (m in manageMutable.methods) {
            if (AccessFlags.STATIC.isSet(m.accessFlags) == true || m.implementation == null) {
                continue
            }
            if (m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Ljava/lang/String;"
            ) {
                if (methodHasAllStrings(m, listOf("invalidateDataListGoogleAccount, selectedAccountParam=", "com.google")) == true &&
                    methodUsesFieldName(m, "sync_choose_account_option_add") == true
                ) {
                    if (methodLocalCount(m) < 1) {
                        error("ManageGoogleAccountView invalidate list method has no local register")
                    }
                    val invalidateMethodName = m.name
                    m.addInstructions(
                        0,
                        """
                        const-string v0, "$invalidateMethodName"
                        invoke-static {v0}, $MICROG_HELPER->setAccountListMethodName(Ljava/lang/String;)V
                        invoke-static/range {p0 .. p1}, $MICROG_HELPER->recordAccountListView(Ljava/lang/Object;Ljava/lang/String;)V
                        """.trimIndent(),
                    )
                    hookedInvalidateList = true
                }
            }
        }
        if (hookedInvalidateList == false) {
            error("ManageGoogleAccountView invalidate list method not found")
        }

        val launcherMutable = mutableClassDefBy(LAUNCHER_ACTIVITY_TYPE)
        var hookedLauncher = false
        for (m in launcherMutable.methods) {
            if (m.name == "onCreate" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0].toString() == "Landroid/os/Bundle;" &&
                m.implementation != null
            ) {
                m.addInstruction(
                    0,
                    "invoke-static/range {p0 .. p0}, $MICROG_HELPER->onLauncherCreatedEnter(Landroid/app/Activity;)V",
                )
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static {}, $MICROG_HELPER->onLauncherCreatedExit()V",
                )
                hookedLauncher = true
                break
            }
        }
        if (hookedLauncher == false) {
            error("ZaloLauncherActivity.onCreate(Bundle) not found")
        }

        if (mapsLoaderTargets.size == 1) {
            val loaderPair = mapsLoaderTargets[0]
            val loaderMutClass = mutableClassDefBy(loaderPair.first.type)
            for (m in loaderMutClass.methods) {
                if (m.name == loaderPair.second.name &&
                    m.returnType == loaderPair.second.returnType &&
                    m.parameterTypes == loaderPair.second.parameterTypes &&
                    m.implementation != null
                ) {
                    val insns = m.implementation!!.instructions.toList()
                    if (insns.isNotEmpty() == true) {
                        val first = insns[0]
                        if (first.opcode == Opcode.SGET_OBJECT && (first is ReferenceInstruction) == true) {
                            val cacheRef = first.reference
                            if ((cacheRef is FieldReference) == true &&
                                cacheRef.definingClass == m.definingClass &&
                                cacheRef.type == "Landroid/content/Context;"
                            ) {
                                val reg = (first as OneRegisterInstruction).registerA
                                var failIdx = -1
                                var storeCount = 0
                                var lastStoreIdx = -1
                                for (idx in 0 until insns.size) {
                                    val ins = insns[idx]
                                    if (failIdx < 0 && (ins is ReferenceInstruction) == true) {
                                        val sRef = ins.reference
                                        if ((sRef is StringReference) == true && sRef.string == MAPS_LOAD_FAILED) {
                                            failIdx = idx
                                        }
                                    }
                                    if (ins.opcode == Opcode.SPUT_OBJECT && (ins is ReferenceInstruction) == true) {
                                        val fRef = ins.reference
                                        if ((fRef is FieldReference) == true &&
                                            fRef.definingClass == cacheRef.definingClass &&
                                            fRef.name == cacheRef.name &&
                                            fRef.type == cacheRef.type
                                        ) {
                                            storeCount = storeCount + 1
                                            lastStoreIdx = idx
                                        }
                                    }
                                }
                                if (reg < 16 && storeCount == 1 && failIdx >= 0 && lastStoreIdx < failIdx) {
                                    val fieldText = "${cacheRef.definingClass}->${cacheRef.name}:${cacheRef.type}"
                                    m.addInstructionsWithLabels(
                                        0,
                                        """
                                        sget-object v$reg, $fieldText
                                        if-nez v$reg, :ht_maps_original
                                        invoke-static {p0}, $MAPS_MICROG_HELPER->getMapsContext(Landroid/content/Context;)Landroid/content/Context;
                                        move-result-object v$reg
                                        if-eqz v$reg, :ht_maps_original
                                        sput-object v$reg, $fieldText
                                        return-object v$reg
                                        """.trimIndent(),
                                        ExternalLabel("ht_maps_original", first),
                                    )
                                }
                            }
                        }
                    }
                    break
                }
            }
        }

        if (googleMapClasses.size == 1) {
            val mapDef = googleMapClasses[0]
            val mapMutClass = mutableClassDefBy(mapDef.type)
            var ctorCount = 0
            for (m in mapDef.methods) {
                if (m.name == "<init>") {
                    ctorCount = ctorCount + 1
                }
            }
            if (ctorCount == 1) {
                for (m in mapMutClass.methods) {
                    if (m.name == "<init>" &&
                        m.returnType == "V" &&
                        m.parameterTypes.size == 1 &&
                        m.implementation != null &&
                        m.implementation!!.tryBlocks.isEmpty() == true
                    ) {
                        val delegateType = m.parameterTypes[0].toString()
                        var isIInterface = false
                        var currType: String? = delegateType
                        while (currType != null && currType != "Ljava/lang/Object;") {
                            val currDef = classDefByOrNull(currType)
                            if (currDef == null) {
                                break
                            }
                            if (currDef.interfaces.contains("Landroid/os/IInterface;") == true) {
                                isIInterface = true
                                break
                            }
                            currType = currDef.superclass
                        }
                        if (isIInterface == true) {
                            val insns = m.implementation!!.instructions.toList()
                            var returnCount = 0
                            var returnIdx = -1
                            for (idx in 0 until insns.size) {
                                if (insns[idx].opcode == Opcode.RETURN_VOID) {
                                    returnCount = returnCount + 1
                                    returnIdx = idx
                                }
                            }
                            if (returnCount == 1 && returnIdx >= 0) {
                                m.addInstructions(
                                    returnIdx,
                                    "invoke-static {p1}, $MAPS_LOCATION_SOURCE->install(Ljava/lang/Object;)V",
                                )
                            }
                        }
                        break
                    }
                }
            }

            for (m in mapMutClass.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    m.returnType == "Landroid/location/Location;" &&
                    m.parameterTypes.isEmpty() == true &&
                    methodHasAllLiterals(m, listOf(0x17L)) == true &&
                    methodUsesFieldName(m, "CREATOR") == true &&
                    m.implementation != null
                ) {
                    val impl = m.implementation!!
                    val tryBlocks = impl.tryBlocks
                    if (tryBlocks.size == 1 &&
                        tryBlocks[0].exceptionHandler.exceptionType == "Landroid/os/RemoteException;" &&
                        impl.registerCount >= 1
                    ) {
                        val tryBlock = tryBlocks[0]
                        val handlerIdx = impl.instructions.size
                        m.addInstructions(
                            handlerIdx,
                            """
                            const/4 v0, 0x0
                            return-object v0
                            """.trimIndent(),
                        )
                        impl.addCatch(
                            "Ljava/lang/RuntimeException;",
                            tryBlock.start,
                            tryBlock.end,
                            impl.newLabelForIndex(handlerIdx),
                        )
                    }
                    break
                }
            }
        }
    }
}
