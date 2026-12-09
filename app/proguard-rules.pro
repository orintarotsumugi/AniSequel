# R8 rules for AniSequel.
#
# The app talks to AniList through Retrofit, which resolves its generic return
# types reflectively, and through Moshi, which looks up the generated
# `FooJsonAdapter` classes by name. Both are invisible to R8's reachability
# analysis, so without these rules a minified release parses nothing and fails
# at runtime rather than at build time.
#
# Retrofit, OkHttp and Moshi all ship consumer rules of their own; what follows
# is the narrow safety net for this app's own reflection surfaces.

# --- Moshi codegen adapters -------------------------------------------------
# moshi-kotlin-codegen emits its own rules for the adapters it generates, but
# only for classes it processed. Keeping the annotated models and their adapters
# by name means a model can never lose its adapter because of an incremental
# build that skipped codegen.
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class **JsonAdapter {
    <init>(...);
    <fields>;
}
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# --- Moshi enum adapters ----------------------------------------------------
# Moshi's EnumJsonAdapter looks enum constants up by name
# (`Class.getField("OPENING")`). R8 renames the fields in a minified build
# but leaves the `name()` strings the compiler baked in, so the lookup
# throws NoSuchFieldException wrapped in an AssertionError the first time
# a cached enum is read or written - `ThemeKind` in the theme cache was
# the shipped instance (2.9.8 crashed on opening a title's themes). Unit
# tests run unminified, so no test can see this; the keep is the fix, and
# it covers every app enum because which ones a snapshot model carries
# changes silently. This is app code, not androidx.compose: AGENTS.md's
# no-keep rule exists to protect the Compose size work, and enum field
# names cost nothing measurable.
-keepclassmembers enum com.anisequel.** { public static *; }

# --- Retrofit ---------------------------------------------------------------
# Generic signatures are how Retrofit reads GraphQLResponse<T>.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault

# --- Kotlin coroutines -------------------------------------------------------
# Debug builds of coroutines need this to keep stack traces readable; harmless
# in release, and it keeps the standard rules honest if coroutines is upgraded.
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Keep line numbers, but hide the original source file names in the shipped APK.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile