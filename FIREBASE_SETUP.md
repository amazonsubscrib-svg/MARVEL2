# MARVEL Firebase project connection

The Firebase Android configuration file has been added at `app/google-services.json`.
It identifies Firebase project `marvel-ae8c3` and Android package `com.marvel.khata`.

## Required Firebase Console steps
1. Open https://console.firebase.google.com/project/marvel-ae8c3/authentication
2. Choose Get started (if shown), open Sign-in method, enable **Phone**, and save.
3. In Authentication settings, set the SMS region policy to allow India (+91) for testing/your intended users.
4. Open https://console.firebase.google.com/project/marvel-ae8c3/firestore and create a Cloud Firestore database.
5. Publish the rules in `firebase/firestore.rules` from the Firestore Rules tab.
6. Test phone sign-in using your own phone. Firebase may require app verification and SMS quotas/charges apply.

## Security
Firestore records must be stored below `users/{Firebase Auth UID}/...`.
The supplied rules deny access unless a signed-in user accesses their own UID path.
Do not publish open rules. Do not share OTPs or service-account private keys.

## Build
Open the `MARVEL` folder in Android Studio and allow Gradle sync. The Google Services Gradle plugin reads `app/google-services.json`.

Note: Firebase project configuration and SDK dependencies are now connected in this source project. Phone OTP screens and live Firestore synchronization still need to be implemented and tested in the app before this can be called a completed cloud-enabled APK.
