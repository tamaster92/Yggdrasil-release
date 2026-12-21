package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class LaunchBoxParserTest {
    private class Collect : LaunchBoxSink {
        val games = mutableListOf<LbGame>()
        val names = mutableListOf<Pair<Long, String>>()
        val images = mutableListOf<Triple<Long, Int, String>>()

        override fun game(game: LbGame) {
            games += game
        }

        override fun alternateName(gameId: Long, name: String) {
            names += gameId to name
        }

        override fun image(gameId: Long, kind: Int, file: String, region: String) {
            images += Triple(gameId, kind, file)
        }
    }

    private val xml =
        """<?xml version="1.0" standalone="yes"?>
<LaunchBox>
  <Game>
    <Name>Advanced Dungeons &amp; Dragons: DeathKeep</Name>
    <ReleaseYear>1995</ReleaseYear>
    <Overview>A "shooter" &lt;of&gt; sorts.
Second line.</Overview>
    <DatabaseID>10</DatabaseID>
    <Platform>Sony Playstation</Platform>
    <Genres>Role-Playing; Shooter</Genres>
    <Developer>Dev</Developer>
    <Publisher>Pub</Publisher>
  </Game>
  <Game>
    <Name>Dated Only</Name>
    <ReleaseDate>2026-05-22</ReleaseDate>
    <DatabaseID>11</DatabaseID>
    <Platform>Sony Playstation</Platform>
    <Genres />
  </Game>
  <Game>
    <Name>Ignored Platform Game</Name>
    <DatabaseID>12</DatabaseID>
    <Platform>3DO Interactive Multiplayer</Platform>
  </Game>
  <GameAlternateName>
    <AlternateName>DeathKeep</AlternateName>
    <DatabaseID>10</DatabaseID>
  </GameAlternateName>
  <GameAlternateName>
    <AlternateName>Not Kept</AlternateName>
    <DatabaseID>12</DatabaseID>
  </GameAlternateName>
  <GameImage>
    <DatabaseID>10</DatabaseID>
    <FileName>front.jpg</FileName>
    <Type>Box - Front</Type>
    <Region>Europe</Region>
  </GameImage>
  <GameImage>
    <DatabaseID>10</DatabaseID>
    <FileName>spine.jpg</FileName>
    <Type>Box - Spine</Type>
  </GameImage>
  <GameImage>
    <DatabaseID>12</DatabaseID>
    <FileName>other.jpg</FileName>
    <Type>Box - Front</Type>
  </GameImage>
</LaunchBox>
"""

    private fun run(): Collect {
        val sink = Collect()
        LaunchBoxParser.parse(StringReader(xml), sink) { it == "Sony Playstation" }
        return sink
    }

    @Test
    fun readsGamesOnWantedPlatformsAndDecodesText() {
        val games = run().games
        assertEquals(listOf(10L, 11L), games.map { it.id })
        assertEquals("Advanced Dungeons & Dragons: DeathKeep", games[0].name)
        assertEquals("A \"shooter\" <of> sorts.\nSecond line.", games[0].overview)
        assertEquals(1995, games[0].year)
        assertEquals("Role-Playing; Shooter", games[0].genres)
        assertEquals("Pub", games[0].publisher)
    }

    @Test
    fun theYearFallsBackToTheReleaseDate() {
        assertEquals(2026, run().games[1].year)
        assertEquals("", run().games[1].genres)
    }

    @Test
    fun keepsNamesAndPicturesOnlyForKeptGamesAndKnownKinds() {
        val sink = run()
        assertEquals(listOf(10L to "DeathKeep"), sink.names)
        assertEquals(listOf(Triple(10L, LbImageKind.BOX_FRONT, "front.jpg")), sink.images)
        assertTrue(sink.images.none { it.third == "spine.jpg" || it.third == "other.jpg" })
    }

    @Test
    fun everyPlatformInTheMapIsKept() {
        assertTrue(LaunchBoxPlatforms.isWanted("Sony Playstation 2"))
        assertEquals("Sega Genesis", LaunchBoxPlatforms.of("genesis"))
        assertEquals(null, LaunchBoxPlatforms.of("unknown"))
    }
}
