package com.fatih.photoeditor.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.ui.editor.FilterLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilterLabelsTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun everyFilterHasAName() {
        for (preset in FilterCatalog.all) {
            val res = FilterLabels.resFor(preset.id)
            assertNotNull("no name for filter ${preset.id}", res)
            assertTrue(context.getString(res!!).isNotBlank())
        }
    }

    @Test
    fun theNamesAreDistinctSoTwoCardsCanBeToldApart() {
        val names = FilterCatalog.all.map { context.getString(FilterLabels.resFor(it.id)!!) }
        assertEquals(names.size, names.toSet().size)
    }
}
