package dev.yggdrasil.core.data.guides

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GuideFinderTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(path: String, content: String = "x"): File =
        File(tmp.root, path).apply {
            parentFile.mkdirs()
            writeText(content)
        }

    @Test fun findsFilesInAFolderNamedAfterTheGame() {
        file("Burnout Dominator/walkthrough.pdf")
        file("Burnout Dominator/notes.txt")
        file("Other Game/elsewhere.pdf")
        val found = GuideFinder.find(tmp.root, "Burnout: Dominator")
        assertEquals(listOf("notes", "walkthrough"), found.map { it.title })
        assertEquals(listOf(GuideKind.Text, GuideKind.Pdf), found.map { it.kind })
    }

    @Test fun findsLooseFilesNamedAfterTheGame() {
        file("Burnout Dominator - tracks.png")
        file("Crazy Taxi - map.jpg")
        assertEquals(listOf("Burnout Dominator - tracks"), GuideFinder.find(tmp.root, "Burnout Dominator").map { it.title })
    }

    @Test fun sharedFolderShowsForEveryGame() {
        file("_all/controller layout.webp")
        assertEquals(listOf("controller layout"), GuideFinder.find(tmp.root, "Anything").map { it.title })
    }

    @Test fun ignoresUnknownTypesAndEmptyFiles() {
        file("Game/readme.docx")
        file("Game/empty.pdf", "")
        assertEquals(emptyList<GuideFile>(), GuideFinder.find(tmp.root, "Game"))
    }

    @Test fun missingRootGivesNothing() {
        assertEquals(emptyList<GuideFile>(), GuideFinder.find(File(tmp.root, "nope"), "Game"))
    }
}
