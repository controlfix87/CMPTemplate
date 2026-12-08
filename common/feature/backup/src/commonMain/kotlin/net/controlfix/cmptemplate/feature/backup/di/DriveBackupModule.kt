package net.controlfix.cmptemplate.feature.backup.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import net.controlfix.cmptemplate.core.datastore.DriveBackupStore
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.network.createHttpClient
import net.controlfix.cmptemplate.feature.backup.data.DriveAppDataClient
import net.controlfix.cmptemplate.feature.backup.data.DriveBackupRepository
import net.controlfix.cmptemplate.feature.backup.ui.DriveBackupViewModel

/**
 * Needs, from the host (androidApp / iOS MainViewController), bound in Koin: BackupCrypto, BiometricVault,
 * DriveAuth, and every BackupContributor of the app (`bind BackupContributor::class`, use getAll()).
 * Desktop has no host bindings: do not include this module there (the section is hidden, see SKILL.md).
 */
fun driveBackupModule(): Module = module {
    single {
        // A debug build reads the release build's backups (same rule as the min-version gate).
        val appId = get<AppInfo>().id.removeSuffix(".debug")
        DriveAppDataClient(createHttpClient("https://www.googleapis.com/"), appId)
    }
    single {
        val app = get<AppInfo>()
        DriveBackupRepository(
            store = get(DriveBackupStore),
            crypto = get(),
            vault = get(),
            auth = get(),
            drive = get(),
            contributors = getAll(),
            appId = app.id.removeSuffix(".debug"),
            platform = app.platform,
            now = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
        )
    }
    viewModelOf(::DriveBackupViewModel)
}
