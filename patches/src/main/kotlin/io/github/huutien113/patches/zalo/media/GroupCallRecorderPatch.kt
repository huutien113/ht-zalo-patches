package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val GROUP_CALL_RECORDER = "Lio/github/huutien113/extension/zalo/media/GroupCallRecorder;"
private const val GROUP_CALLBACK_BASE = "Lcom/vng/zing/vn/zrtc/GroupCallback;"
private const val GROUP_FLAG = "Lf9t;->B:Z"
private const val VOICE_ENGINE = "Lorg/webrtc/voiceengine"
private const val AUDIO_MANAGER = "$VOICE_ENGINE/WebRtcAudioManager;"
private const val AUDIO_UTILS = "$VOICE_ENGINE/WebRtcAudioUtils;"
private const val AUDIO_TRACK = "$VOICE_ENGINE/WebRtcAudioTrack;"
private const val AUDIO_RECORD = "$VOICE_ENGINE/WebRtcAudioRecord;"
private const val AUDIO_TRACK_THREAD = "$VOICE_ENGINE/WebRtcAudioTrack\$AudioTrackThread;"
private const val AUDIO_RECORD_THREAD = "$VOICE_ENGINE/WebRtcAudioRecord\$AudioRecordThread;"
private const val BYTE_BUFFER = "Ljava/nio/ByteBuffer;"

private fun findMethod(clsType: String, name: String, params: List<String>, returnType: String): MutableMethod? {
    val cls = classDefByOrNull(clsType)
    if (cls == null) {
        return null
    }
    val mutCls = mutableClassDefBy(cls)
    for (m in mutCls.methods) {
        if (m.name == name && m.returnType == returnType && m.implementation != null) {
            if (m.parameterTypes.size == params.size) {
                var matched = true
                for (i in 0 until params.size) {
                    if (m.parameterTypes[i].toString() != params[i]) {
                        matched = false
                        break
                    }
                }
                if (matched == true) {
                    return m
                }
            }
        }
    }
    return null
}

private fun findSingleInvokeIndex(method: MutableMethod, definingClass: String, name: String): Int {
    val instructions = method.implementation!!.instructions.toList()
    var foundIndex = -1
    var count = 0
    for (i in 0 until instructions.size) {
        val insn = instructions[i]
        if (insn is ReferenceInstruction) {
            val ref = insn.reference
            if (ref is MethodReference && ref.definingClass == definingClass && ref.name == name) {
                foundIndex = i
                count = count + 1
            }
        }
    }
    if (count != 1) {
        return -1
    }
    return foundIndex
}

