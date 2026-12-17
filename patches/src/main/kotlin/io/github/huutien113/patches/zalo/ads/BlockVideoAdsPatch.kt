package io.github.huutien113.patches.zalo.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addBeforeAllObjectReturns
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.methodUsesFieldDefiningClass

private const val ADS_NATIVE_CONFIG_TYPE = "Lcom/zing/zalo/shortvideo/domain/entity/ads/AdsNativeData\$Config;"
private const val COMPLEX_ADS_TYPE = "Lcom/zing/zalo/shortvideo/domain/entity/ads/ComplexAds;"

@Suppress("unused")
val blockVideoAdsPatch = bytecodePatch(
    name = "Block Zalo Video ads",
    description = "Blocks native overlay, outstream, deeplink, and Zinstant ads in Zalo Video.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch)
    extendWith("extensions/zalo.mpe")

    execute {
        val nativeOverlayTargets = ArrayList<Pair<ClassDef, Method>>()
        val outstreamModeTargets = ArrayList<Pair<ClassDef, Method>>()
        val outstreamLoadTargets = ArrayList<Pair<ClassDef, Method>>()
        val deeplinkTargets = ArrayList<Pair<ClassDef, Method>>()
        val zinstantTargets = ArrayList<Pair<ClassDef, Method>>()

        classDefForEach { classDef ->
            for (m in classDef.methods) {
                val params = m.parameterTypes
                if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 1 &&
                    params[0].toString() == "I" &&
                    methodUsesFieldDefiningClass(m, ADS_NATIVE_CONFIG_TYPE) == true
                ) {
                    nativeOverlayTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                    m.returnType == "I" &&
                    params.isEmpty() == true &&
                    methodHasAllStrings(m, listOf("outstream_ads_mode")) == true
                ) {
                    outstreamModeTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Ljava/lang/Object;" &&
                    params.size == 3 &&
                    methodHasAllStrings(m, listOf("OutAdsLoad")) == true
                ) {
                    outstreamLoadTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "Ljava/lang/Object;" &&
                    params.size == 1 &&
                    params[0].toString() == "Ljava/lang/Object;" &&
                    methodHasAllStrings(m, listOf("data")) == true &&
                    methodUsesFieldDefiningClass(m, COMPLEX_ADS_TYPE) == true
                ) {
                    deeplinkTargets.add(classDef to m)
                } else if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                    AccessFlags.FINAL.isSet(m.accessFlags) == true &&
                    AccessFlags.STATIC.isSet(m.accessFlags) == false &&
                    m.returnType == "V" &&
                    params.size == 2 &&
                    params[0].toString() != "J" &&
                    params[0].toString() != "D" &&
                    params[1].toString() != "J" &&
                    params[1].toString() != "D" &&
                    methodHasAllStrings(m, listOf("_useNativeZVideoAPI")) == true
                ) {
                    zinstantTargets.add(classDef to m)
                }
            }
        }

        if (nativeOverlayTargets.isEmpty() == true) {
            error("BlockVideoAds native overlay method not found")
        }
        if (outstreamModeTargets.isEmpty() == true) {
            error("BlockVideoAds outstream_ads_mode method not found")
        }
        if (outstreamLoadTargets.isEmpty() == true) {
            error("BlockVideoAds OutAdsLoad method not found")
        }
        if (deeplinkTargets.isEmpty() == true) {
            error("BlockVideoAds deeplink parser method not found")
        }
        if (zinstantTargets.isEmpty() == true) {
            error("BlockVideoAds Zinstant request method not found")
        }

        for (pair in nativeOverlayTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(0, "return-void")
                }
            }
        }

        for (pair in outstreamModeTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("OutstreamMode method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x0
                        return v0
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in outstreamLoadTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("OutstreamLoad method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        const/4 v0, 0x0
                        invoke-static {v0}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                        move-result-object v0
                        return-object v0
                        """.trimIndent(),
                    )
                }
            }
        }

        for (pair in deeplinkTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    m.addInstructions(
                        0,
                        "invoke-static/range {p1 .. p1}, $ADS_HELPER_CLASS->onVideoDeeplinkEnter(Ljava/lang/Object;)V",
                    )
                    addBeforeAllObjectReturns(m) { reg ->
                        if (reg > 255) {
                            error("Return register $reg exceeds 255 in ${m.definingClass}->${m.name}")
                        }
                        """
                        invoke-static/range {v$reg .. v$reg}, $ADS_HELPER_CLASS->onVideoDeeplinkExit(Ljava/lang/Object;)Ljava/lang/Object;
                        move-result-object v$reg
                        """.trimIndent()
                    }
                }
            }
        }

        for (pair in zinstantTargets) {
            val mutCls = mutableClassDefBy(pair.first)
            for (m in mutCls.methods) {
                if (methodMatchesSignature(m, pair.second) == true) {
                    if (methodLocalCount(m) < 1) {
                        error("VideoZinstant method ${m.definingClass}->${m.name} has fewer than 1 local register")
                    }
                    m.addInstructions(
                        0,
                        """
                        invoke-static/range {p1 .. p2}, $ADS_HELPER_CLASS->interceptVideoZinstant(Ljava/lang/Object;Ljava/lang/Object;)Z
                        move-result v0
                        if-eqz v0, :continue_video_zinstant
                        return-void
                        :continue_video_zinstant
                        """.trimIndent(),
                    )
                }
            }
        }
    }
}
