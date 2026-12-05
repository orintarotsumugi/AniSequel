package com.anisequel

import com.anisequel.data.network.AniListApiService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.POST
import java.lang.reflect.Modifier

/**
 * Retrofit sends the methods it owns; a JVM default body is not one of them.
 *
 * `recommendationCandidates` and `recommendationTags` were declared with
 * `error("... is served by Retrofit")` bodies as a convenience for test
 * doubles. Kotlin emits an interface method with a body as a JVM default method,
 * and Retrofit's proxy invokes every default method directly before it looks for
 * Retrofit annotations. The real client therefore ran the fallback instead of
 * the HTTP request, which is the message Apply & recommend showed. This pins the
 * property that prevents it: every annotated endpoint must stay abstract.
 */
class RecommendationApiDispatchTest {

    @Test
    fun `annotated AniList endpoints are abstract, not JVM default methods`() {
        val endpoints = AniListApiService::class.java.declaredMethods
            .filter { it.isAnnotationPresent(POST::class.java) }

        val names = endpoints.map { it.name }.toSet()
        assertTrue(
            "recommendationCandidates is missing from AniListApiService",
            "recommendationCandidates" in names
        )
        assertTrue(
            "recommendationTags is missing from AniListApiService",
            "recommendationTags" in names
        )
        assertTrue(
            "getNextUpPlanning is missing from AniListApiService",
            "getNextUpPlanning" in names
        )

        endpoints.forEach { method ->
            assertFalse(
                "${method.name} has a JVM default body. Retrofit invokes default methods " +
                    "directly, so this endpoint would never reach AniList.",
                method.isDefault
            )
            assertTrue(
                "${method.name} must be abstract so Retrofit's proxy can dispatch it.",
                Modifier.isAbstract(method.modifiers)
            )
        }
    }
}
