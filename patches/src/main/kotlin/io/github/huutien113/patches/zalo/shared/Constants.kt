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
                version = "26.09.01",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 260901903),
            ),
            AppTarget(
                version = "26.10.01",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261001905),
            ),
            AppTarget(
                version = "26.10.02",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261002901),
            ),
            AppTarget(
                version = "26.11.01",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261101901),
            ),
            AppTarget(
                version = "26.11.02",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261102901),
            ),
            AppTarget(
                version = "26.12.01",
                versionCodes = mapOf(SupportedAbi.ARM64_V8A to 261201901),
            ),
        ),
    )
}

