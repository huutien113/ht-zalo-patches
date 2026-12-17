package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.activityResultHookPatch
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.descriptorToClassName
import io.github.huutien113.patches.zalo.shared.injectSettingsMeta
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.peerJniHookPatch
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val MAIN_APPLICATION_TYPE = "Lcom/zing/zalo/MainApplication;"
private const val CALL_CALLBACK_TYPE = "Lcom/vng/zing/vn/zrtc/CallCallback;"
private const val CALL_RECORDER_HELPER = "Lio/github/huutien113/extension/zalo/media/CallRecorderHelper;"

@Suppress("unused")
val callRecorderPatch = bytecodePatch(
    name = "Call recorder",
    description = "Automatically records 1-1 voice and video calls using Zalo's native recorder.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch, peerJniHookPatch, activityResultHookPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("call_recorder")

        val mainAppMutable = mutableClassDefBy(MAIN_APPLICATION_TYPE)
        var appOnCreateHooked = false
        for (m in mainAppMutable.methods) {
            if (m.name == "onCreate" &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstruction(
                    0,
                    "invoke-static/range {p0 .. p0}, $CALL_RECORDER_HELPER->init(Landroid/content/Context;)V",
                )
                appOnCreateHooked = true
                break
            }
        }
        if (appOnCreateHooked == false) {
            error("CallRecorder MainApplication.onCreate()V not found")
        }

        val callbackClasses = ArrayList<ClassDef>()
        classDefForEach { classDef ->
            if (classDef.superclass == CALL_CALLBACK_TYPE) {
                callbackClasses.add(classDef)
            }
        }
        if (callbackClasses.isEmpty() == true) {
            error("CallRecorder no CallCallback subclasses found")
        }

        var onCallStateHooked = 0
        var voipCallbackClass: ClassDef? = null
        for (cls in callbackClasses) {
            val mutCls = mutableClassDefBy(cls)
            for (m in mutCls.methods) {
                if (m.name == "onCallState" &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0].toString() == "I" &&
                    m.implementation != null
                ) {
                    if (voipCallbackClass == null && methodHasAllStrings(m, listOf("ZaloVoipCallback")) == true) {
                        voipCallbackClass = cls
                    }
                    m.addInstruction(
                        0,
                        "invoke-static/range {p0 .. p1}, $CALL_RECORDER_HELPER->onCallbackCallStateEnter(Ljava/lang/Object;I)V",
                    )
                    addBeforeAllVoidReturns(
                        m,
                        "invoke-static {}, $CALL_RECORDER_HELPER->onCallbackCallStateExit()V",
                    )
                    onCallStateHooked = onCallStateHooked + 1
                }
            }
        }
        if (onCallStateHooked == 0) {
            error("CallRecorder CallCallback.onCallState(I)V not found")
        }

        if (voipCallbackClass != null) {
            var getInstanceMethodName: String? = null
            var getInfoMethodName: String? = null
            var infoClassType: String? = null
            for (m in voipCallbackClass!!.methods) {
                if (AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.parameterTypes.isEmpty() == true &&
                    m.returnType == voipCallbackClass!!.type
                ) {
                    getInstanceMethodName = m.name
                } else if (AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    m.parameterTypes.isEmpty() == true &&
                    m.returnType.startsWith("L") == true &&
                    m.returnType.endsWith(";") == true &&
                    m.returnType != "Ljava/lang/String;"
                ) {
                    val candidateDef = classDefByOrNull(m.returnType)
                    if (candidateDef != null) {
                        var hasContextIntString = false
                        for (im in candidateDef.methods) {
                            if (im.returnType == "Ljava/lang/String;" &&
                                im.parameterTypes.size == 2 &&
                                im.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                                im.parameterTypes[1].toString() == "I"
                            ) {
                                hasContextIntString = true
                                break
                            }
                        }
                        if (hasContextIntString == true) {
                            getInfoMethodName = m.name
                            infoClassType = m.returnType
                        }
                    }
                }
            }

            if (getInstanceMethodName != null && getInfoMethodName != null && infoClassType != null) {
                injectSettingsMeta("callRecorderVoipClass", descriptorToClassName(voipCallbackClass!!.type))
                injectSettingsMeta("callRecorderGetInstanceMethod", getInstanceMethodName!!)
                injectSettingsMeta("callRecorderGetInfoMethod", getInfoMethodName!!)

                val infoClassDef = classDefByOrNull(infoClassType!!)
                if (infoClassDef != null) {
                    var getNameMethodName: String? = null
                    for (im in infoClassDef.methods) {
                        if (im.returnType == "Ljava/lang/String;" &&
                            im.parameterTypes.size == 2 &&
                            im.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                            im.parameterTypes[1].toString() == "I" &&
                            im.implementation != null
                        ) {
                            for (insn in im.implementation!!.instructions) {
                                if ((insn is ReferenceInstruction) == false) {
                                    continue
                                }
                                val ref = insn.reference
                                if ((ref is MethodReference) == true &&
                                    ref.definingClass == infoClassType &&
                                    ref.parameterTypes.isEmpty() == true &&
                                    ref.returnType == "Ljava/lang/String;"
                                ) {
                                    getNameMethodName = ref.name
                                    break
                                }
                            }
                            if (getNameMethodName != null) {
                                break
                            }
                        }
                    }
                    if (getNameMethodName != null) {
                        injectSettingsMeta("callRecorderGetNameMethod", getNameMethodName!!)
                    }
                }
            }
        }
    }
}
