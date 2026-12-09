package com.anisequel

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build must keep app enum field names, or Moshi crashes.
 *
 * The shipped failure (2.9.8, build 1149): opening a title's theme songs
 * crashed the app with `AssertionError: Missing field in yc6`, caused by
 * `NoSuchFieldException: OPENING`. Moshi's enum adapter looks constants up
 * with `Class.getField(name)`; R8 renames the fields in a minified build
 * but leaves the `name()` strings the compiler baked in, so the lookup
 * throws while the themes cache adapter is being *constructed* - an
 * `Error`, which the cache's `catch (Exception)` never sees.
 *
 * No JVM test can reproduce an R8 rename (tests run unminified, where the
 * names match), so the guard is the rule itself: if a future tidy of
 * `proguard-rules.pro` drops the enum keep - it looks like dead weight on
 * a page of reflection rules - this test is the only thing that objects
 * before a release does.
 */
class EnumKeepRuleTest {

    @Test
    fun `the release rules keep app enum constant names for Moshi`() {
        val rules = source("app/proguard-rules.pro")

        assertTrue(
            "the enum keep is gone: a minified release will rename enum " +
                "fields out from under Moshi's EnumJsonAdapter and crash " +
                "on the first cached enum (ThemeKind was the shipped case)",
            rules.contains("-keepclassmembers enum com.anisequel.** { public static *; }")
        )
    }

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
