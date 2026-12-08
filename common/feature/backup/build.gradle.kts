plugins {
    alias(libs.plugins.cmptemplate.cmp.feature)
}

// Google Drive encrypted backup and restore (AgentsHub skills/drive-backup).
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":common:core:network"))
            implementation(project(":common:core:datastore"))
            implementation(libs.datastore.preferences)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies { implementation(libs.kotlinx.coroutines.test) }
    }
}
