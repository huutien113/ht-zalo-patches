package io.github.huutien113.patches.zalo.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val FEED_FILTER_HELPER = "Lio/github/huutien113/extension/zalo/ads/FeedFilterHelper;"
private const val ARRAY_LIST_TYPE = "Ljava/util/ArrayList;"
private const val LIST_TYPE = "Ljava/util/List;"
private const val TIMELINE_VIEW_TYPE = "Lcom/zing/zalo/social/presentation/timeline/view/TimelineView;"

private data class FeedListTarget(
    val classDef: ClassDef,
    val method: Method,
    val insertionIndex: Int,
    val listRegister: Int,
)

@Suppress("unused")
val hideZaloVideoInFeedPatch = bytecodePatch(
    name = "Hide Zalo Video in feed",
    description = "Hides the Zalo Video tray shown between posts in the Newsfeed.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("hide_feed_zalo_video")

        val targets = ArrayList<FeedListTarget>()
        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            if (type.startsWith("Lorg/lsposed/hiddenapibypass/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.ABSTRACT.isSet(m.accessFlags) == true) {
                    continue
                }
                val impl = m.implementation
                if (impl == null) {
                    continue
                }
                val insns = impl.instructions.toList()
                for (index in 0 until insns.size - 3) {
                    val i0 = insns[index]
                    val i1 = insns[index + 1]
                    val i2 = insns[index + 2]
                    val i3 = insns[index + 3]
                    if (i0.opcode != Opcode.NEW_INSTANCE) {
                        continue
                    }
                    if ((i0 is ReferenceInstruction) == false || i0.reference.toString() != ARRAY_LIST_TYPE) {
                        continue
                    }
                    if (i1.opcode != Opcode.INVOKE_DIRECT || (i1 is ReferenceInstruction) == false) {
                        continue
                    }
                    val initRef = i1.reference
                    if ((initRef is MethodReference) == false) {
                        continue
                    }
                    if (initRef.definingClass != ARRAY_LIST_TYPE || initRef.name != "<init>") {
                        continue
                    }
                    if (initRef.parameterTypes.size != 1 || initRef.parameterTypes[0].toString() != "Ljava/util/Collection;") {
                        continue
                    }
                    if (i2.opcode != Opcode.IPUT_OBJECT || (i2 is ReferenceInstruction) == false) {
                        continue
                    }
                    val fieldRef = i2.reference
                    if ((fieldRef is FieldReference) == false || fieldRef.type != ARRAY_LIST_TYPE) {
                        continue
                    }
                    if (i3.opcode != Opcode.MONITOR_EXIT) {
                        continue
                    }
                    if ((i1 is FiveRegisterInstruction) == false || i1.registerCount != 2) {
                        continue
                    }
                    val listReg = i1.registerD
                    if (listReg >= 16) {
                        continue
                    }
                    var hasTimelineCast = false
                    var hasListCast = false
                    for (prevIdx in 0 until index) {
                        val prev = insns[prevIdx]
                        if (prev.opcode == Opcode.CHECK_CAST && (prev is ReferenceInstruction) == true) {
                            val refStr = prev.reference.toString()
                            if (refStr == TIMELINE_VIEW_TYPE) {
                                hasTimelineCast = true
                            }
                            if (refStr == LIST_TYPE && (prev is OneRegisterInstruction) == true && prev.registerA == listReg) {
                                hasListCast = true
                            }
                        }
                    }
                    if (hasTimelineCast == true && hasListCast == true) {
                        targets.add(FeedListTarget(classDef, m, index, listReg))
                    }
                }
            }
        }

        if (targets.size != 1) {
            error("HideZaloVideoInFeed expected 1 feed list update, found ${targets.size}")
        }
        val target = targets[0]
        val mutClass = mutableClassDefBy(target.classDef)
        var hooked = false
        for (m in mutClass.methods) {
            if (methodMatchesSignature(m, target.method) == true) {
                m.addInstructions(
                    target.insertionIndex,
                    """
                    invoke-static {v${target.listRegister}}, $FEED_FILTER_HELPER->filterFeedItems(Ljava/util/List;)Ljava/util/List;
                    move-result-object v${target.listRegister}
                    """.trimIndent(),
                )
                hooked = true
                break
            }
        }
        if (hooked == false) {
            error("HideZaloVideoInFeed failed to hook feed list update")
        }
    }
}
