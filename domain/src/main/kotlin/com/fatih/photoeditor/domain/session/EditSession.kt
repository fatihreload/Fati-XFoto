package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorBalance
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.ColorWheels
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurveChannel
import com.fatih.photoeditor.domain.model.CurvePoint
import com.fatih.photoeditor.domain.model.Curves
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FaceRegion
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.model.Wheel
import com.fatih.photoeditor.domain.model.WheelRange

/** Saved edit parameters for one photo, kept apart from the photo itself. */
data class EditSession(
    val uri: String,
    val displayName: String,
    val state: EditState,
    val updatedAtMillis: Long,
)

/**
 * Versioned text form of [EditState], so later stages can add fields safely.
 * v1 (Stage 1) had geometry only, v2 added adjustments, v3 colour grading, v4 effects and filter, v5
 * retouching, v6 layers, v7 design tools; all are still read and everything is written as v8 (overlay).
 */
object EditStateCodec {

    private const val V1 = "v1"
    private const val V2 = "v2"
    private const val V3 = "v3"
    private const val V4 = "v4"
    private const val V5 = "v5"
    private const val V6 = "v6"
    private const val V7 = "v7"
    private const val V8 = "v8"

    fun encode(state: EditState): String = listOf(
        V8,
        state.orientation.quarterTurns,
        if (state.orientation.mirrored) 1 else 0,
        state.crop.left,
        state.crop.top,
        state.crop.right,
        state.crop.bottom,
        AdjustmentKind.entries.joinToString(",") { state.adjustments[it].toString() },
        state.grading.hsl.values.joinToString(","),
        encodeCurves(state.grading.curves),
        encodeWheels(state.grading.wheels),
        encodeBalance(state.grading.balance),
        state.grading.lut?.let { "${it.id},${it.strength}" } ?: "-",
        state.effects.values.joinToString(","),
        state.filter?.let { "${it.id},${it.strength}" } ?: "-",
        encodeRetouch(state.retouch),
        LayersCodec.encode(state.layers),
        DesignCodec.encode(state.design),
        encodeOverlay(state.overlay),
    ).joinToString(";")

    /** Returns null for anything unreadable instead of throwing. */
    fun decode(text: String): EditState? {
        val parts = text.split(';')
        val expectedParts = when (parts.firstOrNull()) {
            V1 -> 7
            V2 -> 8
            V3 -> 13
            V4 -> 15
            V5 -> 16
            V6 -> 17
            V7 -> 18
            V8 -> 19
            else -> return null
        }
        if (parts.size != expectedParts) return null
        val turns = parts[1].toIntOrNull()?.takeIf { it in 0..3 } ?: return null
        val mirrored = when (parts[2]) {
            "0" -> false
            "1" -> true
            else -> return null
        }
        val edges = parts.subList(3, 7).map { it.toFloatOrNull() ?: return null }
        val crop = CropRect(edges[0], edges[1], edges[2], edges[3])
        if (!crop.isValid) return null
        val adjustments = if (parts[0] == V1) Adjustments.None else decodeAdjustments(parts[7]) ?: return null
        val v7plus = parts[0] == V7 || parts[0] == V8
        val hasGrading = parts[0] == V3 || parts[0] == V4 || parts[0] == V5 || parts[0] == V6 || v7plus
        val hasEffects = parts[0] == V4 || parts[0] == V5 || parts[0] == V6 || v7plus
        val grading = if (hasGrading) decodeGrading(parts) ?: return null else ColorGrading.None
        val effects = if (hasEffects) decodeEffects(parts[13]) ?: return null else Effects.None
        val filter = if (hasEffects) {
            when (parts[14]) {
                "-" -> null
                else -> decodeFilter(parts[14]) ?: return null
            }
        } else {
            null
        }
        val retouch = if (parts[0] == V5 || parts[0] == V6 || v7plus) decodeRetouch(parts[15]) ?: return null else Retouch.None
        val layers = if (parts[0] == V6 || v7plus) LayersCodec.decode(parts[16]) ?: return null else Layers.None
        val design = if (v7plus) DesignCodec.decode(parts[17]) ?: return null else Design.None
        val overlay = if (parts[0] == V8) decodeOverlay(parts[18]) ?: return null else Overlay.None
        return EditState(Orientation(turns, mirrored), crop, adjustments, grading, effects, filter, retouch, layers, design, overlay)
    }

