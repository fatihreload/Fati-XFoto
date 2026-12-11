package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorBalance
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.ColorWheels
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurveChannel
import com.fatih.photoeditor.domain.model.Curves
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.Wheel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ColorGradingCodecTest {

    private val rich = EditState(
        orientation = Orientation(3, true),
        crop = CropRect(0.1f, 0.2f, 0.8f, 0.9f),
        adjustments = Adjustments(exposure = -20, tint = 15),
        grading = ColorGrading(
            hsl = HslSettings.None
                .with(HslBand.ORANGE, HslChannel.SATURATION, -35)
                .with(HslBand.MAGENTA, HslChannel.HUE, 100),
            curves = Curves.None
                .with(CurveChannel.MASTER, Curve.Identity.insert(250, 180).insert(760, 840))
                .with(CurveChannel.BLUE, Curve.Identity.move(0, 0, 120).move(1, 1000, 900)),
            wheels = ColorWheels(Wheel(210, 40, -10), Wheel(), Wheel(35, 55, 20), Wheel(359, 5, 0)),
            balance = ColorBalance(BalanceRange(10, -20, 30), BalanceRange(), BalanceRange(-100, 100, 0), false),
            lut = LutSelection("3fa9c1.cube", 65),
        ),
    )

    @Test
    fun aFullGradingSurvivesSavingAndLoading() {
        assertEquals(rich, EditStateCodec.decode(EditStateCodec.encode(rich)))
    }

    @Test
    fun aSessionCarriesItsGrading() {
        val session = EditSession("content://x/1", "foto.jpg", rich, 42L)
        val decoded = EditSessionCodec.decode("content://x/1", EditSessionCodec.encode(session))
        assertEquals(rich, decoded?.state)
    }

    @Test
    fun builtInLutIdsAreAllowed() {
        val state = EditState(grading = ColorGrading(lut = LutSelection("builtin:warm-film", 100)))
        assertEquals(state, EditStateCodec.decode(EditStateCodec.encode(state)))
    }

    @Test
    fun oldSavesStillOpenWithoutGrading() {
        val v1 = "v1;1;0;0.0;0.0;1.0;1.0"
        val v2 = "v2;1;0;0.0;0.0;1.0;1.0;5,0,0,0,0,0,0,0,0,0,0"
        assertEquals(ColorGrading.None, EditStateCodec.decode(v1)?.grading)
        assertEquals(ColorGrading.None, EditStateCodec.decode(v2)?.grading)
        assertEquals(5, EditStateCodec.decode(v2)?.adjustments?.exposure)
    }

    private fun parts(): MutableList<String> = EditStateCodec.encode(rich).split(';').toMutableList()

    private fun broken(index: Int, value: String): EditState? {
        val p = parts()
        p[index] = value
        return EditStateCodec.decode(p.joinToString(";"))
    }

    @Test
    fun damagedGradingIsRejectedNotCrashed() {
        assertNotNull(broken(8, parts()[8]))
        assertNull("hsl count", broken(8, "1,2,3"))
        assertNull("hsl text", broken(8, List(24) { "x" }.joinToString(",")))
        assertNull("hsl range", broken(8, List(24) { "500" }.joinToString(",")))
        assertNull("curve count", broken(9, "0:0,1000:1000"))
        assertNull("curve shape", broken(9, List(4) { "0:0,500:5000,1000:1000" }.joinToString("|")))
        assertNull("curve ends", broken(9, List(4) { "10:0,1000:1000" }.joinToString("|")))
        assertNull("curve text", broken(9, List(4) { "0:0,a:b,1000:1000" }.joinToString("|")))
        assertNull("curve pair", broken(9, List(4) { "0-0,1000-1000" }.joinToString("|")))
        assertNull("wheel count", broken(10, "1,2,3"))
        assertNull("wheel hue", broken(10, List(4) { "360,0,0" }.joinToString(",")))
        assertNull("balance count", broken(11, "1,2,3"))
        assertNull("balance flag", broken(11, "0,0,0,0,0,0,0,0,0,7"))
        assertNull("balance range", broken(11, "999,0,0,0,0,0,0,0,0,1"))
        assertNull("lut shape", broken(12, "abc"))
        assertNull("lut strength", broken(12, "abc,200"))
        assertNull("lut id", broken(12, "a b,50"))
        assertNull("lut number", broken(12, "abc,x"))
        assertNull("missing field", EditStateCodec.decode(parts().dropLast(1).joinToString(";")))
    }
}
