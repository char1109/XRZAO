package com.chaer.rumeng

import com.chaer.rumeng.domain.*
import org.junit.Assert.*
import org.junit.Test

class PropFlowTest {
 @Test fun unconnectedDraftDoesNotBlockPropPreview(){
  val input=project().copy(edges=emptyList(),cards=project().cards+SpaceCard("draft",CardKind.SCENE,"未使用片段"))
  assertEquals(listOf("a","b"),SpaceGraph.preview(input).nodes.map{it.id})
 }
 @Test fun portsConnectSceneThroughProp(){
  val initial=project().copy(edges=emptyList(),cards=project().cards.map{if(it.kind==CardKind.PROP)it.copy(attachedTo=null,sourceCard=null)else it})
  val attached=SpaceGraph.connect(initial,StoryEdge("a","prop","继续"))
  val connected=SpaceGraph.connect(attached,StoryEdge("prop","b","继续"))
  assertEquals("b",SpaceGraph.preview(connected).nodes.first().choices.single().target)
  val deleted=SpaceGraph.remove(connected,"b")
  assertNull(deleted.cards.first{it.id=="prop"}.sourceCard)
  assertTrue(deleted.edges.isEmpty())
 }
 private fun project()=SpaceProject("p","道具剧情",entry="a",cards=listOf(
  SpaceCard("a",CardKind.SCENE,"开场",video="a.mp4"),
  SpaceCard("b",CardKind.SCENE,"后续",video="b.mp4"),
  SpaceCard("prop",CardKind.PROP,"能量球",sourceCard="b",attachedTo="a")
 ),edges=listOf(StoryEdge("a","b","拿起能量球")))
 @Test fun propWaitsForInteractionAndContinues(){
  val story=SpaceGraph.preview(project())
  assertEquals(2,story.nodes.size)
  val session=StorySession(story)
  session.confirm();session.videoEnded()
  assertEquals(Phase.CHOOSING,session.phase)
  assertEquals("a",session.current?.id)
  session.choose(0)
  assertEquals("b",session.current?.id)
  assertEquals(Phase.PLAYING,session.phase)
 }
 @Test fun visiblePropBindingsWorkWithoutHiddenEdge(){
  val story=SpaceGraph.preview(project().copy(edges=emptyList()))
  assertEquals("b",story.nodes.first{it.id=="a"}.choices.single().target)
 }
 @Test(expected=IllegalArgumentException::class) fun propCycleIsRejected(){
  SpaceGraph.preview(project().copy(edges=listOf(StoryEdge("b","a","返回"))))
 }
 @Test(expected=IllegalArgumentException::class) fun missingPropTargetBlocksPreview(){
  SpaceGraph.preview(project().copy(cards=project().cards.map{if(it.kind==CardKind.PROP)it.copy(sourceCard=null)else it}))
 }
}
