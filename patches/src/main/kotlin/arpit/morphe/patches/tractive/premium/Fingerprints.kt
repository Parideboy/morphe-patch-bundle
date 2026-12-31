package arpit.morphe.patches.tractive.premium

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

/**
 * Matches `Subscription$Status$Companion.fromValue(String)` — the only place the DB's
 * `subscription.status` string is turned into the sealed `Subscription.SubscriptionStatus`
 * the whole UI gates on.
 *
 * The app keeps the entitlement in its Room database (`subscription` table, written from the
 * backend sync) and reads it back through `calculateDetailedSubscriptionState(...)`, which starts
 * with this lookup:
 *
 * ```smali
 * .method public final fromValue(Ljava/lang/String;)L.../Subscription$Status;
 *     invoke-static {}, L.../Subscription$Status;->getEntries()Lobfuscated/n57;
 *     ... iterate, compare value ...
 * ```
 *
 * Every premium surface (`instanceof SubscriptionStatus.Active`, `isPaused`, the plan badge, the
 * live-tracking, history, fence and radar controllers) reads that sealed state, so forcing this
 * one lookup to `ACTIVE` covers all of them: `calculateDetailedSubscriptionState` then reaches its
 * `ACTIVE + no pause + no dunning` branch and returns `Active(validTo, validFrom)`.
 *
 * The class and method names survive R8 because the class is referenced by Kotlin's own metadata;
 * the descriptor is stated in full so a reshaped method fails the patch instead of silently
 * matching something else.
 */
object SubscriptionStatusFromValueFingerprint : Fingerprint(
    definingClass =
    "Lcom/tractive/android/common/data/models/subscription/Subscription\$Status\$Companion;",
    name = "fromValue",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "Lcom/tractive/android/common/data/models/subscription/Subscription\$Status;",
)

/**
 * Matches `Subscription$PlanType$Companion.fromValue(String)`.
 *
 * A second, independent gate: a handful of call sites compare the plan itself
 * (`plan_type_used` → `PlanType.PREMIUM`) rather than the status, which is how the app tells BASIC
 * from PREMIUM subscribers. Forcing the lookup to `PREMIUM` makes those sites treat the account as
 * the top plan.
 */
object SubscriptionPlanTypeFromValueFingerprint : Fingerprint(
    definingClass =
    "Lcom/tractive/android/common/data/models/subscription/Subscription\$PlanType\$Companion;",
    name = "fromValue",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "Lcom/tractive/android/common/data/models/subscription/Subscription\$PlanType;",
)

private fun Method.referencesString(value: String) =
    implementation?.instructions?.any { insn ->
        insn.opcode.let { it == Opcode.CONST_STRING || it == Opcode.CONST_STRING_JUMBO } &&
            (insn as ReferenceInstruction).reference.let { it is StringReference && it.string == value }
    } == true

/**
 * Matches the Room row mapper that derives `SubscriptionData.isPremiumUser`.
 *
 * The aggregate flag is computed in SQL, not from the subscription rows the app already holds:
 *
 * ```sql
 * (SELECT COUNT(*) FROM subscription
 *   WHERE subscription.plan_type_used = 'PREMIUM' AND subscription.status = 'ACTIVE')
 *   AS number_of_premium_subscriptions
 * ```
 *
 * and the cursor mapper turns it into a boolean with a single `> 0` branch. Anchored on the exact
 * const-string literal for the column name rather than on the R8 class name, which moves between
 * releases (`zge` in 26.50.0, `gze` in 26.52.0): the literal appears as its own const-string in
 * the mapper, while the long `SELECT …` query only embeds it inside a longer string.
 */
object PremiumSubscriptionCountFingerprint : Fingerprint(
    custom = { method, _ -> method.referencesString("number_of_premium_subscriptions") },
)

/**
 * Matches `TrackerPaymentActivationStatusResponse(String, String, String, Boolean)` — the
 * constructor of the server's per-tracker activation answer.
 *
 * ```java
 * TrackerPaymentActivationStatusResponse(
 *     String status,          // "ACTIVATING" | "ACTIVATE_FAILED" | "SUBSCRIBED"
 *     String modelNumber,
 *     String hwEdition,
 *     Boolean isAlreadyActivatedByMe,
 * )
 * ```
 *
 * The plan-selection screen ("Seleccionar plan de suscripción" in the bug report) is the web
 * activation page `https://tractive.com/activation/#/` the app opens when it finds a tracker it
 * has not activated yet. The activation flow asks `ewh.c(trackerId)` for this answer for every
 * tracker found over BLE and keeps the ones whose `already_activated_by_me` is not `true` with a
 * status other than `SUBSCRIBED` (`sgh`, `u5h` case 12 in 26.52.0). Forcing both fields in the
 * constructor covers the JSON adapter, the `Parcel` reader and `copy(...)` at once, so the app
 * treats the connected tracker as already activated instead of showing the plan picker.
 *
 * The class keeps its name because Moshi needs it at runtime; the descriptor is stated in full so
 * a reshaped response fails the patch instead of matching something else.
 */
object ActivationStatusResponseInitFingerprint : Fingerprint(
    definingClass =
    "Lcom/tractive/android/network/responses/payment/TrackerPaymentActivationStatusResponse;",
    name = "<init>",
    parameters = listOf(
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/lang/Boolean;",
    ),
    returnType = "V",
)
