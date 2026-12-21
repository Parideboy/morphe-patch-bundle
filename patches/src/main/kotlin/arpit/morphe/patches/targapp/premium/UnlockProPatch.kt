package arpit.morphe.patches.targapp.premium

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import arpit.morphe.patches.targapp.shared.Constants.COMPATIBILITY_TARGAPP
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

/**
 * Entitlement identifiers the Dart side may look up in
 * `customerInfo.entitlements.active[...]`. The dashboard id is not visible from the
 * AOT snapshot (only the bare string `pro` appears), so the synthetic entitlement is
 * published under every plausible spelling. Extra keys are inert: Dart reads the map
 * by key, it never enumerates for validation.
 */
private val ENTITLEMENT_IDS = listOf("pro", "Pro", "PRO", "premium")

/**
 * Unlocks Targapp Pro.
 *
 * Targapp is Flutter; the Dart AOT snapshot in `libapp.so` cannot be patched by Morphe,
 * so the hook sits in the native layer instead: RevenueCat's `hybridcommon` bridge is
 * the only place where entitlement state crosses from Kotlin into Dart.
 * `PurchasesFlutterPlugin.getCustomerInfo()` -> `CustomerInfoMapperKt.mapAsync()` ->
 * `EntitlementInfosMapperKt.map(EntitlementInfos)`, whose result becomes
 * `customerInfo.entitlements` in Dart. Replacing that method with a synthetic active
 * entitlement makes every `entitlements.active` check in the app pass.
 *
 * Everything is local: RevenueCat serves the bridge from its on-device cache, no call
 * to the RevenueCat API is involved and Play Billing is untouched.
 *
 * Caveat: Targapp also mirrors its plan in a backend profile (`/api/v1`, plus promo
 * redemptions that grant "Pro 3 giorni"), and pro-only work such as AI report
 * compilation and revision lookups is executed server-side. Those keep returning the
 * free-tier answer — this patch unlocks the client-computed Pro surfaces (Pro badge,
 * paywall bypass, report customization, ad-free pacing), not the server payloads.
 *
 * Deliberately not patched: `CustomerInfo.getActiveSubscriptions()` and the
 * verification mode, so restore-purchases and the account screen stay truthful.
 */
@Suppress("unused")
val unlockProPatch = bytecodePatch(
    name = "Unlock Pro",
    description = "Reports an active RevenueCat entitlement to the Flutter layer, unlocking " +
        "the Pro surfaces the app computes on-device (Pro badge, paywall bypass, report " +
        "customization). Pro work executed by Targapp's backend (AI report compilation, " +
        "revision requests) still requires a real subscription.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_TARGAPP)

    execute {
        val legacyMapper = EntitlementsMapperFingerprint.matchOrNull()?.method
        if (legacyMapper != null) {
            injectEntitlementsMapper(legacyMapper)
            return@execute
        }

        val mapper = CustomerInfoMapFingerprint.matchOrNull()?.method
            ?: throw PatchException("RevenueCat CustomerInfo mapper not found")

        // 4.10.3+ inlines EntitlementInfosMapperKt.map into CustomerInfoMapperKt.map: swap the
        // map passed into the "entitlements" pair for a synthetic one right before it is built.
        // At that point v8/v10/v11/v12 are dead (rewritten before their next read), v0 holds the
        // CustomerInfo, and v2 is the map read by the `TuplesKt.to("entitlements", v2)` pair.
        val registerCount = mapper.implementation?.registerCount ?: 0
        check(registerCount >= 13) {
            "CustomerInfoMapperKt.map() has $registerCount registers; the patch " +
                "needs at least 13 to build the entitlement map."
        }
        val instructions = mapper.implementation!!.instructions
        val entitlementsIndex = instructions.indexOfFirst { insn ->
            (insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO) &&
                (insn as ReferenceInstruction).reference.let {
                    it is StringReference && it.string == "entitlements"
                }
        }
        check(entitlementsIndex >= 0) {
            "CustomerInfoMapperKt.map() has no \"entitlements\" string; fingerprint is stale."
        }

        val activeEntries = ENTITLEMENT_IDS.joinToString("\n") { id ->
            """
                const-string v10, "$id"
                invoke-interface {v11, v10, v8}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            """
        }

        mapper.addInstructions(
            entitlementsIndex,
            """
                new-instance v8, Ljava/util/HashMap;
                invoke-direct {v8}, Ljava/util/HashMap;-><init>()V

                const/4 v10, 0x1
                invoke-static {v10}, Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;
                move-result-object v11

                const-string v10, "identifier"
                const-string v12, "pro"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "isActive"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "willRenew"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "periodType"
                const-string v12, "NORMAL"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "latestPurchaseDate"
                const-string v12, "2026-01-01T00:00:00.000Z"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "originalPurchaseDate"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "store"
                const-string v12, "PLAY_STORE"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "productIdentifier"
                const-string v12, "org.jbarrel.targapp.pro"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "ownershipType"
                const-string v12, "PURCHASED"
                invoke-interface {v8, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const/4 v10, 0x0
                invoke-static {v10}, Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;
                move-result-object v11

                const-string v10, "isSandbox"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const/4 v11, 0x0
                const-string v10, "expirationDate"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                const-string v10, "productPlanIdentifier"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                const-string v10, "unsubscribeDetectedAt"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                const-string v10, "billingIssueDetectedAt"
                invoke-interface {v8, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                new-instance v11, Ljava/util/HashMap;
                invoke-direct {v11}, Ljava/util/HashMap;-><init>()V
                $activeEntries

                new-instance v2, Ljava/util/HashMap;
                invoke-direct {v2}, Ljava/util/HashMap;-><init>()V

                const-string v10, "active"
                invoke-interface {v2, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "all"
                invoke-interface {v2, v10, v11}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v10, "verification"
                const-string v12, "VERIFIED"
                invoke-interface {v2, v10, v12}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            """,
        )
    }
}

