package arpit.morphe.patches.radarbot.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    /**
     * Radarbot (`com.vialsoft.radarbot_free`) — speed camera / navigation app with
     * pro, gold and truck subscription tiers.
     *
     * The APK ships as a single base APK, but its dex is wrapped by PairIP: any edit to
     * classes*.dex fails the native integrity check at runtime, so this bundle carries no
     * bytecode patch for it. Premium comes from a root module instead.
     */
    val COMPATIBILITY_RADARBOT = Compatibility(
        name = "Radarbot",
        packageName = "com.vialsoft.radarbot_free",
        apkFileType = ApkFileType.APK,
        appIconColor = 0xE8452C,
        targets = listOf(
            AppTarget(
                version = "9.35.31",
            )
        )
    )
}
