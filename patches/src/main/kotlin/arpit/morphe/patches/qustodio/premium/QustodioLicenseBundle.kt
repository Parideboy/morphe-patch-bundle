package arpit.morphe.patches.qustodio.premium

import app.morphe.patcher.patch.PatchException

/**
 * Patches Qustodio's React web bundle so the license payload is parsed as a Premium Complete
 * account.
 *
 * The app is a Cordova shell around a React app. Its entire client-side plan state comes from
 * `LicenseRecord.fromPayload(payload)` in `records/license.ts`: it maps the API response into an
 * Immutable record with `type`, `subtype`, `maxDevices`, `maxProfiles` and `endDate`, and every
 * local gate (feature blocks, upgrade prompts, device/profile limits, badges) reads that record.
 *
 * The bundle is minified, so the parser is located by the payload property sequence around
 * `subtype: <p>.licenseSubType, isEligibleForManualTrial: ...` rather than by the minified class
 * or function name. The parameter identifier is read off the `fromPayload` signature so the
 * injected override writes the actual payload variable. Every anchor is required to be unique;
 * anything else fails the patch instead of corrupting the bundle.
 */
internal class QustodioLicenseBundle(private val source: String) {
    private companion object {
        /** The tail of the license record literal; unique per bundle. */
        const val SUBTYPE_FIELD = ".licenseSubType,isEligibleForManualTrial"

        /** The minified `fromPayload` function prefix. */
        const val FROM_PAYLOAD = ".fromPayload=function("

        /** How far before the subtype field the parser signature may sit. */
        const val MAX_SIGNATURE_DISTANCE = 2000

        const val PREMIUM_SUBTYPE = "premium_complete"
        const val PREMIUM_TYPE = "LICENSE_PREMIUM"

        /** A valid non-expiring-ish date so date formatting never renders `Invalid date`. */
        const val FAR_FUTURE_DATE = "2099-12-31 23:59:59"

        const val UNLIMITED_LIMIT = 999
    }

    fun unlockPremium(): String {
        val fieldIndex = source.singleIndexOf(SUBTYPE_FIELD)
        val signatureStart = source.lastIndexOf(FROM_PAYLOAD, fieldIndex)
        if (signatureStart < 0 || fieldIndex - signatureStart > MAX_SIGNATURE_DISTANCE) {
            throw PatchException(
                "Qustodio license parser not found: the `$FROM_PAYLOAD` signature does not precede " +
                    "`$SUBTYPE_FIELD` in the web bundle.",
            )
        }

        val paramsStart = signatureStart + FROM_PAYLOAD.length
        val paramsEnd = source.indexOf(')', paramsStart)
        if (paramsEnd < 0 || paramsEnd - paramsStart > 64) {
            throw PatchException("Qustodio license parser has an unexpected signature near offset $signatureStart.")
        }
        val payload = source.substring(paramsStart, paramsEnd).trim()
        if (!payload.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) {
            throw PatchException(
                "Qustodio license parser parameter is not a plain identifier: `$payload`.",
            )
        }

        val bodyStart = source.indexOf('{', paramsEnd)
        if (bodyStart < 0 || bodyStart - paramsEnd > 8) {
            throw PatchException("Qustodio license parser has no function body near offset $paramsEnd.")
        }

        // Mutate the payload before `fromPayload` reads it. Writing the payload instead of replacing
        // the returned record keeps every non-plan field (id, affiliate, purchase, campaign) from
        // the backend response intact.
        val injection = buildString {
            append(payload).append('=').append(payload).append("||{};")
            append(payload).append(".type=\"").append(PREMIUM_TYPE).append("\";")
            append(payload).append(".trial=false;")
            append(payload).append(".licenseSubType=\"").append(PREMIUM_SUBTYPE).append("\";")
            append(payload).append(".maxDevices=").append(UNLIMITED_LIMIT).append(';')
            append(payload).append(".maxProfiles=").append(UNLIMITED_LIMIT).append(';')
            append(payload).append(".endDate=\"").append(FAR_FUTURE_DATE).append("\";")
            append(payload).append(".autorenewal=false;")
            append(payload).append(".conversionElementsVisibility=false;")
            append(payload).append(".isEligibleForManualTrial=false;")
        }

        val patched = source.substring(0, bodyStart + 1) +
            injection +
            source.substring(bodyStart + 1)

        // Guard against a no-op replacement (e.g. accidentally matched wrong function).
        if (patched == source ||
            patched.substring(0, bodyStart + 1 + injection.length) !=
            source.substring(0, bodyStart + 1) + injection
        ) {
            throw PatchException("Qustodio license parser injection did not apply.")
        }

        return patched
    }

    private fun String.singleIndexOf(needle: String): Int {
        var found = -1
        var from = 0
        while (true) {
            val at = indexOf(needle, from)
            if (at < 0) break
            if (found >= 0) {
                throw PatchException(
                    "Qustodio web bundle is ambiguous: `$needle` occurs more than once " +
                        "(offsets $found and $at).",
                )
            }
            found = at
            from = at + 1
        }
        if (found < 0) {
            throw PatchException(
                "Qustodio web bundle no longer matches this version: `$needle` is missing.",
            )
        }
        return found
    }
}
