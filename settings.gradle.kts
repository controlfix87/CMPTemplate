rootProject.name = "CMPTemplate"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// ---- core ---------------------------------------------------------------
include(":common:core:model")         // pure Kotlin domain/DTO types, no Android, no Compose
include(":common:core:common")        // AppResult/AppError, dispatchers, small shared utilities
include(":common:core:designsystem")  // theme, typography, shared composables, all user-facing strings
include(":common:core:network")       // Ktor HttpClient factory + base API plumbing
include(":common:core:datastore")     // DataStore user settings (theme, onboarding done)

// ---- features -------------------------------------------------------------
// One feature module per screen/flow. Never depend on another :common:feature:*
// module directly -- shared code moves into :core instead.
include(":common:feature:example")
include(":common:feature:about")       // ControlFix About + report/suggestion screen (reports.controlfix.net)
include(":common:feature:update")      // blocking "Update required" screen below the owner's minimum version
include(":common:feature:ads")         // age screen, ad places, the owner's banners (config server)
include(":common:feature:backup")      // Google Drive encrypted backup (skills/drive-backup)
include(":common:feature:onboarding")  // [onboarding] optional first-run setup

// ---- app ------------------------------------------------------------------
include(":androidApp")
include(":common:sharedApp")
include(":desktopApp")                 // Compose Desktop host (JVM) + desktop Roborazzi screenshots
