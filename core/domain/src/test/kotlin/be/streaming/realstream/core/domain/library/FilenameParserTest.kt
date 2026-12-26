package be.streaming.realstream.core.domain.library

import be.streaming.realstream.core.domain.model.ParsedFilename
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameParserTest {

    // === SÉRIES (pattern SxxEyy) ===

    @Test
    fun `parses series SxxEyy classic`() {
        val r = FilenameParser.parse("Pekin.express.S22E09.VOF.1080p.WEB.AAC2.0.H264-TFA.mkv")
        assertTrue(r is ParsedFilename.TvEpisode)
        r as ParsedFilename.TvEpisode
        assertEquals("Pekin express", r.title)
        assertEquals(22, r.seasonNumber)
        assertEquals(9, r.episodeNumber)
    }

    @Test
    fun `parses series SxxEyy with separator dot`() {
        val r = FilenameParser.parse("Breaking.Bad.S05E14.Ozymandias.1080p.BluRay.x264-DEMAND.mkv") as ParsedFilename.TvEpisode
        assertEquals("Breaking Bad", r.title)
        assertEquals(5, r.seasonNumber)
        assertEquals(14, r.episodeNumber)
    }

    @Test
    fun `parses series SxxEyy lowercase`() {
        val r = FilenameParser.parse("the.office.s03e08.dvdrip.xvid-fov.avi") as ParsedFilename.TvEpisode
        assertEquals("the office", r.title)
        assertEquals(3, r.seasonNumber)
        assertEquals(8, r.episodeNumber)
    }

    @Test
    fun `parses series with year in title`() {
        val r = FilenameParser.parse("Doctor.Who.2005.S04E13.HDTV.x264-FoV.mkv") as ParsedFilename.TvEpisode
        assertEquals("Doctor Who", r.title)
        assertEquals(2005, r.year)
        assertEquals(4, r.seasonNumber)
    }

    @Test
    fun `parses three-digit episode`() {
        val r = FilenameParser.parse("Naruto.S01E180.1080p.WEB-DL.AAC.x265-Group.mkv") as ParsedFilename.TvEpisode
        assertEquals(1, r.seasonNumber)
        assertEquals(180, r.episodeNumber)
    }

    // === ANIME (fansub bracket format) ===

    @Test
    fun `parses anime fansub format`() {
        val r = FilenameParser.parse("[Erai-raws] Frieren - 12 [1080p][HEVC].mkv") as ParsedFilename.TvEpisode
        assertEquals("Frieren", r.title)
        assertEquals(1, r.seasonNumber)
        assertEquals(12, r.episodeNumber)
    }

    @Test
    fun `parses anime with version suffix`() {
        val r = FilenameParser.parse("[SubsPlease] Bleach - 03 (1080p).mkv") as ParsedFilename.TvEpisode
        assertEquals("Bleach", r.title)
        assertEquals(3, r.episodeNumber)
    }

    // === FILMS ===

    @Test
    fun `parses movie with year`() {
        val r = FilenameParser.parse("Inception.2010.1080p.BluRay.x264-SPARKS.mkv") as ParsedFilename.Movie
        assertEquals("Inception", r.title)
        assertEquals(2010, r.year)
    }

    @Test
    fun `parses movie French VOSTFR`() {
        val r = FilenameParser.parse("Le.Fabuleux.Destin.D.Amelie.Poulain.2001.MULTi.VFF.1080p.BluRay.x264-FwD.mkv") as ParsedFilename.Movie
        assertEquals("Le Fabuleux Destin D Amelie Poulain", r.title)
        assertEquals(2001, r.year)
    }

    @Test
    fun `parses movie with extended cut tag`() {
        val r = FilenameParser.parse("The.Lord.of.the.Rings.2003.EXTENDED.2160p.UHD.BluRay.HEVC.TrueHD-WhiteRabbit.mkv") as ParsedFilename.Movie
        assertTrue(r.title.contains("Lord"))
        assertEquals(2003, r.year)
    }

    @Test
    fun `parses movie without year fallback`() {
        val r = FilenameParser.parse("Some.Random.Movie.mkv") as ParsedFilename.Movie
        assertEquals("Some Random Movie", r.title)
        assertNull(r.year)
    }

    @Test
    fun `keeps last year when title contains a year`() {
        // Saga avec année dans le titre + année du film : on garde la DERNIÈRE année comme metadata
        val r = FilenameParser.parse("Blade.Runner.2049.2017.1080p.BluRay.x264.mkv") as ParsedFilename.Movie
        assertEquals(2017, r.year)
        // Le titre garde "2049" car c'est ce qui précède l'année 2017
        assertTrue("Title should contain 'Blade Runner', got: ${r.title}", r.title.contains("Blade Runner"))
        assertTrue("Title should contain '2049', got: ${r.title}", r.title.contains("2049"))
    }

    // === SAISONS COMPLÈTES ===

    @Test
    fun `parses complete season SXX without episode`() {
        val r = FilenameParser.parse("Breaking.Bad.S01.COMPLETE.1080p.BluRay.x264.mkv")
        assertTrue("Expected TvSeason, got: ${r::class.simpleName}", r is ParsedFilename.TvSeason)
        r as ParsedFilename.TvSeason
        assertEquals("Breaking Bad", r.title)
        assertEquals(1, r.seasonNumber)
    }

    @Test
    fun `parses complete season pack no explicit COMPLETE tag`() {
        val r = FilenameParser.parse("Game.of.Thrones.S03.1080p.BluRay.x264-GROUP")
        assertTrue(r is ParsedFilename.TvSeason)
        r as ParsedFilename.TvSeason
        assertEquals("Game of Thrones", r.title)
        assertEquals(3, r.seasonNumber)
    }

    @Test
    fun `parses Season N word pattern`() {
        val r = FilenameParser.parse("Stranger.Things.Season.2.1080p.WEB-DL")
        assertTrue(r is ParsedFilename.TvSeason)
        r as ParsedFilename.TvSeason
        assertEquals(2, r.seasonNumber)
    }

    @Test
    fun `SxxEyy still takes priority over season-only`() {
        val r = FilenameParser.parse("Breaking.Bad.S05E14.1080p.mkv")
        assertTrue(r is ParsedFilename.TvEpisode)
        r as ParsedFilename.TvEpisode
        assertEquals(5, r.seasonNumber)
        assertEquals(14, r.episodeNumber)
    }

    // === EDGE CASES ===

    @Test
    fun `handles uppercase extension`() {
        val r = FilenameParser.parse("Movie.2020.1080p.MKV") as ParsedFilename.Movie
        assertEquals("Movie", r.title)
    }

    @Test
    fun `handles repack and proper tags`() {
        val r = FilenameParser.parse("Show.S01E01.PROPER.REPACK.1080p.WEB-DL.x264-GROUP.mkv") as ParsedFilename.TvEpisode
        assertEquals("Show", r.title)
    }

    @Test
    fun `strips release group at end`() {
        val r = FilenameParser.parse("Movie.2020.1080p.BluRay.x264-SPARKS.mkv") as ParsedFilename.Movie
        assertTrue("Title should not contain SPARKS, got: ${r.title}", !r.title.contains("SPARKS"))
    }

    @Test
    fun `does not crash on filename without extension`() {
        val r = FilenameParser.parse("Just.A.Title")
        assertTrue(r is ParsedFilename.Movie)
    }

    // === SITES (préfixe ajouté au titre) ===

    @Test
    fun `the name of a site in front of the title is dropped`() {
        assertEquals("Dune", FilenameParser.parse("[ Torrent911.me ] Dune.2021.MULTi.1080p.mkv").title)
        assertEquals("Dune", FilenameParser.parse("www.Torrent9.tv - Dune.2021.FRENCH.mkv").title)
        val movie = FilenameParser.parse("[ Torrent911.me ] Dune 2021 10bit 1080p.mkv")
        assertEquals("Un film n'est pas l'épisode 202", ParsedFilename.Movie("Dune", 2021), movie)
    }

    @Test
    fun `parses series 1x05`() {
        assertEquals(ParsedFilename.TvEpisode("The Wire", null, 1, 5), FilenameParser.parse("The Wire - 1x05 - The Pager.avi"))
        assertTrue(FilenameParser.parse("Film.2020.1920x1080.mkv") is ParsedFilename.Movie)
    }
}