private fun injectEntitlementsMapper(mapper: app.morphe.patcher.util.proxy.mutableTypes.MutableMethod) {
        // The injected body uses v0–v3 plus the parameter register p0.
        val registerCount = mapper.implementation?.registerCount ?: 0
        check(registerCount >= 5) {
            "EntitlementInfosMapperKt.map() has $registerCount registers; the patch " +
                "needs at least 5 to build the entitlement map."
        }

        val idEntries = ENTITLEMENT_IDS.joinToString("\n") { id ->
            """
                const-string v0, "$id"
                invoke-interface {v2, v0, v1}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            """
        }

        mapper.addInstructions(
            0,
            """
                new-instance v1, Ljava/util/HashMap;
                invoke-direct {v1}, Ljava/util/HashMap;-><init>()V

                const/4 v3, 0x1
                invoke-static {v3}, Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;
                move-result-object v2

                const-string v0, "identifier"
                const-string v3, "pro"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "isActive"
                invoke-interface {v1, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "willRenew"
                invoke-interface {v1, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "periodType"
                const-string v3, "NORMAL"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "latestPurchaseDate"
                const-string v3, "2026-01-01T00:00:00.000Z"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "originalPurchaseDate"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "store"
                const-string v3, "PLAY_STORE"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "productIdentifier"
                const-string v3, "org.jbarrel.targapp.pro"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "ownershipType"
                const-string v3, "PURCHASED"
                invoke-interface {v1, v0, v3}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const/4 v3, 0x0
                invoke-static {v3}, Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;
                move-result-object v2
                const-string v0, "isSandbox"
                invoke-interface {v1, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "expirationDate"
                const-string v3, "productPlanIdentifier"
                const/4 v2, 0x0
                invoke-interface {v1, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                invoke-interface {v1, v3, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "unsubscribeDetectedAt"
                const-string v3, "billingIssueDetectedAt"
                invoke-interface {v1, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                invoke-interface {v1, v3, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                new-instance v2, Ljava/util/HashMap;
                invoke-direct {v2}, Ljava/util/HashMap;-><init>()V
                $idEntries

                new-instance p0, Ljava/util/HashMap;
                invoke-direct {p0}, Ljava/util/HashMap;-><init>()V

                const-string v0, "active"
                invoke-interface {p0, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "all"
                invoke-interface {p0, v0, v2}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                const-string v0, "verification"
                const-string v1, "VERIFIED"
                invoke-interface {p0, v0, v1}, Ljava/util/Map;->put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;

                return-object p0
            """,
        )
}
