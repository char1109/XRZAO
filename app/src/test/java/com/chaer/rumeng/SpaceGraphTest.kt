package com.chaer.rumeng
import com.chaer.rumeng.domain.*
import org.junit.Test
import org.junit.Assert.*
class SpaceGraphTest {
 @Test fun sourceImageDoesNotBecomePlaybackNode(){
  val image=SpaceCard("image",CardKind.REFERENCE,"首帧",image="https://example.com/image.png")
  val video=SpaceCard("video",CardKind.SCENE,"短片",video="https://example.com/video.mp4",sourceCard="image")
  val p=SpaceProject("generated","生成项目",entry="video",cards=listOf(image,video))
  assertEquals(listOf("video"),SpaceGraph.preview(p).nodes.map{it.id})
  assertTrue(runCatching{SpaceGraph.connect(p,StoryEdge("image","video","来源"))}.isFailure)
 }
 @Test fun newSceneRequiresVideo(){val p=SpaceProject("local","新项目",entry="a",cards=listOf(SpaceCard("a",CardKind.SCENE,"空白场景")));assertTrue(runCatching{SpaceGraph.preview(p)}.exceptionOrNull()?.message?.contains("尚无可播放视频")==true)}
 @Test fun linearStoryCanContinue(){val p=project().copy(cards=project().cards.take(2));val story=SpaceGraph.preview(SpaceGraph.connect(p,StoryEdge("a","b","继续")));val session=StorySession(story);session.confirm();session.videoEnded();session.choose(0);assertEquals("b",session.current?.id)}
 private fun project()=SpaceProject("p","故事",entry="a",cards=listOf("a","b","c").map{SpaceCard(it,CardKind.SCENE,it,video="https://example.com/$it.mp4")})
 @Test fun branchPreview(){var p=SpaceGraph.connect(project(),StoryEdge("a","b","前进"));p=SpaceGraph.connect(p,StoryEdge("a","c","留下"));assertEquals(2,SpaceGraph.preview(p).nodes.first().choices.size)}
 @Test fun rejectCycle(){val p=SpaceGraph.connect(project(),StoryEdge("a","b","前进"));assertTrue(runCatching{SpaceGraph.connect(p,StoryEdge("b","a","返回"))}.isFailure)}
 @Test fun highlightsOnlyConnectableCards(){
  val initial=project()
  val withReference=initial.copy(cards=initial.cards+SpaceCard("image",CardKind.REFERENCE,"首帧"))
  val linked=SpaceGraph.connect(withReference,StoryEdge("a","b","前进"))
  assertEquals(setOf("c"),SpaceGraph.linkTargets(linked,"a"))
  assertEquals(setOf("c"),SpaceGraph.linkTargets(linked,"b"))
  assertTrue(SpaceGraph.linkTargets(linked,"image").isEmpty())
 }
 @Test fun highlightsOnlyNewPropBindings() {
  val initial = project()
  val prop = SpaceCard("prop", CardKind.PROP, "道具", attachedTo = "a", sourceCard = "b")
  val linked = initial.copy(cards = initial.cards + prop)
  assertFalse("prop" in SpaceGraph.linkTargets(linked, "a"))
  assertEquals(setOf("c"), SpaceGraph.linkTargets(linked, "prop"))
 }
 @Test fun previewIdentifiesReachableSceneWithMissingVideo(){
  val initial=project()
  val missingVideo=initial.copy(cards=initial.cards.map{if(it.id=="b")it.copy(video=null)else it})
  val linked=SpaceGraph.connect(missingVideo,StoryEdge("a","b","前进"))
  val problem=runCatching{SpaceGraph.preview(linked)}.exceptionOrNull() as PreviewProblem
  assertEquals("b",problem.cardId)
 }
 @Test fun previewOnlyConnectedScenes(){assertEquals(listOf("a"),SpaceGraph.preview(project()).nodes.map{it.id})}
 @Test fun workbenchPreviewsUseMono180() {
  val initial = project()
  val scene = initial.cards.first()
  val clip = SpaceGraph.previewClip(initial, scene.id, scene.title, scene.video!!)
  val story = SpaceGraph.preview(initial)
  assertEquals("180-eq", clip.projection)
  assertEquals("mono", clip.eyes)
  assertEquals("180-eq", story.projection)
  assertEquals("mono", story.eyes)
 }
 @Test fun legacy360ProjectsAreRejectedByBothPreviewPaths() {
  val legacy = project().copy(projection = Projection.EQUIRECT_360)
  val scene = legacy.cards.first()
  val clipError = runCatching { SpaceGraph.previewClip(legacy, scene.id, scene.title, scene.video!!) }.exceptionOrNull()
  val storyError = runCatching { SpaceGraph.preview(legacy) }.exceptionOrNull()
  assertTrue(clipError is PreviewProblem)
  assertTrue(storyError is PreviewProblem)
  assertEquals(WORKBENCH_PREVIEW_FORMAT, clipError?.message)
  assertEquals(WORKBENCH_PREVIEW_FORMAT, storyError?.message)
 }
 @Test fun deletionCleansEdges(){val p=SpaceGraph.connect(project(),StoryEdge("a","b","前进"));assertTrue(SpaceGraph.remove(p,"b").edges.isEmpty())}
 @Test fun cancelledGrabRestoresPosition(){var p=project();val initial=p.cards.first().position;val c=CardInteractionController({p},{p=it});c.beginGrab("a");c.move(CardPosition(1f,2f,-3f));c.endGrab(true);assertEquals(initial,p.cards.first().position)}
}
