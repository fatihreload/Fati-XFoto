package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayersCodecTest {

    private fun p(x: Float, y: Float) = MaskPoint(x, y)

    private val rich: Layers = run {
        val mask = LayerMask(
            true,
            listOf(
                MaskOp.Stroke(MaskMode.REVEAL, listOf(p(0.1f, 0.2f), p(0.1234f, 0.5f), p(-0.2f, 1.3f)), 0.0425f, 70, 90),
                MaskOp.Region(MaskMode.HIDE, listOf(p(0.2f, 0.2f), p(0.8f, 0.2f), p(0.5f, 0.9f)), 0.05f, true),
                MaskOp.ColorRange(MaskMode.REVEAL, 220, 30, 30, 25, 40, true),
                MaskOp.Invert,
            ),
        )
        Layers.fromParts(
            listOf(
                Layer("L1", LayerSource.Image("abcdefgh12", 2560, 1440), LayerTransform(0.31f, 0.62f, 0.8f, -33.5f, flipH = true), 64, BlendMode.SOFT_LIGHT, true, mask),
                Layer("L3", LayerSource.BaseCopy, LayerTransform(), 100, BlendMode.MULTIPLY, false, LayerMask()),
                Layer("L4", LayerSource.Image("zz99zz99zz", 10, 10), LayerTransform(1.5f, -0.5f, 0.02f, 180f, flipV = true), 0, BlendMode.LUMINOSITY, true, null),
            ),
            nextId = 7,
        )!!
    }

    private fun state(layers: Layers = rich) = EditState(layers = layers)

    private fun layersPart(state: EditState = state()): String = EditStateCodec.encode(state).split(';')[16]

    private fun decodeWith(layersText: String): EditState? {
        val parts = EditStateCodec.encode(state()).split(';').toMutableList()
        parts[16] = layersText
        return EditStateCodec.decode(parts.joinToString(";"))
    }

    @Test
    fun layersSurviveSavingAndLoading() {
        assertEquals(state(), EditStateCodec.decode(EditStateCodec.encode(state())))
    }

    @Test
    fun noLayersAreSavedAsADash() {
        assertEquals("-", layersPart(EditState.Original))
        assertEquals(19, EditStateCodec.encode(EditState.Original).split(';').size)
        assertEquals(EditState.Original, EditStateCodec.decode(EditStateCodec.encode(EditState.Original)))
    }

    @Test
    fun theSavedTextIsStable() {
        val layers = Layers.fromParts(
            listOf(
                Layer(
                    "L2",
                    LayerSource.Image("abcdefgh12", 800, 600),
                    LayerTransform(0.5f, 0.25f, 0.75f, 90f, flipH = true),
                    80,
                    BlendMode.OVERLAY,
                    true,
                    LayerMask(false, listOf(MaskOp.Stroke(MaskMode.HIDE, listOf(p(0.1f, 0.2f), p(0.3f, 0.4f)), 0.05f, 60, 100), MaskOp.Invert)),
                ),
                Layer("L1", LayerSource.BaseCopy),
            ),
            3,
        )!!
        assertEquals(
            "3~L2^i:abcdefgh12:800:600^0.5,0.25,0.75,90.0,1,0^80^overlay^1^0/S,h,0.05,60,100,0.1:0.2+0.3:0.4/I~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-",
            LayersCodec.encode(layers),
        )
        assertEquals(layers, LayersCodec.decode(LayersCodec.encode(layers)))
    }

    @Test
    fun everyBlendModeAndMaskStepRoundTrips() {
        for (mode in BlendMode.entries) {
            val l = Layers.None.added(LayerSource.BaseCopy, LayerTransform()).changed("L1") { it.copy(blend = mode) }
            assertEquals(l, LayersCodec.decode(LayersCodec.encode(l)))
        }
        for (maskMode in MaskMode.entries) {
            val mask = LayerMask(false, listOf(MaskOp.ColorRange(maskMode, 0, 128, 255, 0, 100, false)))
            val l = Layers.None.added(LayerSource.BaseCopy, LayerTransform()).changed("L1") { it.copy(mask = mask) }
            assertEquals(l, LayersCodec.decode(LayersCodec.encode(l)))
        }
    }

    @Test
    fun aMaskWithoutStepsRoundTripsInBothWays() {
        for (hide in listOf(false, true)) {
            val l = Layers.None.added(LayerSource.BaseCopy, LayerTransform()).changed("L1") { it.copy(mask = LayerMask(hide)) }
            val back = LayersCodec.decode(LayersCodec.encode(l))
            assertEquals(l, back)
            assertEquals(LayerMask(hide), back!!.items.single().mask)
        }
    }

    @Test
    fun theLargestEditStillRoundTrips() {
        var layers = Layers.None
        repeat(Layers.MAX_LAYERS) { layers = layers.added(LayerSource.Image("abcdefgh12", 100, 100), LayerTransform()) }
        val stroke = MaskOp.Stroke(MaskMode.REVEAL, List(75) { p(it / 100f, 0.5f) }, 0.03f, 50, 50)
        for (id in layers.items.map { it.id }) {
            layers = layers.changed(id) { it.copy(mask = LayerMask(false, List(10) { stroke })) }
        }
        assertEquals(6000, layers.totalPoints)
        assertEquals(layers, LayersCodec.decode(LayersCodec.encode(layers)))
    }

    @Test
    fun aSessionCarriesItsLayers() {
        val session = EditSession("content://x/1", "foto.jpg", state(), 5L)
        val decoded = EditSessionCodec.decode("content://x/1", EditSessionCodec.encode(session))
        assertEquals(rich, decoded?.state?.layers)
    }

    // ---- damaged data -----------------------------------------------------------------

    @Test
    fun theBrokenPiecesCanBeTold() {
        // A reference: this text itself is fine.
        val good = "2~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"
        assertNotNull(decodeWith(good))
        assertNull("no next id", decodeWith("L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("id", decodeWith("2~x1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("source", decodeWith("2~L1^q^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("picture with no size", decodeWith("2~L1^i:abcdefgh12^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("picture key", decodeWith("2~L1^i:AB:10:10^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("transform count", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0^100^normal^1^-"))
        assertNull("transform number", decodeWith("2~L1^b^x,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("transform not a number", decodeWith("2~L1^b^NaN,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("flip", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,2,0^100^normal^1^-"))
        assertNull("scale", decodeWith("2~L1^b^0.5,0.5,99.0,0.0,0,0^100^normal^1^-"))
        assertNull("opacity", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^101^normal^1^-"))
        assertNull("opacity text", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^half^normal^1^-"))
        assertNull("blend", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^100^glow^1^-"))
        assertNull("visible", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^yes^-"))
        assertNull("field count", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1"))
        assertNull("field count, more", decodeWith("2~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-^-"))
        assertNull("not a layer", decodeWith("2~"))
        assertNull("only the counter", decodeWith("2"))
        assertNull("counter too low", decodeWith("1~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
        assertNull("same id twice", decodeWith("3~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-"))
    }

    private fun maskText(mask: String) = "2~L1^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^$mask"

    @Test
    fun brokenMasksAreRefused() {
        assertNotNull(decodeWith(maskText("1/S,r,0.05,80,100,0.1:0.2")))
        assertNull("flag", decodeWith(maskText("2/I")))
        assertNull("step kind", decodeWith(maskText("0/Z")))
        assertNull("invert with fields", decodeWith(maskText("0/I,1")))
        assertNull("empty step", decodeWith(maskText("0/")))
        assertNull("stroke mode", decodeWith(maskText("0/S,x,0.05,80,100,0.1:0.2")))
        assertNull("stroke fields", decodeWith(maskText("0/S,r,0.05,80,0.1:0.2")))
        assertNull("stroke radius", decodeWith(maskText("0/S,r,9.0,80,100,0.1:0.2")))
        assertNull("stroke hardness", decodeWith(maskText("0/S,r,0.05,101,100,0.1:0.2")))
        assertNull("stroke strength", decodeWith(maskText("0/S,r,0.05,80,0,0.1:0.2")))
        assertNull("stroke point", decodeWith(maskText("0/S,r,0.05,80,100,0.1")))
        assertNull("stroke point number", decodeWith(maskText("0/S,r,0.05,80,100,a:b")))
        assertNull("stroke point range", decodeWith(maskText("0/S,r,0.05,80,100,7.0:0.2")))
        assertNull("stroke no points", decodeWith(maskText("0/S,r,0.05,80,100,")))
        assertNull("region corners", decodeWith(maskText("0/R,r,0.0,0,0.1:0.1+0.5:0.5")))
        assertNull("region feather", decodeWith(maskText("0/R,r,0.9,0,0.1:0.1+0.5:0.1+0.5:0.5")))
        assertNull("region flag", decodeWith(maskText("0/R,r,0.0,5,0.1:0.1+0.5:0.1+0.5:0.5")))
        assertNull("range channel", decodeWith(maskText("0/C,r,0,300,0,0,10,10")))
        assertNull("range tolerance", decodeWith(maskText("0/C,r,0,0,0,0,200,10")))
        assertNull("range fields", decodeWith(maskText("0/C,r,0,0,0,0,10")))
    }

    @Test
    fun tooManyStepsOrPointsAreRefused() {
        assertNotNull(decodeWith(maskText("0" + "/I".repeat(LayerMask.MAX_OPS))))
        assertNull(decodeWith(maskText("0" + "/I".repeat(LayerMask.MAX_OPS + 1))))
        val tooManyLayers = "20~" + List(9) { "L${it + 1}^b^0.5,0.5,1.0,0.0,0,0^100^normal^1^-" }.joinToString("~")
        assertNull(decodeWith(tooManyLayers))
        val points = List(MaskOp.Stroke.MAX_POINTS + 1) { "0.1:0.1" }.joinToString("+")
        assertNull(decodeWith(maskText("0/S,r,0.05,80,100,$points")))
        // Many valid steps that together hold more points than a save may.
        val stroke = "S,r,0.05,80,100," + List(MaskOp.Stroke.MAX_POINTS) { "0.1:0.1" }.joinToString("+")
        val heavy = "0" + "/$stroke".repeat(40)
        assertNull(decodeWith(maskText(heavy)))
    }

    @Test
    fun aDamagedLayersPartNeverThrows() {
        val good = layersPart()
        assertTrue(good.length > 50)
        // Cut the text everywhere and change single characters: every result is a state or null, never a crash.
        for (cut in good.indices step 3) decodeWith(good.substring(0, cut))
        for (at in good.indices step 5) {
            for (c in charArrayOf('^', '~', '/', ',', '+', ':', '-', 'x', '9', ' ', ';')) {
                decodeWith(good.substring(0, at) + c + good.substring(at + 1))
            }
        }
    }
}
