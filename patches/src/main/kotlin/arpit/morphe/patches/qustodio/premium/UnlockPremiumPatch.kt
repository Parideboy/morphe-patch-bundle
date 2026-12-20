package arpit.morphe.patches.qustodio.premium

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.rawResourcePatch
import arpit.morphe.patches.qustodio.shared.COMPATIBILITY_QUSTODIO

/** The React entry bundle is content-hashed (`main.<hash>.js`) on every web build. */
private val MAIN_BUNDLE = Regex("""^assets/www/static/js/main\.[0-9a-f]+\.js$""")

/**
 * Unlocks Qustodio Premium.
 *
 * Qustodio is a Cordova/React hybrid: the native shell contains no plan logic, and the premium
 * gates live in `assets/www/static/js/main.<hash>.js`. The whole client plan state is built by
 * `LicenseRecord.fromPayload`, which maps the account license response into the record every
 * screen reads. The patch rewrites that parser to report the account as `premium_complete`
 * (`LICENSE_PREMIUM`), with high profile/device limits and a far-future expiry, so the app's
 * own gates pass:
 *
 * - feature blocks (`shouldBlockThisFeature`): AI-powered alerts, social monitoring,
 *   calls/messages rules, YouTube rules, games/apps time limits, saved-places alerts, routines;
 * - upgrade/paywall prompts, trial and free-plan top bars, and conversion elements;
 * - local device/profile limit modals and premium badges.
 *
 * Play Billing is not touched and no purchase is faked. Everything Qustodio's backend decides
 * for paying accounts — the real account plan, premium-only reports/data payloads, rule
 * execution and server limits — remains authoritative, and this patch does not change it.
 */
@Suppress("unused")
val unlockPremiumPatch = rawResourcePatch(
    name = "Unlock Premium",
    description = "Reports the account as Qustodio Premium Complete to the app's React bundle, " +
        "unlocking the premium surfaces the app decides on-device (upgrade/paywall prompts, " +
        "feature blocks for AI alerts, social monitoring, calls/messages, YouTube rules, app " +
        "time limits, saved-place alerts and routines, plus local device/profile limits and " +
        "badges). Data and actions Qustodio serves only to paid accounts from its backend can " +
        "still stay locked.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_QUSTODIO)

    execute {
        val bundles = listApkEntries("assets/www/static/js/")
            .filter { MAIN_BUNDLE.matches(it) }
        if (bundles.size != 1) {
            throw PatchException(
                "Expected exactly one web main bundle under assets/www/static/js/, found " +
                    (bundles.joinToString { it }.ifEmpty { "none" }) + ".",
            )
        }

        val bundlePath = bundles.single()
        val bundle = get(bundlePath)
        if (!bundle.exists()) {
            throw PatchException(
                "$bundlePath is missing from the APK. Apply this to the base APK of an installed " +
                    "Qustodio (the React bundle lives in the base APK; split configs never contain it).",
            )
        }

        val patched = QustodioLicenseBundle(bundle.readText(Charsets.UTF_8)).unlockPremium()
        bundle.writeText(patched, Charsets.UTF_8)
    }
}
