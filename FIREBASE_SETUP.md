# Optional Firebase configuration

OmniSovereign builds without `app/google-services.json`. Its free AI and local functionality do not require a Firebase project. Cloud account login, cloud history, Helios relay and watch synchronization require a real Firebase project; they are unavailable without one. No dummy project or credentials are substituted.

To enable them locally, register Android application ID `com.chemscanner.omnisovereign` in your own Firebase project, download the corresponding `google-services.json` into `app/`, and enable the required backend products and appropriate access rules there. The Google Services and Crashlytics Gradle plugins are only applied when this app-level configuration exists. Do not commit project-specific configuration. CI's default APK uses the unconfigured mode. The normal Android debug signing key is generated on clean builds; an existing root `debug.keystore` is honored.
