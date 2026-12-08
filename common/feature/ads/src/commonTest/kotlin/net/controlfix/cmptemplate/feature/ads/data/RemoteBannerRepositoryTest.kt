package net.controlfix.cmptemplate.feature.ads.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import net.controlfix.cmptemplate.core.network.RemoteConfig

class RemoteBannerRepositoryTest {
    @Test fun `keeps what is well formed and drops the rest`() {
        val body = """{"banners":[
            {"location":"settings.top","id":"a","title":"Hi","link":"http://x","image":"https://elsewhere/i.png","color":"red","allAges":"true"},
            {"location":"dashboard.top","id":"b","title":"Not declared"},
            {"location":"about","id":"c"},
            {"location":"about","id":"d","title":"Bad period","from":"yesterday"},
            {"placement":"settings_bottom","id":"e","text":"Old","allAges":true,"link":"https://controlfix.net",
             "image":"https://${RemoteConfig.HOST}/i/abc"}
        ],"off":["about","nope"],"admob":["detail.bottom"]}"""
        val parsed = RemoteBannerRepository.parse(body)!!
        assertEquals(listOf("a", "e"), parsed.banners.map { it.id })
        val first = parsed.banners.first()
        assertNull(first.link)
        assertNull(first.image)
        assertNull(first.color)
        assertEquals(false, first.allAges)
        assertTrue(parsed.banners.last().allAges)
        // The body's "admob" list is from an older server contract and changes nothing.
        assertEquals(setOf("about"), parsed.removed)
    }

    @Test fun `an answer that is not an object is ignored`() {
        assertNull(RemoteBannerRepository.parse("<html>"))
        assertNull(RemoteBannerRepository.parse("[]"))
    }
}
