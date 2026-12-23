package io.github.huutien113.patches.zalo.media

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllVoidReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val EXIF_HELPER = "Lio/github/huutien113/extension/zalo/media/ExifStripperHelper;"

private fun methodMatches(candidate: Method, target: Method): Boolean {
    if (candidate.name != target.name || candidate.returnType != target.returnType) {
        return false
    }
    val cParams = candidate.parameterTypes
    val tParams = target.parameterTypes
    if (cParams.size != tParams.size) {
        return false
    }
    for (i in 0 until cParams.size) {
        if (cParams[i].toString() != tParams[i].toString()) {
            return false
        }
    }
    return true
}

@Suppress("unused")
val stripExifPatch = bytecodePatch(
    name = "Strip EXIF metadata (lossless)",
    description = "Removes GPS, device, date, XMP, and MotionPhoto metadata before uploading chat photos without re-encoding.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("strip_exif_lossless")

        val exifStripTargets = ArrayList<Pair<ClassDef, Method>>()
        val uploadGateTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }
            for (m in classDef.methods) {
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf(
                            "GPSVersionID",
                            "GPSLatitude",
                            "GPSLongitude",
                            "DateTimeOriginal",
                            "SubSecTimeOriginal",
                        ),
                    ) == true
                ) {
                    exifStripTargets.add(classDef to m)
                }

                if (m.returnType == "V" &&
                    m.parameterTypes.size == 1 &&
                    methodHasAllStrings(
                        m,
                        listOf("UploadItem->cloneOrCompressChatPhoto \n", "_resized"),
                    ) == true
                ) {
                    uploadGateTargets.add(classDef to m)
                }
            }
        }

        if (exifStripTargets.size != 1) {
            error("StripExif expected 1 ExifInterface strip method, found ${exifStripTargets.size}")
        }
        val exifPair = exifStripTargets[0]
        val exifMutClass = mutableClassDefBy(exifPair.first)
        var exifHooked = false
        for (m in exifMutClass.methods) {
            if (methodMatches(m, exifPair.second) == true) {
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static/range {p0 .. p0}, $EXIF_HELPER->stripExifInterface(Ljava/lang/Object;)V",
                )
                exifHooked = true
                break
            }
        }
        if (exifHooked == false) {
            error("StripExif failed to hook ExifInterface strip method")
        }

        if (uploadGateTargets.size != 1) {
            error("StripExif expected 1 UploadItem gate method, found ${uploadGateTargets.size}")
        }
        val gatePair = uploadGateTargets[0]
        val gateMutClass = mutableClassDefBy(gatePair.first)
        var gateHooked = false
        for (m in gateMutClass.methods) {
            if (methodMatches(m, gatePair.second) == true) {
                val argReg = if (AccessFlags.STATIC.isSet(m.accessFlags) == true) {
                    "p0"
                } else {
                    "p1"
                }
                addBeforeAllVoidReturns(
                    m,
                    "invoke-static/range {$argReg .. $argReg}, $EXIF_HELPER->stripUploadItemFile(Ljava/lang/Object;)V",
                )
                gateHooked = true
                break
            }
        }
        if (gateHooked == false) {
            error("StripExif failed to hook UploadItem gate method")
        }
    }
}
