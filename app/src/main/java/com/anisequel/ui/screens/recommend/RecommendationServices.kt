package com.anisequel.ui.screens.recommend

import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepository

/**
 * The recommendation pipeline shared by Home and a Nova title page.
 *
 * The recommendation rail and the two title-page rails must read one repository
 * and one saved profile. Providing them at the app root is what lets a title page
 * draw recommendations without threading a repository through the detail sheet,
 * and it keeps the demo and signed-out hosts from inventing an empty client.
 */
data class RecommendationServices(
    val repository: RecommendationRepository,
    val preferences: RecommendationPreferences
)

/** Null outside the signed-in app graph, where there is no viewer profile. */
val LocalRecommendationServices = staticCompositionLocalOf<RecommendationServices?> { null }
