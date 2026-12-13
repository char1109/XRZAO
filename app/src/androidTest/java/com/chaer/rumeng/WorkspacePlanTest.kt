package com.chaer.rumeng

import com.chaer.rumeng.domain.*
import com.chaer.rumeng.ui.workshop.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WorkspacePlanTest {
    @Test fun automaticChaptersPreserveCrossChapterLinksAndMedia() {
        val shots = org.json.JSONArray()
        for (index in 1..20) {
            val choices = org.json.JSONArray()
            if (index < 20) choices.put(JSONObject().put("label","下一节").put("target","s" + (index + 1)))
            shots.put(JSONObject().put("id","s" + index).put("title","第" + index + "节").put("choices",choices))
        }
        shots.getJSONObject(0).put("videoFile","file:/node1.mp4")
        val review = JSONObject().put("title","当皇帝").put("automatic",true).put("job","job1")
            .put("shots",shots).put("assetPlans",org.json.JSONArray()).put("storyboardPlans",org.json.JSONArray())
        val project = workspaceFromReview("p","当皇帝",review)
        assertEquals(20,project.cards.size)
        assertEquals(project.cards[0].position,project.cards[5].position)
        assertEquals("s1",project.entry)
        assertTrue(project.edges.any { it.source == "s5" && it.target == "s6" })
        assertEquals("file:/node1.mp4",project.cards.first().video)
        assertTrue(project.plan().getBoolean("automatic"))
    }

    @Test fun settingsAndFrameBelongToTheirNodes() {
        val review = JSONObject("""{
          "title":"宫门","outline":"递交玉玺","shots":[{"id":"arrival","title":"入宫","duration":6,"choices":[{"target":"hall","label":"入殿"}]},{"id":"hall","title":"大殿","choices":[]}],
          "assetPlans":[{"id":"gate","name":"宫门","kind":"scenes","description":"红墙","prompt":"红墙与木门"}],
          "storyboardPlans":[{"id":"arrival","references":["gate"],"imagePrompt":"宫门在正前方","videoIntent":"推门"},{"id":"hall","references":["gate"],"imagePrompt":"殿内","videoIntent":"行礼"}]
        }""")
        val project = workspaceFromReview("plan-test","想法",review)
        assertEquals("arrival",project.entry)
        assertEquals(1,project.edges.size)
        assertNull(project.mediaSpec("storyboard","arrival"))
        assertNull(project.mediaSpec("video","arrival"))
        val asset = SpaceCard("reference-gate",CardKind.REFERENCE,"宫门",image="file:/gate")
        val frame = SpaceCard("frame",CardKind.REFERENCE,"入宫首帧",image="file:/frame")
        val ready = project.copy(cards=project.cards.map { if (it.id == "arrival") it.copy(sourceCard=frame.id) else it } + asset + frame)
        val board = ready.mediaSpec("storyboard","arrival")!!
        assertEquals(listOf(asset),board.inputs)
        assertTrue(board.prompt.contains("红墙"))
        val plan = ready.plan()
        plan.rows("shots").first().put("frameSignature",board.signature)
        val current = ready.copy(creation=plan.toString())
        assertEquals(listOf(frame),current.mediaSpec("video","arrival")!!.inputs)
        assertEquals(6,current.mediaSpec("video","arrival")!!.duration)
        assertNull(current.mediaSpec("video","hall"))
        val changed = current.copy(cards=current.cards.map { if (it.id == asset.id) it.copy(image="file:/updated") else it })
        assertNull(changed.mediaSpec("video","arrival"))
    }
}
