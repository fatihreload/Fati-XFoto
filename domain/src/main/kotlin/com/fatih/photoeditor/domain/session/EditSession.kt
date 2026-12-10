package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation

/** Saved edit parameters for one photo, kept apart from the photo itself. */
data class EditSession(
    val uri: String,
    val displayName: String,
    val state: EditState,
    val updatedAtMillis: Long,
)

/**
 * Versioned text form of [EditState], so later stages can add fields safely.
 * v1 (Stage 1) had geometry only and is still read; everything is written as v2.
 */
object EditStateCodec {

    private const val V1 = "v1"
    private const val V2 = "v2"

    fun encode(state: EditState): String = listOf(
        V2,
        state.orientation.quarterTurns,
        if (state.orientation.mirrored) 1 else 0,
        state.crop.left,
        state.crop.top,
        state.crop.right,
        state.crop.bottom,
        AdjustmentKind.entries.joinToString(",") { state.adjustments[it].toString() },
    ).joinToString(";")

    /** Returns null for anything unreadable instead of throwing. */
    fun decode(text: String): EditState? {
        val parts = text.split(';')
        val expectedParts = when (parts.firstOrNull()) {
            V1 -> 7
            V2 -> 8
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
        val adjustments = if (parts[0] == V2) {
            decodeAdjustments(parts[7]) ?: return null
        } else {
            Adjustments.None
        }
        return EditState(Orientation(turns, mirrored), crop, adjustments)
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