    // ---- Overlay: "-" for none, otherwise "kind,amount,seed" ---------------------------------

    private fun encodeOverlay(overlay: Overlay): String =
        overlay.kind?.let { "${it.id},${overlay.amount},${overlay.seed}" } ?: "-"

    private fun decodeOverlay(text: String): Overlay? {
        if (text == "-") return Overlay.None
        val pieces = text.split(',')
        if (pieces.size != 3) return null
        val kind = OverlayKind.fromId(pieces[0]) ?: return null
        val overlay = Overlay(kind, pieces[1].toIntOrNull() ?: return null, pieces[2].toIntOrNull() ?: return null)
        return overlay.takeIf { it.isValid }
    }

    private fun decodeAdjustments(text: String): Adjustments? {
        val values = text.split(',')
        if (values.size != AdjustmentKind.entries.size) return null
        var result = Adjustments.None
        for ((kind, value) in AdjustmentKind.entries.zip(values)) {
            val number = value.toIntOrNull()?.takeIf { it in Adjustments.RANGE } ?: return null
            result = result.withValue(kind, number)
        }
        return result
    }

    // ---- Stage 3 -------------------------------------------------------------------

    /** Curves: four curves joined by '|', each a list of "x:y" points joined by ','. */
    private fun encodeCurves(curves: Curves): String = CurveChannel.entries.joinToString("|") { channel ->
        curves[channel].points.joinToString(",") { "${it.x}:${it.y}" }
    }

    private fun encodeWheels(wheels: ColorWheels): String = WheelRange.entries.joinToString(",") {
        val wheel = wheels[it]
        "${wheel.hue},${wheel.saturation},${wheel.luminance}"
    }

    private fun encodeBalance(balance: ColorBalance): String = listOf(balance.shadows, balance.midtones, balance.highlights)
        .joinToString(",") { "${it.cyanRed},${it.magentaGreen},${it.yellowBlue}" } +
        "," + if (balance.preserveLuminosity) 1 else 0

    private fun decodeGrading(parts: List<String>): ColorGrading? {
        val hslValues = parts[8].split(',').map { it.toIntOrNull() ?: return null }
        if (hslValues.size != HslSettings.SIZE) return null
        val curves = decodeCurves(parts[9]) ?: return null
        val wheels = decodeWheels(parts[10]) ?: return null
        val balance = decodeBalance(parts[11]) ?: return null
        val lut = when (parts[12]) {
            "-" -> null
            else -> {
                val pieces = parts[12].split(',')
                if (pieces.size != 2) return null
                LutSelection(pieces[0], pieces[1].toIntOrNull() ?: return null)
            }
        }
        val grading = ColorGrading(HslSettings(hslValues), curves, wheels, balance, lut)
        return grading.takeIf { it.isValid }
    }

    // ---- Stage 5: retouching ---------------------------------------------------------
    //
    // Steps are separated by "/", the fields of a step by ",": tool, radius, strength, offsetX, offsetY,
    // points (x:y joined by "+") and faces (cx:cy:rx:ry joined by "+"); "-" stands for none.

    private fun encodeRetouch(retouch: Retouch): String =
        if (retouch.isNone) "-" else retouch.ops.joinToString("/") { op ->
            listOf(
                op.tool.id,
                op.radius,
                op.strength,
                op.offsetX,
                op.offsetY,
                if (op.points.isEmpty()) "-" else op.points.joinToString("+") { "${it.x}:${it.y}" },
                if (op.faces.isEmpty()) "-" else op.faces.joinToString("+") { "${it.cx}:${it.cy}:${it.rx}:${it.ry}" },
            ).joinToString(",")
        }

