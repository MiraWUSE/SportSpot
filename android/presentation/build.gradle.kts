
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.mirawuse.sportspot.presentation"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 24

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Clean Architecture
    implementation(project(":domain"))

    // Android
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.material)
    implementation(libs.maplibre.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)

    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

kover {
    currentProject {
        createVariant("logic") {
            add("debug")
        }
    }
    reports {
        variant("logic") {
            filters {
                includes {
                    // Measure every ViewModel and shared logic. The Debug report also covers Compose screens and generated classes.
                    classes(
                        "*.ui.*ViewModel",
                        "*.ui.*ViewModel\$*",
                        "*.ui.*ViewModelKt*",
                        "*.FavoritesUiState*",
                        "*.HomeUiState*",
                        "*.PhotoDraftState*",
                        "*.PhotoHistoryState*",
                        "*.ReviewsState*",
                        "*.SearchLocationState*",
                        "*.LocationSource",
                        "*.MapAnchor",
                        "*.MapSearchStatus",
                        "*.MapViewportState",
                        "*.MapConnection*",
                        "*.MapConnectivityKt*",
                        "*.MapNetworkStatus",
                        "*.MapCameraTarget",
                        "*.MapSelectionKt*",
                        "*.MapSpotVisibility*",
                        "*.MapSearchRequest",
                        "*.MapViewport*",
                        "*.OsmMapTiles*",
                        "*.PreviewMarkersKt*",
                        "*.ProposalCoordinates*",
                        "*.ContentErrorTextKt*",
                        "*.PhotoPreparationKt*",
                        "*.SpotCoverLoader",
                        "*.SpotCoverLoader\$*",
                        "*.SpotCoverLoaderKt*",
                        "*.SpotCoverSize",
                        "*.SearchFilterState*",
                        "*.LightingFilter",
                        "*.SurfaceFilter",
                        "*.SpotSort",
                        "*.SpotFilterKt*",
                        "*.SpotSearchResultsKt*",
                        "*.WalkingRouteKt*",
                        "*.WalkingRouteLauncher*",
                    )
                }
            }
            verify {
                rule("Presentation logic line coverage") {
                    minBound(60)
                }
            }
        }
    }
}
