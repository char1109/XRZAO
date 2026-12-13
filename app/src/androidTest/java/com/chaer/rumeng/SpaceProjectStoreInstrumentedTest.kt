package com.chaer.rumeng

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaer.rumeng.data.SpaceProjectStore
import com.chaer.rumeng.domain.CardKind
import com.chaer.rumeng.domain.SpaceCard
import com.chaer.rumeng.domain.SpaceProject
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SpaceProjectStoreInstrumentedTest {
    @Test
    fun persistsSelectedPropAssetAndReadsExistingProjectWithoutAssetField() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferencesName = "test-space-project-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val store = SpaceProjectStore(preferences)
        val prop = SpaceCard("prop", CardKind.PROP, "玉玺", propAssetId = "imperial-seal")
        val project = SpaceProject("project", "本机作品", cards = listOf(prop))

        try {
            store.save(project)
            assertEquals(project, store.load(project.id))

            val key = "project:${project.id}"
            val legacy = JSONObject(requireNotNull(preferences.getString(key, null)))
            legacy.getJSONArray("cards").getJSONObject(0).remove("propAssetId")
            check(preferences.edit().putString(key, legacy.toString()).commit())
            assertEquals(project.copy(cards = listOf(prop.copy(propAssetId = null))), store.load(project.id))
        } finally {
            context.deleteSharedPreferences(preferencesName)
        }
    }
}