@Suppress("unused")
val groupCallRecorderPatch = bytecodePatch(
    name = "Group call recorder",
    description = "Automatically records group calls by tapping WebRTC Java audio streams.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("group_call_recording")

        val lowLatency = findMethod(AUDIO_MANAGER, "isLowLatencyOutputSupported", emptyList(), "Z")
        if (lowLatency != null && lowLatency.implementation!!.registerCount >= 2) {
            lowLatency.addInstructionsWithLabels(
                0,
                """
                    sget-boolean v0, $GROUP_FLAG
                    invoke-static {v0}, $GROUP_CALL_RECORDER->forceJavaAudio(Z)Z
                    move-result v0
                    if-eqz v0, :ht_low_latency_orig
                    const/4 v0, 0x0
                    return v0
                """.trimIndent(),
                ExternalLabel("ht_low_latency_orig", lowLatency.getInstruction(0)),
            )
        }

        val openSlBlacklist = findMethod(AUDIO_UTILS, "deviceIsBlacklistedForOpenSLESUsage", emptyList(), "Z")
        if (openSlBlacklist != null && openSlBlacklist.implementation!!.registerCount >= 1) {
            openSlBlacklist.addInstructionsWithLabels(
                0,
                """
                    sget-boolean v0, $GROUP_FLAG
                    invoke-static {v0}, $GROUP_CALL_RECORDER->forceJavaAudio(Z)Z
                    move-result v0
                    if-eqz v0, :ht_opensl_orig
                    const/4 v0, 0x1
                    return v0
                """.trimIndent(),
                ExternalLabel("ht_opensl_orig", openSlBlacklist.getInstruction(0)),
            )
        }

        val playoutInit = findMethod(AUDIO_TRACK, "initPlayout", listOf("I", "I"), "V")
        if (playoutInit != null && playoutInit.implementation!!.registerCount - 1 < 16) {
            playoutInit.addInstruction(
                0,
                "invoke-static {p1, p2}, $GROUP_CALL_RECORDER->onPlayoutInit(II)V",
            )
        }

        val recordInit = findMethod(AUDIO_RECORD, "initRecording", listOf("I", "I", "I"), "I")
        if (recordInit != null && recordInit.implementation!!.registerCount - 2 < 16) {
            recordInit.addInstruction(
                0,
                "invoke-static {p1, p2}, $GROUP_CALL_RECORDER->onRecordInit(II)V",
            )
        }

        val playoutStop = findMethod(AUDIO_TRACK, "stopPlayout", emptyList(), "Z")
        if (playoutStop != null) {
            playoutStop.addInstruction(
                0,
                "invoke-static {}, $GROUP_CALL_RECORDER->onPlayoutStop()V",
            )
        }

        val recordStop = findMethod(AUDIO_RECORD, "stopRecording", emptyList(), "Z")
        if (recordStop != null) {
            recordStop.addInstruction(
                0,
                "invoke-static {}, $GROUP_CALL_RECORDER->onRecordStop()V",
            )
        }

        val trackRun = findMethod(AUDIO_TRACK_THREAD, "run", emptyList(), "V")
        if (trackRun != null) {
            val playoutIndex = findSingleInvokeIndex(trackRun, AUDIO_TRACK, "nativeGetPlayoutData")
            if (playoutIndex >= 0) {
                val playoutInsn = trackRun.getInstruction(playoutIndex) as FiveRegisterInstruction
                val trackReg = playoutInsn.registerC
                val capacityReg = playoutInsn.registerD
                val scratchReg = playoutInsn.registerE
                if (playoutInsn.registerCount == 4 &&
                    trackReg < 16 &&
                    capacityReg < 16 &&
                    scratchReg < 16 &&
                    scratchReg != trackReg &&
                    scratchReg != capacityReg
                ) {
                    trackRun.addInstructions(
                        playoutIndex + 1,
                        """
                            iget-object v$scratchReg, v$trackReg, $AUDIO_TRACK->byteBuffer:$BYTE_BUFFER
                            invoke-static {v$scratchReg, v$capacityReg}, $GROUP_CALL_RECORDER->onPlayout(${BYTE_BUFFER}I)V
                        """.trimIndent(),
                    )
                }
            }
        }

        val recordRun = findMethod(AUDIO_RECORD_THREAD, "run", emptyList(), "V")
        if (recordRun != null) {
            val recordedIndex = findSingleInvokeIndex(recordRun, AUDIO_RECORD, "nativeDataIsRecorded")
            if (recordedIndex >= 1) {
                val recordedInsn = recordRun.getInstruction(recordedIndex) as FiveRegisterInstruction
                val prevInsn = recordRun.getInstruction(recordedIndex - 1)
                if (recordedInsn.registerCount == 4 && prevInsn.opcode == Opcode.IGET_WIDE) {
                    val nativeField = prevInsn as TwoRegisterInstruction
                    val ref = (prevInsn as ReferenceInstruction).reference as FieldReference
                    val recordReg = recordedInsn.registerC
                    val bytesReg = recordedInsn.registerD
                    val scratchReg = (nativeField as OneRegisterInstruction).registerA
                    if (ref.name == "nativeAudioRecord" &&
                        recordReg < 16 &&
                        bytesReg < 16 &&
                        scratchReg < 16 &&
                        scratchReg != recordReg &&
                        scratchReg != bytesReg
                    ) {
                        recordRun.addInstructions(
                            recordedIndex - 1,
                            """
                                iget-object v$scratchReg, v$recordReg, $AUDIO_RECORD->byteBuffer:$BYTE_BUFFER
                                invoke-static {v$scratchReg, v$bytesReg}, $GROUP_CALL_RECORDER->onRecorded(${BYTE_BUFFER}I)V
                            """.trimIndent(),
                        )
                    }
                }
            }
        }

        val callbackClasses = ArrayList<ClassDef>()
        classDefForEach { classDef ->
            if (classDef.superclass == GROUP_CALLBACK_BASE) {
                callbackClasses.add(classDef)
            }
        }

        for (cls in callbackClasses) {
            val mutCls = mutableClassDefBy(cls)
            for (m in mutCls.methods) {
                if (m.implementation == null) {
                    continue
                }
                if (m.name == "onCallConfirmed" && m.returnType == "V" && m.parameterTypes.isEmpty() == true) {
                    m.addInstruction(
                        0,
                        "invoke-static {}, $GROUP_CALL_RECORDER->onGroupConnected()V",
                    )
                } else if (m.name == "onCallJoinMeetingSuccess" && m.returnType == "V" && m.parameterTypes.size == 4) {
                    m.addInstruction(
                        0,
                        "invoke-static {}, $GROUP_CALL_RECORDER->onGroupConnected()V",
                    )
                } else if (m.name == "onCallEnd" && m.returnType == "V" && m.parameterTypes.isEmpty() == true) {
                    m.addInstruction(
                        0,
                        "invoke-static {}, $GROUP_CALL_RECORDER->onGroupCallEnd()V",
                    )
                }
            }
        }
    }
}
