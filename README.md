# MyPay for Android

MyPay is a native Android application built with Kotlin and Jetpack Compose. It includes local account flows, an encrypted persistent sign-in session, Credential Manager password support, a personal QR identity, camera QR scanning, recipient review, transaction history, profile settings, and device biometric authentication.

> **Payments are not enabled.** This source does not initiate UPI payments or bank transfers, create payment-success records, or collect UPI PINs/OTPs. A UPI provider adapter remains unavailable until an eligible adult/business completes provider onboarding, approvals, security review, and production integration.

## Requirements

- Android Studio (current stable) or JDK 17 with Android SDK Platform 35 and Build Tools 35.0.0.
- Android 8.0 (API 26) or newer for local builds.

## Build and test

From the repository root:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected device with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs the unit tests and Android debug build on pushes and pull requests. A successful workflow publishes the debug APK as the `mypay-debug-apk` artifact.

## Included flows

- **Registration and sign-in:** Accounts are stored locally for development. Passwords are salted and derived with PBKDF2-HMAC-SHA256; the app never stores the original password. Credential Manager can save and retrieve passwords. The session identifier is encrypted with an Android Keystore AES-GCM key.
- **Dashboard and identity QR:** The balance remains unavailable because no bank provider is connected. Each account gets a unique MyPay recipient ID. Its QR uses the app-specific `mypay://recipient/...` scheme and is not a UPI payment QR.
- **QR scanner and recipient review:** CameraX and ML Kit recognize QR codes; recipient lookup is local to this development install. A production backend identity service is needed for cross-device recipient identification. The payment confirmation action remains disabled.
- **History and bank linking:** Room tables and repository interfaces establish the local transaction/bank-link data model. The history is empty until a real authorized integration records provider-confirmed activity.
- **Biometrics:** The profile offers Android biometric or device-credential authentication through `BiometricPrompt`.

## Production backend and payment integration

The local account flow is a development-only foundation, **not a production authentication or financial identity system**. Production deployments must replace it with a trusted backend for registration, authentication, account recovery, authorization, and server-side transaction records; add transport authentication, abuse controls, privacy/retention policies, monitoring, and a threat model. Do not place provider secrets in the Android app.

`AuthorizedUpiProvider` and `BankAccountLinkProvider` define the provider boundary. `PaymentCoordinator` and `BankLinkCoordinator` reject operations when there is no onboarding-approved adapter. The app constructs the payment coordinator with no provider and the UI does not offer an enabled payment action. Integrate only an authorized Indian UPI provider after its onboarding/approvals and required compliance work are complete. Payment authorization must be delegated to the approved provider; MyPay must never request or handle a UPI PIN or OTP. Do not mark a payment successful unless the provider/backend confirms it.

## Security notes

- No API keys, provider credentials, or backend secrets are included.
- Cleartext network traffic is disabled.
- `allowBackup` is disabled to avoid exporting local account/session data.
- The local Room database and local-password flow are for development; production data and identity decisions must be server-authoritative and protected using an approved storage/authentication design.
- The project has not been provider-onboarded or approved to move money.

## Test coverage

Unit tests check password hash verification and confirm the coordinator refuses payment when no provider is configured. Hardware camera/biometric flows require a physical or appropriately configured Android device; provider flows are intentionally unavailable.
