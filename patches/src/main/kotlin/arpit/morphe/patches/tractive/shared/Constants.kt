package arpit.morphe.patches.tractive.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    /**
     * Tractive (`com.tractive.android.gps`) — pet GPS tracker app with the "Tractive GPS"
     * subscription (BASIC / PREMIUM plans).
     *
     * Play distributes it as splits (base + `config.arm64_v8a` + `config.it` + `config.xxhdpi`),
     * so the bundle has to be patched as an APKS.
     */
    val COMPATIBILITY_TRACTIVE = Compatibility(
        name = "Tractive",
        packageName = "com.tractive.android.gps",
        apkFileType = ApkFileType.APKS,
        appIconColor = 0x0E7C6B,
        targets = listOf(
            AppTarget(
                // versionName of the 26.50.0 install (versionCode 26500002, targetSdk 36).
                version = "26.50.0"
            ),
            AppTarget(
                // versionName of the 26.52.0 bundle (versionCode 26520001, targetSdk 36).
                // The subscription mappers are unchanged; the R8-renamed premium-count cursor
                // mapper moved (zge -> gze), so its fingerprint now anchors on the column literal.
                version = "26.52.0"
            )
        )
    )
}
