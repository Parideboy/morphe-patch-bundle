# Tractive 26.52.0 (`com.tractive.android.gps`, versionCode 26520001)

Splits: `base.apk` + `split_config.arm64_v8a.apk` + `split_config.it.apk` +
`split_config.xxhdpi.apk`. The base APK holds the dexes and all code below.

## Unchanged from 26.50.0

The subscription state is still stored in Room and resolved through the same two lookup methods
in Kotlin metadata-preserved classes:

- `Subscription$Status$Companion.fromValue(String)` → forced to `Status.ACTIVE`; feeds
  `calculateDetailedSubscriptionState(...)` and every `instanceof SubscriptionStatus.Active` gate
  on the device (badge, history, fence, radar, activity, reactivation banners).
- `Subscription$PlanType$Companion.fromValue(String)` → forced to `PlanType.PREMIUM`.

## Moved anchor

The shared `switch`-driven Room cursor mapper that derives `isPremiumUser` from the
`number_of_premium_subscriptions` column was R8-renamed from `obfuscated/zge` (26.50.0) to
`obfuscated/gze` (26.52.0). Its relevant smali is still:

```smali
const-string p0, "number_of_premium_subscriptions"
invoke-static {p1, p0}, Lobfuscated/ts5;->L(Landroid/database/Cursor;Ljava/lang/String;)I
move-result p0
if-lez p0, :cond_10          # replaced by const/4 p0, 0x1
```

The fingerprint now matches the exact `const-string` literal instead of the R8 class name; the
SQL query in `obfuscated/tw9` only embeds the column name inside a longer `SELECT` string, so it
does not match the literal check.

## Activation paywall (issue #31)

After connecting to a tracker the app shows the plan picker ("Seleccionar plan de suscripción"):
it is the `UnifiedWebActivationFlow` WebView, whose URL is the remote setting `web_activation_url`
(default `https://tractive.com/activation/#/`, read in `obfuscated/qje.J()`).

The local decision that sends a tracker there starts from the server's per-tracker activation
answer, `GET …/tracker/<id>/activation-status` (`obfuscated/ewh.c`), parsed into the
metadata-preserved `com.tractive.android.network.responses.payment.TrackerPaymentActivationStatusResponse`:

```smali
.method public constructor <init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Boolean;)V
    .locals 0
    # p1 status (@tcb status), p2 model_number, p3 hw_edition,
    # p4 isAlreadyActivatedByMe (@tcb already_activated_by_me)
    invoke-virtual {p1}, Ljava/lang/Object;->getClass()Ljava/lang/Class;
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    iput-object p1, p0, …->a:Ljava/lang/String;
    iput-object p2, p0, …->b:Ljava/lang/String;
    iput-object p3, p0, …->c:Ljava/lang/String;
    iput-object p4, p0, …->d:Ljava/lang/Boolean;
    return-void
```

The activation flow (`obfuscated/zgh.a`, `sgh`, `u5h`) keeps trackers whose
`isAlreadyActivatedByMe` is not `Boolean.TRUE` (`u5h` case 12) with a status that is not
`SUBSCRIBED`, builds `NearbyActivatableTracker` and offers the "activate found tracker" CTA, which
opens the web activation page. The patch inserts two instructions at the top of the constructor:

```smali
const-string p1, "SUBSCRIBED"
sget-object p4, Ljava/lang/Boolean;->TRUE:Ljava/lang/Boolean;
```

so every response (Moshi adapter, `Parcel` creator, `copy`) reports the tracker as already
activated and the plan picker is not triggered. The class/method descriptor is unchanged between
26.50.0 and 26.52.0.

## Backend boundary

Plan selection / activation and live-tracking commands go through `my.tractive.com` or the
Tractive API (`RetroTrackerApi.Command.LIVE_TRACKING_START`). The `UnifiedWebActivationFlow`
WebView renders the server's plan page when the account has no active plan. The tracker hardware
ID (e.g. `LDJDKYDV`) is not a licence or activation code, and nothing local to the APK can grant a
server-side plan. The local premium patch therefore only unlocks device-computed surfaces; live
GPS tracking, activation and anything the backend authorises still follow the real account state.
