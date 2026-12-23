---
name: firebase-android
description: Firebase Android in Photobooth Studio (BoM 34.19.0, Java) — Auth, Firestore listeners, Storage, callable Cloud Functions (us-central1), security rules constraints, Room/SharedPreferences cache. Use when touching data/remote, data/repository, CoinManager, CloudFunctionHelper, shop/rewards/admin features, firestore.rules or storage.rules.
---

# Firebase Android (project: `firebase-bom:34.19.0`, google-services plugin 4.4.1)

Docs: firebase.google.com/docs/android/setup. BoM ≥ 34 contains **no KTX modules**; use the main artifacts (already Java-friendly). Don't add versions to individual Firebase artifacts; don't bump the BoM as part of an unrelated fix.

## Where things live
- `data/remote/FirebaseAuthHelper`, `FirestoreHelper` (incl. `listenUser`), `FirebaseStorageHelper`, `FeaturedService`
- `data/repository/AuthRepository` (session restore, Room cache), `PhotoRepository`, `ResourceRepository`
- `utils/CoinManager` (`observeUser`), `CloudFunctionHelper` (HTTPS OTP functions), `CallableFunctionsIntegrationTest` (manual, in main source set — not a unit test)
- Local: Room `AppDatabase` v5 (`fallbackToDestructiveMigration`, `exportSchema=false`), `SharedPrefManager` (session, settings: default camera, mirror selfie, haptics, output quality)
- Backend: `functions/` (Node): `index.js` = HTTP OTP functions (`sendOtpEmail`, `verifyAndResetPassword`); callables (in `coin.js`, `admin.js`, `featured.js`, `guest.js`) in `us-central1`, e.g. `purchaseFrame`, `purchaseSticker`, `claimDailyReward`, `adminAddCoins`, `adminSetUserVip`, `adminSetUserLocked`

## Rules that must stay true
- Client never writes `coins`, `vip`, `locked`, `role` — only callables do (enforced by `firestore.rules`). Members may edit only `name`.
- `reward_claims`, `otp_codes`, `guest_temp_photos`: no client writes.
- Storage: `photos/{uid}/` owner only, < 15 MB.
- Call functions with `FirebaseFunctions.getInstance("us-central1").getHttpsCallable(name).call(data)`; handle `FirebaseFunctionsException.getCode()`.

## Listener lifecycle
- `addSnapshotListener` returns `ListenerRegistration`: register in `onStart`, `remove()` + null in `onStop` (Activity) / check `isAdded()` (Fragment).
- Callbacks arrive on the main thread; still guard `isFinishing()/isDestroyed()`.
- Don't do client-side coin arithmetic for display; show the snapshot value.

## Security / privacy
- Never commit or log API keys, service accounts, OTPs, passwords, user emails. `google-services.json` config is expected; don't print it.
- Don't request extra Firebase/GitHub permissions or run `firebase deploy` without the user asking.

## Test checklist
- [ ] Camera/editor changes don't touch Firebase classes (diff check)
- [ ] Guest flow works signed-out (EditorActivity `loadCurrentUser` with null uid)
- [ ] Shop balance updates live after purchase / daily reward (device)
- [ ] Rules unchanged unless the task is about rules; if changed, test with the emulator (`firebase emulators:start`)
