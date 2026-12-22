package com.ggervzsss.gasta.app.design

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.R
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IllustrationsTest {
    @Test fun allArtworkLoadsAndFollowsTheSelectedTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val day = IllustrationPalette(context, false)
        val night = IllustrationPalette(context, true)
        val assets = R.drawable::class.java.fields.filter { it.name.startsWith("art_") }
        assertTrue(assets.size >= 62)
        for (asset in assets) {
            val id = asset.getInt(null)
            val image = day.vector(id)
            assertTrue(asset.name, image.root.size > 0)
            assertSame(asset.name, image, day.vector(id))
            assertTrue(asset.name, night.vector(id).root.size > 0)
        }
        assertNotEquals(day.vector(R.drawable.art_bus).root, night.vector(R.drawable.art_bus).root)
    }
}
