package net.controlfix.cmptemplate.core.datastore

import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

internal val PreferencesPath = named("userPreferencesPath")
private val RemoteConfigStore = named("remoteConfigDataStore")

/** The age screen's answer, in its own file. */
val AgeGateStore = named("ageGateDataStore")

/** Ad bookkeeping: what was registered with the server and the banner counters not sent yet. */
val AdsStore = named("adsDataStore")

/** Google Drive backup: password-wrapped key, key id, biometric blob, last backup time. */
val DriveBackupStore = named("driveBackupDataStore")

/** Provides [PreferencesPath]: the absolute settings file path in app-private storage. */
internal expect fun preferencesPathModule(): Module

/**
 * DataStore + [UserPreferencesRepository], and the config server's cache ([RemoteConfigCache], its own file
 * next to the settings). Android needs `androidContext(...)` in Koin.
 */
fun dataStoreModule(): Module = module {
    includes(preferencesPathModule())
    single { createPreferencesDataStore(get(PreferencesPath)) }
    single { DataStoreUserPreferences(get()) } bind UserPreferencesRepository::class
    single(RemoteConfigStore) { createPreferencesDataStore(siblingPath(get(PreferencesPath), REMOTE_CONFIG_FILE)) }
    single { RemoteConfigCache(get(RemoteConfigStore)) }
    single(AgeGateStore) { createPreferencesDataStore(siblingPath(get(PreferencesPath), "age_gate.preferences_pb")) }
    single(DriveBackupStore) { createPreferencesDataStore(siblingPath(get(PreferencesPath), "drive_backup.preferences_pb")) }
    single(AdsStore) { createPreferencesDataStore(siblingPath(get(PreferencesPath), "ads.preferences_pb")) }
}

/** [name] in the same directory as [path] (either separator, so Windows desktop paths work too). */
internal fun siblingPath(path: String, name: String): String = path.substring(0, maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1) + name
