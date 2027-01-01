/**
 * The version a build falls back to when gradle.properties is unreadable.
 *
 * Mirrors the `anisequelVersion*` entries there. Gradle evaluates project
 * properties before this file's own body runs, so the values cannot be read
 * from gradle.properties here - they are asserted to match by
 * `VersionBaselineTest`, which is what keeps the two copies honest.
 */
val BASELINE_VERSION_NAME = "3.7.8"
val BASELINE_VERSION_CODE = 1448

/**
 * The two shipped identities.
 *
 * The stable ID is the one every existing install answers to and is also the
 * updater's package check. Beta is a separate installable app so both can sit
 * on one phone without fighting over data or signing keys. The build stays
 * stable unless `-PanisequelBeta=true` is passed explicitly; `false`, a typo
 * or an absent property all take the stable path.
 */
val STABLE_APPLICATION_ID = "com.aistudio.anisequel.app"
val BETA_APPLICATION_ID = "com.orintarotsumugi.anisequel.beta"
val STABLE_APP_LABEL = "AniSequel"
val BETA_APP_LABEL = "AniSequel Beta"
val isBeta = project.findProperty("anisequelBeta")?.toString() == "true"

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  // The Kotlin package. This used to be `com.example`, the Android Studio
  // default, which said nothing about who wrote the code.
  //
  // It is NOT the app's identity and does not have to match `applicationId`
  // below - see that comment for why those two are deliberately different.
  namespace = "com.anisequel"
  // 37.1, because the Compose 1.13 line requires it: `composeBom` 2026.12.00
  // resolves Compose UI/tooling/preview 1.13.1, and AAR metadata checking fails
  // the build below API 37.1. The floor moved twice before this - 36.1 was the
  // last version the previous pins accepted, then 37.0 for Compose 1.12 - and
  // this is the only reason it moved again.
  //
  // `targetSdk` stays at 36 on purpose. Compiling against an API and opting into
  // its runtime behaviour changes are separate decisions, and the second one
  // needs the Android 17 behaviour review that this change does not make.
  compileSdk {
    version = release(37) {
      minorApiLevel = 1
    }
  }

  sourceSets {
    getByName("main") {
      val gifFolder = rootProject.file("gif -for pull to refresh customs")
      if (gifFolder.isDirectory) {
        assets.directories.add(gifFolder.absolutePath)
      }
    }
  }

  defaultConfig {
    // The identity every installed copy already answers to, and the one the
    // in-app updater checks a downloaded APK against.
    //
    // `aistudio` in it is the Google AI Studio repository template this project
    // was started from, and it is ugly. **It cannot be changed.** Android
    // identifies an app by `applicationId`, so editing this makes the next
    // release a different app: every existing install would reject it as a
    // foreign package, there would be no update path, and users would have to
    // uninstall - losing the list, the tier documents and the refresh settings.
    //
    // That is the same trap as the key rotation in README § Release signing:
    // a string in a build file that looks like cruft and is actually load-
    // bearing for every user who ever installed the app. Renaming the Kotlin
    // package removes the template default everywhere it is safe to; this one
    // stays because it is the only part of the name that users are pinned to.
    //
    // Beta is deliberately a second identity rather than a build-type suffix:
    // Android treats a different applicationId as a different app, so both
    // builds can be installed side by side and neither signing key can ever
    // update the other. The stable ID is still the unconditional default.
    applicationId = if (isBeta) BETA_APPLICATION_ID else STABLE_APPLICATION_ID
    resValue("string", "app_name", if (isBeta) BETA_APP_LABEL else STABLE_APP_LABEL)
    buildConfigField("boolean", "IS_BETA", isBeta.toString())
    // Android 12 (API 31) is the floor, raised from 29 (Android 10).
    //
    // API 29 was previously the floor for a specific reason: it is the level
    // from which every device understands APK Signature Scheme v3 key
    // rotation, so raising it was what kept a future key rotation from
    // permanently stranding installs. That reason still holds, and 31 is
    // above it.
    //
    // What 31 buys, concretely, rather than as a support-policy statement:
    //
    //  - `android:windowSplashScreen` is available to this app without a
    //    versioned resource qualifier, so the system splash is themed the same
    //    way on every supported device. (There was no pre-31 `windowBackground`
    //    workaround in this codebase to delete - the theme in res/values is a
    //    bare `DeviceDefault.NoActionBar` - so nothing was removed here.)
    //  - Dynamic colour (Material You) exists on *every* supported device.
    //    `supportsDynamicColor` was a runtime SDK_INT check gating a Settings
    //    switch; on this floor it can no longer be false, so the switch can
    //    no longer be disabled and the check is gone with it.
    //  - `PackageManager.canRequestPackageInstalls` and
    //    `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` both behave as the
    //    updater assumes on every supported device (they arrived in API 26).
    //  - `POST_NOTIFICATIONS` permission prompts arrived in 33, which is why
    //    [UpdateManager] still branches on TIRAMISU.
    //
    // Raising this drops Android 10 and 11. Devices already running an older
    // AniSequel cannot install later builds; they stay on the last version
    // that supported them. That is a real loss of installs and is accepted
    // deliberately - see the "Reachability counts" rule in AGENTS.md: a
    // per-API code path is a path that has to be reasoned about forever.
    minSdk = 31
    targetSdk = 36
    // Read from gradle.properties, overridable with -PanisequelVersionCode /
    // -PanisequelVersionName (which is how the release workflow injects the
    // version it derived from the newest published release).
    //
    // The fallbacks are the *same strings* as gradle.properties rather than
    // independent literals. They used to be a second, separate copy of the
    // version ("1.0.0" and 1), which is a second place for the version to go
    // stale - and gradle.properties is the file that actually gets updated, so
    // the copy is what a local build falls back to.
    versionCode =
      project.findProperty("anisequelVersionCode")?.toString()?.toIntOrNull() ?: BASELINE_VERSION_CODE
    versionName = project.findProperty("anisequelVersionName")?.toString() ?: BASELINE_VERSION_NAME

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

  }

  signingConfigs {
    create("release") {
      // Stable only: KEYSTORE_PATH / STORE_PASSWORD / KEY_PASSWORD / KEY_ALIAS.
      // Never read a BETA_* variable here, or the two channels could end up
      // sharing a key after a stray environment variable.
      val envPath = System.getenv("KEYSTORE_PATH")
      val targetFile = when {
        envPath != null && file(envPath).exists() -> file(envPath)
        file("${rootDir}/release-key.jks").exists() -> file("${rootDir}/release-key.jks")
        file("${rootDir}/my-upload-key.jks").exists() -> file("${rootDir}/my-upload-key.jks")
        else -> null
      }
      if (targetFile != null) {
        storeFile = targetFile
        storePassword = System.getenv("STORE_PASSWORD")
        keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
        keyPassword = System.getenv("KEY_PASSWORD")
      }
    }
    create("betaRelease") {
      // Beta only: an entirely separate keystore and credential set. No
      // fallback to the stable files or the debug key, because installing a
      // beta-signed build over stable (or the reverse) is impossible and a
      // debug-signed APK is not a beta channel.
      val envPath = System.getenv("BETA_KEYSTORE_PATH")
      val targetFile = when {
        envPath != null && file(envPath).exists() -> file(envPath)
        file("${rootDir}/beta-release-key.jks").exists() -> file("${rootDir}/beta-release-key.jks")
        else -> null
      }
      if (targetFile != null) {
        storeFile = targetFile
        storePassword = System.getenv("BETA_STORE_PASSWORD")
        keyAlias = System.getenv("BETA_KEY_ALIAS")
        keyPassword = System.getenv("BETA_KEY_PASSWORD")
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      // Shrinking is the single biggest lever on APK size: without R8 all of
      // Compose and all of Retrofit ships whether the app uses it or not.
      // `isShrinkResources` then drops the unreachable drawables and strings that
      // code shrinking leaves behind. See app/proguard-rules.pro for the
      // reflection keep rules this requires.
      isMinifyEnabled = true
      isShrinkResources = true
      isCrunchPngs = true
      // A throwaway build signs an APK that only has to prove the keep rules and
      // the missing-class warnings are clean before merge. It still runs R8 with
      // shrinking, obfuscation and resource shrinking - but skips the
      // whole-program optimization passes (inlining, class merging) that dominate
      // R8's wall time. Shipped builds on main and on tags never set this
      // property, so they keep the fully optimized R8 output. See
      // proguard-fast-rules.pro.
      //
      // Nothing in CI passes it: pull requests build the `debug` variant instead,
      // which is why a PR no longer exercises the release rule set at all (see the
      // note in .github/workflows/android-release.yml). It is reachable only from a
      // local `./gradlew assembleRelease -PanisequelFastR8=true`, for a build that
      // has to prove the keep rules pack a working APK without paying for the
      // optimization passes on the way.
      val fastR8 = project.findProperty("anisequelFastR8")?.toString()?.toBoolean() == true
      val r8Rules = mutableListOf<Any>(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      if (fastR8) r8Rules += "proguard-fast-rules.pro"
      proguardFiles(*r8Rules.toTypedArray())
      // Never fall back to the debug signing config here. This used to assign
      // it when no release keystore was present, so a task other than the
      // guarded packaging tasks could still produce a debug-signed "release".
      // Leaving signingConfig unset keeps compile and lint tasks working
      // without release secrets while the guard below fails packaging with a
      // clear reason.
      //
      // The selected release config follows the identity property, not a
      // branch name: stable is the default and beta is opt-in. Each config
      // reads its own keystore variables, so neither channel can borrow the
      // other's key even when both sets are exported on one machine.
      val releaseConfig = if (isBeta) {
        signingConfigs.getByName("betaRelease")
      } else {
        signingConfigs.getByName("release")
      }
      if (releaseConfig.storeFile != null && releaseConfig.storeFile!!.exists()) {
        signingConfig = releaseConfig
      }
      // F-Droid-friendly: no VCS provenance (`META-INF/version-control-info.textproto`)
      // in the shipped APK, which keeps a release reproducible from the same tree.
      //
      // This belongs to the build type, not to the `android` block: `vcsInfo` is
      // declared on `BuildType`, so the same two lines written one scope up do not
      // resolve and the whole build script fails to compile - which is how it
      // landed, and how CI caught it. The default is "on for release", so release
      // is the only build type that needs it.
      vcsInfo { include = false }
    }
    debug { signingConfig = signingConfigs.getByName("debugConfig") }
  }

  // A release is never debug-signed silently.
  //
  // The fallback above keeps configuration and the *lint/compile* tasks working
  // on a machine with no keystore - those never package a release APK. Packaging
  // one without the real key used to succeed, and the result is the worst of both
  // worlds: Play Protect treats a debug-signed sideload as unknown, the in-app
  // updater refuses it on the next release because the certificate changed, and
  // nothing in the run says why. CI already restores the key from secrets; this
  // makes a local `assembleRelease` fail with the reason instead.
  val releaseSigningForGuard = signingConfigs.getByName("release")
  val betaSigningForGuard = signingConfigs.getByName("betaRelease")
  // Snapshot everything the packaging guard needs before entering the task
  // action. Reading script properties, signingConfigs or Project.file() from
  // inside doFirst captures the Gradle script/Project and breaks configuration
  // cache serialization (assembleRelease failed storing the cache once beta
  // added a second branch there). Only plain values and Files cross this line.
  val betaBuild = isBeta
  val debugKeystore = file("${rootDir}/debug.keystore")
  val releaseStoreFile = releaseSigningForGuard.storeFile
  val betaStoreFile = betaSigningForGuard.storeFile
  val stableKeystoreCandidates = listOfNotNull(
    System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { file(it) },
    file("${rootDir}/release-key.jks"),
    file("${rootDir}/my-upload-key.jks")
  )
  val betaKeystoreCandidates = listOfNotNull(
    System.getenv("BETA_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { file(it) },
    file("${rootDir}/beta-release-key.jks")
  )
  val stableSigningMissing = buildList {
    if (releaseSigningForGuard.storePassword.isNullOrBlank()) add("STORE_PASSWORD")
    if (releaseSigningForGuard.keyPassword.isNullOrBlank()) add("KEY_PASSWORD")
    if (releaseSigningForGuard.keyAlias.isNullOrBlank()) add("KEY_ALIAS")
  }
  val betaSigningMissing = buildList {
    if (betaSigningForGuard.storePassword.isNullOrBlank()) add("BETA_STORE_PASSWORD")
    if (betaSigningForGuard.keyPassword.isNullOrBlank()) add("BETA_KEY_PASSWORD")
    if (betaSigningForGuard.keyAlias.isNullOrBlank()) add("BETA_KEY_ALIAS")
  }
  val releasePackagingTasks = setOf(
    "assembleRelease",
    "bundleRelease",
    "packageRelease",
    "signRelease",
    "installRelease"
  )
  tasks.matching { it.name in releasePackagingTasks }
    .configureEach {
      doFirst {
        if (betaBuild) {
          val store = betaStoreFile
          if (store == null || !store.exists()) {
            throw org.gradle.api.GradleException(
              "Refusing to package an unsigned/debug-signed beta release. Set " +
                "BETA_KEYSTORE_PATH (or add beta-release-key.jks) and " +
                "BETA_STORE_PASSWORD / BETA_KEY_PASSWORD / BETA_KEY_ALIAS, or build " +
                "\"debug\" for a local test APK. Beta uses its own key; never reuse " +
                "the stable release key or debug.keystore. Keep the beta keystore and " +
                "passwords in the password manager or offline beta-keystore backup, " +
                "never printed in logs or committed. Never generate a replacement beta " +
                "key silently; rotate it explicitly and update BETA_SIGNER_SHA256."
            )
          }
          if (store.canonicalFile == debugKeystore.canonicalFile) {
            throw org.gradle.api.GradleException(
              "Refusing to sign a beta release with debug.keystore. Point " +
                "BETA_KEYSTORE_PATH at the dedicated beta keystore, or build " +
                "\"debug\" for a local test APK."
            )
          }
          if (stableKeystoreCandidates.any { it.exists() && it.canonicalFile == store.canonicalFile }) {
            throw org.gradle.api.GradleException(
              "Refusing to sign a beta release with the stable release keystore. " +
                "Beta must use BETA_KEYSTORE_PATH with its own key so a beta build can " +
                "never be signed with the stable key or impersonate a stable update."
            )
          }
          if (betaSigningMissing.isNotEmpty()) {
            throw org.gradle.api.GradleException(
              "Refusing to package a beta release without signing credentials: " +
                "${betaSigningMissing.joinToString(", ")} not set. Export the beta keystore " +
                "passwords and alias, or build \"debug\" for a local test APK. The " +
                "passwords are not stored in this repository: recover them from your " +
                "password manager or offline beta-keystore backup. Never print them " +
                "in logs or silently reuse the stable key."
            )
          }
        } else {
          val stableStore = releaseStoreFile
          if (stableStore == null || !stableStore.exists()) {
            throw org.gradle.api.GradleException(
              "Refusing to package an unsigned/debug-signed release. Set KEYSTORE_PATH " +
                "(or add release-key.jks) and STORE_PASSWORD / KEY_PASSWORD " +
                "(KEY_ALIAS defaults to upload), or build \"debug\" for a local test APK. " +
                "The release key and passwords are not stored in this repository: look " +
                "for them in the password manager or offline release-keystore backup. " +
                "Never generate a replacement key; it permanently breaks updates for " +
                "every existing AniSequel install."
            )
          }
          if (stableStore.canonicalFile == debugKeystore.canonicalFile) {
            throw org.gradle.api.GradleException(
              "Refusing to sign a release with debug.keystore. Point KEYSTORE_PATH at " +
                "the real release keystore (the same key the workflow restores from " +
                "KEYSTORE_BASE64), or build \"debug\" for a local test APK. If you " +
                "lost the keystore password, recover it from your password manager or " +
                "offline backup; do not generate a new signing key."
            )
          }
          if (betaKeystoreCandidates.any { it.exists() && it.canonicalFile == stableStore.canonicalFile }) {
            throw org.gradle.api.GradleException(
              "Refusing to sign a stable release with the beta keystore. Stable " +
                "updates must keep using the existing stable release key and " +
                "fingerprint, never the beta key."
            )
          }
          if (stableSigningMissing.isNotEmpty()) {
            throw org.gradle.api.GradleException(
              "Refusing to package a release without signing credentials: " +
                "${stableSigningMissing.joinToString(", ")} not set. Export the release keystore " +
                "passwords and alias, or build \"debug\" for a local test APK. The " +
                "passwords are not stored in this repository: recover them from your " +
                "password manager or offline release-keystore backup. Never print them " +
                "in logs or generate a replacement key, which permanently breaks updates " +
                "for every existing AniSequel install."
            )
          }
        }
      }
    }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
    // app_name is generated per channel with resValue() so the manifest label,
    // the installed app label and BuildConfig.IS_BETA cannot drift apart.
    resValues = true
  }
  lint {
    // Advisory, and the workflow treats it as such: the `lintRelease` step reports
    // annotations into the run summary but must never be the reason a green release
    // fails. Setting it here keeps that promise true instead of aspirational, and
    // stops lint's vital checks from blocking assembleRelease on a style warning.
    abortOnError = false
    checkReleaseBuilds = false
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  androidResources {
    // English-only resources, on purpose.
    //
    // Every string this app ships is in the default `res/values/strings.xml`;
    // there is not one translated string in the repository. The other ~100
    // locales in a release APK come from the libraries it depends on - AndroidX
    // and Material both carry fully translated resource sets, and this app has no
    // Firebase or Play Services dependency to blame instead - and they are
    // unreachable: nothing in this app can draw them, so the only thing
    // they can do is sit in the resource table and in the APK.
    //
    // `localeFilters` is the current spelling. `resourceConfigurations` did the
    // same thing and was deprecated in AGP 8.8 (this project is on 9.5, well
    // past that), and the two cannot be combined with automatic locale
    // generation - which this app does not use, because it does not have a
    // locale list to generate.
    //
    // What this costs: if the app is ever translated, the new locale has to be
    // added here or its strings will be filtered out of the build and the app
    // will fall back to English. That is the one thing to remember about this
    // block, and it fails visibly (untranslated UI) rather than silently.
    localeFilters += listOf("en")
  }
  packaging {
    dex {
      useLegacyPackaging = true
    }
    jniLibs {
      // androidx.graphics and datastore ship prebuilt .so files with no debug
      // symbols to strip, and AGP's strip task logs "Unable to strip the
      // following libraries" on every release build. These patterns declare
      // them intentionally kept so the warning is not raised for clean inputs.
      keepDebugSymbols += listOf(
        "**/libandroidx.graphics.path.so",
        "**/libdatastore_shared_counter.so"
      )
    }
    resources {
      excludes += listOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/INDEX.LIST",
        "/META-INF/io.netty.versions.properties"
      )
    }
  }
}

// JVM unit tests are independent classes with their own Robolectric sandbox, so
// two forked workers overlap the framework setup instead of running the 400+
// classes in a single serial worker. Four forks matched org.gradle.workers.max
// but oversubscribed the four-core runner and ran the suite slower (46s against
// 30s measured), so the second fork is deliberate; two JVMs fit beside the 6 GB
// Gradle daemon on the 16 GB runner.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
  maxParallelForks = 2
  // Robolectric loads its native runtime through System.load; JDK 24+ warns
  // unless native access is granted and its legacy Unsafe use is explicitly
  // allowed. The Unsafe flag is newer than JDK 21, so only pass it on JDKs that
  // know it - CI runs the test JVM on 21.
  jvmArgs("--enable-native-access=ALL-UNNAMED")
  if (org.gradle.api.JavaVersion.current().isCompatibleWith(org.gradle.api.JavaVersion.VERSION_24)) {
    jvmArgs("--sun-misc-unsafe-memory-access=allow")
  }
}

