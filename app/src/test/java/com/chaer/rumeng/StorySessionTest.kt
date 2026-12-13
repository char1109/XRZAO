package com.chaer.rumeng

import com.chaer.rumeng.domain.*
import org.junit.Assert.*
import org.junit.Test

class StorySessionTest {
    @Test fun choosingAndEndingRetainSceneUntilExplicitExit() {
        val s=session();assertNull(s.displayedVideo());s.confirm()
        s.videoEnded();assertEquals("a.mp4",s.displayedVideo())
        s.choose(1);s.videoEnded();assertEquals("c.mp4",s.displayedVideo())
        s.restart();assertEquals(Phase.PLAYING,s.phase);assertEquals("a.mp4",s.displayedVideo());assertTrue(s.affinity.isEmpty())
        s.close();assertNull(s.displayedVideo())
    }
    private fun session() = StorySession(Story("story","测试","a",listOf(
        Node("a","开场","a.mp4",SystemInfo("旅人","店主","获得信任"),listOf(Choice("帮助","b",20),Choice("离开","c",-10))),
        Node("b","结局一","b.mp4"),Node("c","结局二","c.mp4"))))
    @Test fun confirmationPrecedesMediaAndChoiceChangesTarget() {
        val s=session();assertNull(s.current);s.confirm();assertEquals(Phase.PLAYING,s.phase)
        assertEquals("a",s.current?.id);s.videoEnded();s.choose(0)
        assertEquals("b",s.current?.id);assertEquals(70,s.affinity["店主"])
        s.videoEnded();assertEquals(Phase.ENDING,s.phase)
    }
    @Test fun cancelNeverStartsStory() { val s=session();s.close();assertNull(s.current);assertEquals(Phase.CLOSED,s.phase) }
    @Test(expected=IllegalStateException::class) fun cannotChooseTwice() { val s=session();s.confirm();s.videoEnded();s.choose(0);s.choose(0) }
    @Test fun twoClipTestAdvancesWithoutInventingAffinity() {
        val s=StorySession(Story("s","test","a",listOf(Node("a","one","1"),Node("b","two","2")),true))
        s.confirm();s.videoEnded();assertEquals("b",s.current?.id);assertTrue(s.affinity.isEmpty())
    }
}
