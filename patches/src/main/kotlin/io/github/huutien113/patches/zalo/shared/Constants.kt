package io.github.huutien113.patches.zalo.shared

import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.SupportedAbi

object Constants {
    val COMPATIBILITY_ZALO = Compatibility(
        name = "Zalo",
        packageName = "com.zing.zalo",
        appIconColor = 0x0068FF,
        targets = listOf(
            AppTarget(
                version = "26.12.02",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261202903),
            ),
        ),
    )
}

