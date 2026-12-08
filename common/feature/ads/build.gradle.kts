plugins {
    alias(libs.plugins.cmptemplate.cmp.feature)
}

// Age screen, ad places and the owner's banners (hub skill remote-banners). The ad network itself (AdMob) is a
// platform piece behind `AdNetwork`; Android binds it in :androidApp.
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":common:core:network"))
            implementation(project(":common:core:datastore"))
            implementation(libs.datastore.preferences)
        }
        commonTest.dependencies { implementation(libs.ktor.client.mock) }
    }
}
