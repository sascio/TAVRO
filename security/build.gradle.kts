// TAVRO :security — Android-only token cipher module (sascio).
//
// Why a separate module: TokenCipher is needed by both :app
// (PreferencesRepository) and :shared androidMain (KeystoreSecretStore /
// LegacySecretMigration, S3b). It cannot live in :shared yet (:app does not
// depend on :shared; shared still holds same-FQCN copies of :app/:core
// originals, so app -> shared would duplicate classes at dex time), and
// :shared must not depend on :core (same duplicate-FQCN copies, plus :core
// has no jvm target and drags its full Android dependency graph in).
// This module holds only TokenCipher (android.security + java.* only, zero
// dependencies) and is absorbed into :shared androidMain at combine time,
// when the duplicate originals are deleted and :app depends on :shared.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.tavro.security"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
