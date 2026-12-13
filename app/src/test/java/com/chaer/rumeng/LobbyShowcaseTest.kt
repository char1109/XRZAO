package com.chaer.rumeng

import com.chaer.rumeng.content.lobbyShowcase
import com.chaer.rumeng.content.workbenchShowcase
import com.chaer.rumeng.domain.Choice
import com.chaer.rumeng.domain.Node
import com.chaer.rumeng.domain.Phase
import com.chaer.rumeng.domain.Story
import com.chaer.rumeng.domain.StorySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LobbyShowcaseTest {
    @Test fun reversingPublishedChoiceOrderKeepsEachSpatialTargetBoundToItsOriginalClip() {
        for (story in listOf(emperor, general)) {
            val session = enterStory(story, listOf(story.right, story.left))
            session.videoEnded()

            val showcase = requireNotNull(lobbyShowcase(session))
            assertEquals(story.left.label, showcase.left.title)
            assertEquals(story.left.target, showcase.left.target)
            assertEquals(story.right.label, showcase.right.title)
            assertEquals(story.right.target, showcase.right.target)
        }
    }

    @Test fun incompleteOrInactiveBranchesKeepTheDefaultPlayer() {
        val missingTarget = enterStory(emperor, listOf(emperor.left))
        missingTarget.videoEnded()
        assertNull(lobbyShowcase(missingTarget))

        val complete = enterStory(general, listOf(general.left, general.right))
        assertNull(lobbyShowcase(complete))
        complete.videoEnded()
        complete.choose(0)
        complete.videoEnded()
        assertNull(lobbyShowcase(complete))
    }

    @Test fun workbenchUsesEditedLabelsAndStableTargetsOnlyForTheOpeningDecision() {
        for (story in listOf(emperor, general)) {
            val left = Choice("修改后的左侧选择", story.left.target)
            val right = Choice("修改后的右侧选择", story.right.target)
            val session = enterStory(story, listOf(right, left))
            assertNull(workbenchShowcase(session, hasAuthoredProp = false))
            session.videoEnded()

            val showcase = requireNotNull(workbenchShowcase(session, hasAuthoredProp = false))
            assertEquals(left.target, showcase.left.target)
            assertEquals(left.label, showcase.left.title)
            assertEquals(right.target, showcase.right.target)
            assertEquals(right.label, showcase.right.title)
            assertNull(workbenchShowcase(session, hasAuthoredProp = true))

            session.choose(0)
            session.videoEnded()
            assertNull(workbenchShowcase(session, hasAuthoredProp = false))
        }
    }

    @Test fun workbenchLeavesMovedOpeningOrEditedBranchTargetsToTheDraftGraph() {
        val originalChoices = listOf(emperor.left, emperor.right)
        val editedSessions = listOf(
            enterStory(emperor.copy(entry = "new-opening"), originalChoices),
            enterStory(emperor, listOf(emperor.left, Choice("自定义分支", "new-target"))),
            enterStory(emperor, originalChoices + Choice("第三个分支", "third-target")),
            enterStory(emperor, listOf(emperor.right)),
            enterStory(emperor, emptyList()),
        )
        for (session in editedSessions) {
            session.videoEnded()
            assertNull(workbenchShowcase(session, hasAuthoredProp = false))
        }
    }

    @Test fun bossCompletesItsOneClipBeforeOfferingTwoDistinctLocalReceipts() {
        val office = Node("df19de2c43ddf0bd702a832e", "总裁办公室", "office.mp4")
        val session = StorySession(
            Story("463c3e93a4c7e4c31e8489ff", "今天，公司由你做主", office.id, listOf(office)),
        )
        session.confirm()
        assertNull(lobbyShowcase(session))

        session.videoEnded()
        val showcase = requireNotNull(lobbyShowcase(session))
        assertEquals(Phase.ENDING, session.phase)
        assertNull(workbenchShowcase(session, hasAuthoredProp = false))
        assertEquals("office.mp4", session.displayedVideo())
        assertTrue(office.choices.isEmpty())
        assertEquals("签发", showcase.left.title)
        assertEquals("退回复核", showcase.right.title)
        assertNull(showcase.left.target)
        assertNull(showcase.right.target)
        assertNotNull(showcase.left.receipt)
        assertNotNull(showcase.right.receipt)
        assertNotEquals(showcase.left.receipt, showcase.right.receipt)
    }

    private fun enterStory(story: BranchingStory, choices: List<Choice>): StorySession {
        val opening = Node(story.entry, "开场", "opening.mp4", choices = choices)
        val endings = choices.map { choice -> Node(choice.target, choice.label, "${choice.target}.mp4") }
        return StorySession(Story(story.id, story.title, story.entry, listOf(opening) + endings)).apply {
            confirm()
        }
    }

    private data class BranchingStory(val id: String, val title: String, val entry: String, val left: Choice, val right: Choice)

    private val emperor = BranchingStory(
        "1c1406a720fd6a693df07501", "醒来，朕已登基｜皇帝的一天", "af53ab939d912930898a9f36",
        Choice("移驾赏舞", "99f80ee4fca100bf46676d50"),
        Choice("上朝听政", "feea1bf3a7e5f28c201f864c"),
    )

    private val general = BranchingStory(
        "6d2225e597417c3e058065d4", "垓下风声：以西楚霸王之眼决断", "c36d6a1953129891a270f8e1",
        Choice("带残部突围", "ef7f232e9a51e1eb55e25396"),
        Choice("留下稳住阵线", "8bd0b60f5cee9f4758efea6b"),
    )
}