    private fun decodeRetouch(text: String): Retouch? {
        if (text == "-") return Retouch.None
        val ops = text.split('/').map { decodeOp(it) ?: return null }
        return Retouch.fromOps(ops)
    }

    private fun decodeOp(text: String): RetouchOp? {
        val fields = text.split(',')
        if (fields.size != 7) return null
        val tool = RetouchTool.fromId(fields[0]) ?: return null
        val radius = fields[1].toFloatOrNull() ?: return null
        val strength = fields[2].toIntOrNull() ?: return null
        val offsetX = fields[3].toFloatOrNull() ?: return null
        val offsetY = fields[4].toFloatOrNull() ?: return null
        val points = if (fields[5] == "-") {
            emptyList()
        } else {
            fields[5].split('+').map { pair ->
                val xy = pair.split(':')
                if (xy.size != 2) return null
                RetouchPoint(xy[0].toFloatOrNull() ?: return null, xy[1].toFloatOrNull() ?: return null)
            }
        }
        val faces = if (fields[6] == "-") {
            emptyList()
        } else {
            fields[6].split('+').map { quad ->
                val v = quad.split(':')
                if (v.size != 4) return null
                FaceRegion(
                    v[0].toFloatOrNull() ?: return null,
                    v[1].toFloatOrNull() ?: return null,
                    v[2].toFloatOrNull() ?: return null,
                    v[3].toFloatOrNull() ?: return null,
                )
            }
        }
        // The constructor refuses numbers that are out of range; a damaged save must not crash.
        return try {
            RetouchOp(tool, points, radius, strength, offsetX, offsetY, faces)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // ---- Stage 4 -------------------------------------------------------------------

    private fun decodeEffects(text: String): Effects? =
        Effects.fromValues(text.split(',').map { it.toIntOrNull() ?: return null })

    private fun decodeFilter(text: String): FilterSelection? {
        val pieces = text.split(',')
        if (pieces.size != 2) return null
        val selection = FilterSelection(pieces[0], pieces[1].toIntOrNull() ?: return null)
        return selection.takeIf { it.isValid }
    }

    private fun decodeCurves(text: String): Curves? {
        val curves = text.split('|')
        if (curves.size != CurveChannel.entries.size) return null
        var result = Curves.None
        for ((channel, curveText) in CurveChannel.entries.zip(curves)) {
            val points = curveText.split(',').map { pointText ->
                val xy = pointText.split(':')
                if (xy.size != 2) return null
                CurvePoint(xy[0].toIntOrNull() ?: return null, xy[1].toIntOrNull() ?: return null)
            }
            val curve = Curve(points)
            if (!curve.isValid) return null
            result = result.with(channel, curve)
        }
        return result
    }

    private fun decodeWheels(text: String): ColorWheels? {
        val numbers = text.split(',').map { it.toIntOrNull() ?: return null }
        if (numbers.size != WheelRange.entries.size * 3) return null
        var result = ColorWheels.None
        for ((i, range) in WheelRange.entries.withIndex()) {
            result = result.with(range, Wheel(numbers[i * 3], numbers[i * 3 + 1], numbers[i * 3 + 2]))
        }
        return result
    }

    private fun decodeBalance(text: String): ColorBalance? {
        val numbers = text.split(',').map { it.toIntOrNull() ?: return null }
        if (numbers.size != 10) return null
        val preserve = when (numbers[9]) {
            0 -> false
            1 -> true
            else -> return null
        }
        fun range(at: Int) = BalanceRange(numbers[at], numbers[at + 1], numbers[at + 2])
        return ColorBalance(range(0), range(3), range(6), preserve)
    }
}

object EditSessionCodec {

    fun encode(session: EditSession): String =
        "${session.updatedAtMillis}\n${EditStateCodec.encode(session.state)}\n${session.displayName}"

    fun decode(uri: String, text: String): EditSession? {
        val parts = text.split('\n', limit = 3)
        if (parts.size != 3) return null
        val updatedAt = parts[0].toLongOrNull() ?: return null
        val state = EditStateCodec.decode(parts[1]) ?: return null
        return EditSession(uri, parts[2], state, updatedAt)
    }
}
