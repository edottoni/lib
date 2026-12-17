package br.com.estudos.app.domain.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTest {
    private val id = "dQw4w9WgXcQ"

    @Test
    fun acceptsAllCommonVideoFormats() {
        val urls = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtube.com/watch?v=$id&t=42s&utm_source=x",
            "https://m.youtube.com/watch?feature=share&v=$id",
            "https://music.youtube.com/watch?v=$id",
            "https://youtu.be/$id?si=abc",
            "youtu.be/$id",
            "www.youtube.com/watch?v=$id",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube.com/live/$id?feature=share",
            "  https://www.youtube.com/watch?v=$id#t=10  "
        )
        urls.forEach { u ->
            val ref = YouTubeUrl.parse(u)
            assertEquals(u, YouTubeKind.VIDEO, ref?.kind)
            assertEquals(u, id, ref?.id)
            assertEquals("https://www.youtube.com/watch?v=$id", ref?.canonicalUrl)
        }
    }

    @Test
    fun videoInsidePlaylistKeepsBothIds() {
        val ref = YouTubeUrl.parse("https://www.youtube.com/watch?v=$id&list=PLabcdefghij123")
        assertEquals(id, ref?.id)
        assertEquals("PLabcdefghij123", ref?.playlistId)
    }

    @Test
    fun recognizesPlaylists() {
        val ref = YouTubeUrl.parse("https://www.youtube.com/playlist?list=PLabcdefghij123&si=zzz")
        assertEquals(YouTubeKind.PLAYLIST, ref?.kind)
        assertEquals("PLabcdefghij123", ref?.id)
        assertEquals("https://www.youtube.com/playlist?list=PLabcdefghij123", ref?.canonicalUrl)
    }

    @Test
    fun rejectsOtherSitesAndBrokenLinks() {
        listOf(
            "", "texto qualquer", "https://exemplo.com/watch?v=$id", "ftp://youtube.com/watch?v=$id",
            "https://www.youtube.com/watch?v=curto", "https://www.youtube.com/", "https://youtu.be/",
            "javascript:alert(1)", "https://www.youtube.com.falso.com/watch?v=$id"
        ).forEach { assertNull(it, YouTubeUrl.parse(it)) }
    }

    @Test
    fun oEmbedReadsTitleAndThumbnailWithEscapes() {
        val json = "{\"title\":\"Aula \\\"básica\\\" de Libras \\u00e7\",\"author_name\":\"X\",\"thumbnail_url\":\"https:\\/\\/i.ytimg.com\\/vi\\/$id\\/hqdefault.jpg\"}"
        val info = OEmbed.parse(json)
        assertEquals("Aula \"básica\" de Libras ç", info?.title)
        assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", info?.thumbnailUrl)
        assertNull(OEmbed.parse("{}"))
        assertNull(OEmbed.parse("não é json"))
    }

    @Test
    fun typedTitleAlwaysWins() {
        assertEquals(VideoTitle.Choice("Meu título", true), VideoTitle.resolve("  Meu título ", "Título do YouTube"))
        assertEquals(VideoTitle.Choice("Título do YouTube", false), VideoTitle.resolve("   ", "Título do YouTube"))
        assertEquals(VideoTitle.Choice("Vídeo do YouTube", false), VideoTitle.resolve("", null))
    }

    @Test
    fun thumbnailCandidatesComeFromTheVideoId() {
        val ref = YouTubeUrl.parse("youtu.be/$id")!!
        assertTrue(ref.thumbnailUrls.first().contains("/vi/$id/"))
        assertEquals(3, ref.thumbnailUrls.size)
    }
}
