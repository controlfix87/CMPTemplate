package net.controlfix.cmptemplate.app

import androidx.compose.ui.window.ComposeUIViewController
import net.controlfix.cmptemplate.core.model.AppInfo
import org.koin.compose.KoinApplication
import org.koin.dsl.module
import platform.Foundation.NSBundle
import net.controlfix.cmptemplate.app.backup.IosBackupBridges
import net.controlfix.cmptemplate.app.backup.SettingsBackupContributor
import net.controlfix.cmptemplate.app.backup.iosBackupModule
import net.controlfix.cmptemplate.feature.backup.di.driveBackupModule
import net.controlfix.cmptemplate.feature.backup.domain.BackupContributor
import org.koin.dsl.bind

private fun iosBackupContributors() = module {
    single { SettingsBackupContributor(get(), get(), get()) } bind BackupContributor::class
}

/** Who this build is, from Info.plist (reports file tickets under the bundle id). Not run on Linux. */
private fun iosHostModule() = module {
    single {
        val info = NSBundle.mainBundle
        fun key(name: String) = info.objectForInfoDictionaryKey(name) as? String
        AppInfo(
            id = info.bundleIdentifier ?: "net.controlfix.cmptemplate",
            name = key("CFBundleDisplayName") ?: key("CFBundleName") ?: "CMPTemplate",
            version = key("CFBundleShortVersionString") ?: "0",
            code = key("CFBundleVersion") ?: "0",
            flavor = "ios",
            platform = "ios",
        )
    }
}

fun MainViewController(backup: IosBackupBridges) = ComposeUIViewController {
    KoinApplication(application = {
        modules(appModules + iosHostModule() + iosBackupModule(backup) + driveBackupModule() + iosBackupContributors())
    }) { App() }
}
