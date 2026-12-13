package com.chaer.rumeng

import com.chaer.rumeng.data.CreationDraft
import com.chaer.rumeng.data.draftImagePrompt
import org.junit.Assert.*
import org.junit.Test

class WorkshopPromptTest {
 @Test fun hemisphereDoesNotRequireWrapping(){
  val text=draftImagePrompt(CreationDraft(idea="冬日湖畔",projection="180-eq"))
  assertTrue(text.contains("严格1:1"))
  assertTrue(text.contains("不强行首尾拼接"))
  assertFalse(text.contains("严格2:1"))
  assertTrue(text.contains("冬日湖畔"))
 }
 @Test fun legacyDraftUsesHemispherePrompt(){
  val text=draftImagePrompt(CreationDraft(projection="360"))
  assertFalse(text.contains("严格2:1"))
  assertFalse(text.contains("左右边缘代表同一个方向"))
  assertTrue(text.contains("不强行首尾拼接"))
 }
}
