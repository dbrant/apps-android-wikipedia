package org.wikipedia.feed.creatorvideos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.json.JsonUtil
import org.wikipedia.test.TestFileUtil

@RunWith(RobolectricTestRunner::class)
class CreatorVideosRepositoryTest {
    private val videoInfo = JsonUtil.decodeFromString<MwQueryResponse>(TestFileUtil.readRawFile("creator_videos_videoinfo.json"))!!

    @Test
    fun testPickVideoSkipsImagesAndVideosWithoutArticle() {
        val card = CreatorVideosRepository.pickVideo(listOf(IMAGE, VIDEO_WITHOUT_ARTICLE, VIDEO), videoInfo)

        assertNotNull(card)
        assertEquals(VIDEO, card!!.video.fileTitle)
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/transcoded/5/57/Emu_War_Effect_by_Zac_Naoum_and_Punkey_Doodles_for_the_Wikimedia_Foundation.webm/Emu_War_Effect_by_Zac_Naoum_and_Punkey_Doodles_for_the_Wikimedia_Foundation.webm.1080p.vp9.webm", card.video.videoUrl)
        assertEquals(1080, card.video.width)
        assertEquals(1920, card.video.height)
        assertEquals("Emu War", card.relatedPage.prefixedText.replace('_', ' '))
        assertEquals("en", card.relatedPage.wikiSite.languageCode)
        assertEquals("CC BY-SA 4.0", card.video.license?.licenseName)
    }

    @Test
    fun testPickVideoWithNothingToShow() {
        assertNull(CreatorVideosRepository.pickVideo(listOf(IMAGE, VIDEO_WITHOUT_ARTICLE), videoInfo))
    }

    @Test
    fun testFindRelatedPage() {
        val page = CreatorVideosRepository.findRelatedPage("<a href=\"https://commons.wikimedia.org/wiki/Category:Emus\">Emus</a> and the " +
                "<a href=\"https://en.wikipedia.org/wiki/Emu_War\" class=\"extiw\">Emu War</a> of 1932")

        assertNotNull(page)
        assertEquals("Emu War", page!!.displayText)
        assertEquals("en", page.wikiSite.languageCode)
        assertNull(CreatorVideosRepository.findRelatedPage("Tube Bar Prank Calls, by Zac Naoum"))
    }

    companion object {
        private const val IMAGE = "File:Latrinalia by Greg Nussbaum for the Wikimedia Foundation.png"
        private const val VIDEO_WITHOUT_ARTICLE = "File:Tube Bar Prank Calls by Zac Naoum and Punkey Doodles for the Wikimedia Foundation.webm"
        private const val VIDEO = "File:Emu War Effect by Zac Naoum and Punkey Doodles for the Wikimedia Foundation.webm"
    }
}
