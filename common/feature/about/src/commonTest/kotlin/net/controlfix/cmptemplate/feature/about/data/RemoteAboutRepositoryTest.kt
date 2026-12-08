package net.controlfix.cmptemplate.feature.about.data

import app.cash.turbine.test
import net.controlfix.cmptemplate.core.datastore.RemoteConfigCache
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.network.RemoteConfig
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.core.network.createHttpClient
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun engine(handler: MockRequestHandler) = object : HttpClientEngineFactory<MockEngineConfig> {
    override fun create(block: MockEngineConfig.() -> Unit): HttpClientEngine =
        MockEngine(MockEngineConfig().apply(block).apply { addHandler(handler) })
}

private val app = AppInfo("com.example.app", "Example", "1.2.3", "42", "play/release", "android")
private val LOGO = "https://${RemoteConfig.HOST}/i/" + "a".repeat(64)
private val BODY = """{"about":{"title":"Example","body":"Remote body","madeBy":"Made by","logoLight":"$LOGO","website":"https://controlfix.net","email":"support@controlfix.net","privacy":"https://controlfix.net/privacy","extra":1},"rev":4}"""

private class Server {
    var status = HttpStatusCode.OK
    var body = BODY
    val requests = mutableListOf<Pair<String, String?>>()
    val client = RemoteConfigClient(createHttpClient(RemoteConfig.BASE_URL, engine = engine { req ->
        requests += req.url.toString() to req.headers[HttpHeaders.IfNoneMatch]
        when (status) {
            HttpStatusCode.OK -> respond(body, status, headersOf(HttpHeaders.ETag, "\"e1\""))
            HttpStatusCode.NotModified -> respond("", status)
            else -> respondError(status)
        }
    }))
}

class RemoteAboutRepositoryTest {
    private var now = 1_000_000L
    private val server = Server()
    private val cache = RemoteConfigCache.inMemory()
    private val repo = RemoteAboutRepository(server.client, cache, app) { now }

    @Test fun `asks for the app and language - caches the checked answer - shows it`() = runTest {
        assertNull(repo.about("he").first())
        repo.refresh("he")
        assertEquals("https://${RemoteConfig.HOST}/v1/about?app=com.example.app&lang=he" to null, server.requests.single())
        val a = repo.about("he").first()!!
        assertEquals("Remote body", a.body)
        assertEquals(LOGO, a.logo(dark = true)) // no dark logo set: the light one
        assertNull(repo.about("en").first()) // one copy per language
    }

    @Test fun `at most every 30 minutes - then a conditional request - and 304 keeps the copy`() = runTest {
        repo.refresh("en")
        repo.refresh("en")
        assertEquals(1, server.requests.size)
        now += RemoteAboutRepository.STALE_MS
        server.status = HttpStatusCode.NotModified
        repo.refresh("en")
        assertEquals("\"e1\"", server.requests.last().second)
        assertEquals("Remote body", repo.about("en").first()?.body)
        repo.refresh("en") // the 304 counted as a fresh check
        assertEquals(2, server.requests.size)
        repo.refresh("en", force = true)
        assertEquals(3, server.requests.size)
    }

    @Test fun `offline - errors and junk keep the cached copy`() = runTest {
        repo.refresh("en")
        for ((status, body) in listOf(HttpStatusCode.InternalServerError to BODY, HttpStatusCode.OK to "<html>", HttpStatusCode.OK to """{"banners":[]}""")) {
            server.status = status; server.body = body
            repo.refresh("en", force = true)
            assertEquals("Remote body", repo.about("en").first()?.body, "$status $body")
        }
    }

    @Test fun `no cache and no server means nothing - so the built-in texts show`() = runTest {
        server.status = HttpStatusCode.ServiceUnavailable
        repo.refresh("en")
        assertNull(repo.about("en").first())
    }

    @Test fun `bad language codes never reach the server`() = runTest {
        repo.refresh("he&app=x")
        repo.refresh("")
        assertTrue(server.requests.isEmpty())
    }

    @Test fun `a language switch shows that language's copy`() = runTest {
        repo.refresh("en")
        server.body = BODY.replace("Remote body", "גוף מרוחק")
        repo.refresh("he")
        repo.about("he").test { assertEquals("גוף מרוחק", awaitItem()?.body) }
    }
}

class AboutInfoTest {
    private val host = RemoteConfig.HOST

    @Test fun `parse keeps good fields and drops what must not be shown`() {
        val bad = """{"about":{"title":"Ok\u0007 title","tagline":"${"x".repeat(121)}","body":"Line 1\nLine 2",
            |"logoLight":"https://evil.example/i/${"a".repeat(64)}","logoDark":"https://$host/i/${"b".repeat(64)}",
            |"website":"javascript:alert(1)","privacy":"http://controlfix.net/privacy","email":"x@y","websiteLabel":42,
            |"emailLabel":"Write to us"}}""".trimMargin()
        val a = RemoteAboutRepository.parse(bad)!!
        assertEquals("Ok title", a.title)
        assertNull(a.tagline)
        assertEquals("Line 1\nLine 2", a.body)
        assertNull(a.logoLight)
        assertEquals("https://$host/i/${"b".repeat(64)}", a.logo(dark = false)) // light missing: the dark one
        assertNull(a.website); assertNull(a.privacy); assertNull(a.email); assertNull(a.websiteLabel)
        assertEquals("Write to us", a.emailLabel)
    }

    @Test fun `parse refuses what is not an about answer`() {
        assertNull(RemoteAboutRepository.parse("not json"))
        assertNull(RemoteAboutRepository.parse("""{"about":"x"}"""))
        assertNull(RemoteAboutRepository.parse("[]"))
        assertTrue(RemoteAboutRepository.parse("""{"about":{},"rev":0}""")!!.isEmpty)
    }

    @Test fun `links and images`() {
        assertTrue(AboutInfo.isHttpsLink("https://controlfix.net/privacy?x=1"))
        for (u in listOf("http://controlfix.net", "https://user:pw@controlfix.net", "https://controlfix.net/a b", "mailto:a@b.c", "https://"))
            assertTrue(!AboutInfo.isHttpsLink(u), u)
        assertTrue(AboutInfo.isServerImage("https://$host/i/${"0".repeat(64)}", host))
        assertTrue(!AboutInfo.isServerImage("https://$host.evil.net/i/${"0".repeat(64)}", host))
        assertTrue(!AboutInfo.isServerImage("https://$host/i/${"0".repeat(63)}", host))
    }
}
