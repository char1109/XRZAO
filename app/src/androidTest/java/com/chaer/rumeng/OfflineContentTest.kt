package com.chaer.rumeng

import androidx.test.platform.app.InstrumentationRegistry
import com.chaer.rumeng.data.OfflineContent
import com.chaer.rumeng.ui.workshop.workspaceFromReview
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URI

class OfflineContentTest {
    @Test fun bundledExamplesOpenWithLocalMedia() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cards = OfflineContent.gallery(context)
        assertEquals(4, cards.size)
        for (card in cards) {
            val story = requireNotNull(OfflineContent.story(context,card.id))
            assertTrue(story.nodes.isNotEmpty())
            assertTrue(story.nodes.any { it.id == story.entry })
            for (node in story.nodes) {
                assertEquals("file",URI(node.video).scheme)
                assertTrue(File(URI(node.video)).length() > 0L)
                assertTrue(node.choices.all { choice -> story.nodes.any { it.id == choice.target } })
            }
        }
        val review = OfflineContent.review(context)
        val project = workspaceFromReview("offline-test","",review)
        val scenes = project.cards.filter { it.video != null }
        assertEquals(8, scenes.size)
        assertTrue(scenes.all { it.image != null && File(URI(it.image)).isFile })
        assertTrue(project.edges.isNotEmpty())
        val models=review.getJSONArray("models3d")
        assertEquals(3,models.length())
        for(i in 0 until models.length()){
            val model=models.getJSONObject(i)
            assertTrue(model.getString("interaction") in listOf("点击","抓取"))
            assertTrue(project.edges.any { it.source==model.getString("sceneId") && it.target==model.getString("targetSceneId") })
        }
    }
}
