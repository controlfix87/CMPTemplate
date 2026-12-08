package net.controlfix.cmptemplate.core.network

import io.ktor.client.HttpClient
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val RemoteConfigHttp = named("remoteConfigClient")

/** One [RemoteConfigClient] for every feature that talks to the config server. */
val remoteConfigModule: Module = module {
    single<HttpClient>(RemoteConfigHttp) { createHttpClient(RemoteConfig.BASE_URL) } onClose { it?.close() }
    single { RemoteConfigClient(get(RemoteConfigHttp)) }
}
