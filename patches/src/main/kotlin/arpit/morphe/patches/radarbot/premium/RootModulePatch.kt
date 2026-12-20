package arpit.morphe.patches.radarbot.premium

import app.morphe.patcher.patch.bytecodePatch
import arpit.morphe.patches.radarbot.shared.Constants.COMPATIBILITY_RADARBOT
import arpit.morphe.util.requireRootMount

/**
 * Radarbot cannot be unlocked from the APK: PairIP hashes `classes*.dex` natively and crashes
 * the process on any edited byte, and its VM has no seam (`libpairipcore+0x7c3bc`). Premium is
 * therefore granted on the data side by the root module shipped in this bundle,
 * `modules/radarbot-premium` (KernelSU/Magisk): it writes `PRO_UPGRADE_PREF_KEY` for
 * `pro_access` and re-keys the cached RevenueCat entitlement for `gold_access`/`truck_access`,
 * leaving the genuine Play-signed APK — and HERE's virtualised SDK — untouched.
 *
 * This entry exists so the requirement is visible in Manager: it changes nothing in the APK, and
 * only applies when the patched build is mounted by a root installer.
 */
@Suppress("unused")
val radarbotRootModulePatch = bytecodePatch(
    name = "Premium (root module)",
    description = "Radarbot is PairIP-protected: its dex hashes itself at runtime, so any APK edit " +
        "crashes and no bytecode unlock exists. Premium (pro, gold, truck) is delivered by the " +
        "root module `modules/radarbot-premium` of this bundle, which writes the app's own data. " +
        "Requires root and a mounted KernelSU/Magisk module — this patch leaves the APK untouched.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_RADARBOT)
    availability(requireRootMount)

    execute {
        // No APK transformation on purpose; see the class comment.
    }
}
