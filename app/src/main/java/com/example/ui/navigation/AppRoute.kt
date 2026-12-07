package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Workspace : AppRoute

    @Serializable
    data object Macros : AppRoute

    @Serializable
    data object Activity : AppRoute

    @Serializable
    data object Settings : AppRoute
}
