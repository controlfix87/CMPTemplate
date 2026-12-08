plugins {
    alias(libs.plugins.cmptemplate.cmp.feature)
}

// Minimum app version (hub skill app-min-version): the owner sets it per app in the config server's admin UI.
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":common:core:network"))
            implementation(project(":common:core:datastore"))
        }
        commonTest.dependencies { implementation(libs.ktor.client.mock) }
    }
}
