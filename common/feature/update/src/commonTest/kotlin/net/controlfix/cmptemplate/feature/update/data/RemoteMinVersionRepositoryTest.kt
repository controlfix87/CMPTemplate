package net.controlfix.cmptemplate.feature.update.data

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import net.controlfix.cmptemplate.core.datastore.RemoteConfigCache
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.model.VersionGate
import net.controlfix.cmptemplate.core.network.RemoteConfig
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.core.network.createHttpClient

private fun engine(handler: MockRequestHandler) = object : HttpClientEngineFactory<MockEngineConfig> {
    override fun create(block: MockEngineConfig.() -> Unit): HttpClientEngine =
        MockEngine(MockEngineConfig().apply(block).apply { addHandler(handler) })
}

private class Server {
    var status = HttpStatusCode.OK
    var body = """{"minVersion":"2.0"}"""
    val requests = mutableListOf<String>()
    val client = RemoteConfigClient(createHttpClient(RemoteConfig.BASE_URL, engine = engine { request ->
        requests += request.url.toString()
        when (status) {
            HttpStatusCode.OK -> respond(body, status, headersOf(HttpHeaders.ETag, "\"e1\""))
            HttpStatusCode.NotModified -> respond("", status)
            else -> respondError(status)
        }
    }))
}

class RemoteMinVersionRepositoryTest {
    private var now = 1_000_000L
    private val server = Server()
    private val cache = RemoteConfigCache.inMemory()
    private fun repository(flavor: String = "android/release", id: String = "net.controlfix.app") =
        RemoteMinVersionRepository(server.client, cache, AppInfo(id, "App", "1.4", "1", flavor, "android")) { now }

    private suspend fun RemoteMinVersionRepository.start() = apply { load(); refreshIfStale() }

    @Test fun `no cache and offline lets the user in`() = runTest {
        server.status = HttpStatusCode.ServiceUnavailable
        assertEquals(VersionGate.Allowed, repository().start().gate.value)
    }

    @Test fun `a fresh minimum blocks at once and still blocks offline after a restart`() = runTest {
        assertEquals(VersionGate.Blocked("1.4", "2.0"), repository().start().gate.value)
        server.status = HttpStatusCode.ServiceUnavailable
        assertEquals(VersionGate.Blocked("1.4", "2.0"), repository().start().gate.value)
    }

    @Test fun `removing the minimum lets users back in after a minute`() = runTest {
        val repository = repository().start()
        server.body = "{}"
        now += RemoteMinVersionRepository.BLOCKED_GAP_MS - 1
        repository.refreshIfStale()
        assertEquals(1, server.requests.size)
        now += 1
        repository.refreshIfStale()
        assertEquals(VersionGate.Allowed, repository.gate.value)
    }

    @Test fun `a malformed answer keeps the last good one`() = runTest {
        val repository = repository().start()
        server.body = """{"minVersion":7}"""
        now += RemoteMinVersionRepository.BLOCKED_GAP_MS
        repository.refreshIfStale()
        assertEquals(VersionGate.Blocked("1.4", "2.0"), repository.gate.value)
    }

    @Test fun `a debug build asks for the release app and sends no version`() = runTest {
        repository("android/debug", "net.controlfix.app.debug").start()
        assertEquals("https://${RemoteConfig.HOST}/v1/min-version?app=net.controlfix.app&version=", server.requests.single())
    }
}