// The AniList client is built on Retrofit + Moshi + Coil alone; the app has no
// Firebase, Room, Camera or Play Services dependency.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  // The Material icons are vendored under
  // `com.anisequel.ui.components.icons` (see Icons.kt there): the extended
  // artifact ships ~30,000 icon classes, and R8 spent ~11 minutes per release
  // shrinking the ones this app never draws. The 79 vectors it does use are
  // copied Apache-2.0 sources, and adding one is a file, not a dependency.
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.graphics.shapes)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  // Background notification checks. The work is a periodic, network-constrained
  // poll of the existing AniList notification document - there is no push
  // service and no Firebase dependency. See `NotificationAlertsScheduler`.
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.coil.compose)
  // Kept, and not removable with the dead branch it used to justify: the
  // decoder the app actually registers, `coil.decode.ImageDecoderDecoder`,
  // lives in this artifact alongside the `GifDecoder` fallback that `minSdk = 31`
  // made unreachable. Dropping it compiles nothing - CI answered a change that
  // tried with "Unresolved reference 'ImageDecoderDecoder'". The unreachable
  // `GifDecoder` call site is gone, so R8 prunes those classes instead.
  implementation(libs.coil.gif)
  // The SVG decoder `NetworkClient.createImageLoader` registers. AniList bios can
  // carry a server-drawn `image/svg+xml` card - `~~~img100%(…card.svg)~~~` is what
  // the site's own editor writes for a centred banner - and Android's platform
  // decoder, which is everything this app had, does not read SVG at all: the card
  // loaded as a failure and the bio looked broken. Costs `androidsvg-aar`; see the
  // version note in `gradle/libs.versions.toml` before treating it as tidy-able.
  implementation(libs.coil.svg)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.jsoup)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // ui-tooling AND ui-tooling-preview are both debug-only. `ui-tooling` was
  // already moved off `implementation` once, but `ui-tooling-preview` was left
  // behind on it - so release builds still packaged the @Preview annotation and
  // its tooling support, for an app with zero @Preview functions in it.
  debugImplementation(libs.androidx.compose.ui.tooling.preview)
  "ksp"(libs.moshi.kotlin.codegen)
}
