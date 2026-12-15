package org.wikipedia.feed.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.json.JsonUtil
import org.wikipedia.test.TestFileUtil
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class FeaturedVideoRepositoryTest {
    private val items = FeaturedVideoRepository.parseFeed(TestFileUtil.readRawFile("motd_feed.xml"))

    @Test
    fun testParseFeedLeavesOutAudio() {
        assertEquals(listOf(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 15)), items.map { it.date })
        assertEquals("File:Peter_Gellhorn's_daughter_Barbara_revisits_the_site_of_World_War_II_Internment_in_the_Mooragh_Camp,_Isle_of_Man.webm", items[0].fileTitle)
        assertEquals("File:Moonstone_Cove_Catalina_Island.webm", items[1].fileTitle)
    }

    @Test
    fun testParseFeedCaption() {
        assertEquals("Peter Gellhorn's daughter Barbara revisits the site of World War II Internment in the Mooragh Camp, Isle of Man", items[0].caption)
        val caption = items[1].caption
        assertTrue(caption, caption.startsWith("A scenic video documenting Moonstone Cove"))
        assertTrue(caption, caption.contains("<br>"))
        assertTrue(caption, !caption.contains("<p>"))
        assertTrue(caption, caption.contains("href=\"https://commons.wikimedia.org/wiki/Don_Ramey_Logan\""))
    }

    @Test
    fun testBuildVideos() {
        val videoInfo = JsonUtil.decodeFromString<MwQueryResponse>(TestFileUtil.readRawFile("motd_videoinfo.json"))!!
        val videos = FeaturedVideoRepository.buildVideos(items, videoInfo)

        assertEquals(items.map { it.date }, videos.keys.toList())
        val video = videos.getValue(LocalDate.of(2026, 12, 15))
        assertEquals("File:Moonstone_Cove_Catalina_Island.webm", video.fileTitle)
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/transcoded/d/d8/Moonstone_Cove_Catalina_Island.webm/Moonstone_Cove_Catalina_Island.webm.480p.vp9.webm", video.videoUrl)
        assertTrue(video.thumbnailUrl, video.thumbnailUrl.contains("/1280px-Moonstone_Cove_Catalina_Island.webm.jpg"))
        assertEquals(1280, video.width)
        assertEquals(720, video.height)
        assertEquals(471_814L, video.durationMillis)
        assertEquals(items[1].caption, video.description)
        assertEquals("CC BY-SA 4.0", video.license?.licenseName)
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0", video.license?.licenseUrl)
        assertTrue(video.artist, video.artist.contains("Don Ramey Logan"))
    }
}
