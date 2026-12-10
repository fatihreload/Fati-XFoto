package com.fatih.photoeditor.domain.history

/** Immutable undo/redo stack. Entries are small parameter objects, never bitmaps. */
data class History<T>(
    val present: T,
    val past: List<T> = emptyList(),
    val future: List<T> = emptyList(),
    val limit: Int = DEFAULT_LIMIT,
) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** Records a new step. Pushing the current value again is ignored. */
    fun push(next: T): History<T> =
        if (next == present) {
            this
        } else {
            copy(present = next, past = (past + present).takeLast(limit), future = emptyList())
        }

    fun undo(): History<T> =
        if (!canUndo) {
            this
        } else {
            copy(present = past.last(), past = past.dropLast(1), future = listOf(present) + future)
        }

    fun redo(): History<T> =
        if (!canRedo) {
            this
        } else {
            copy(present = future.first(), past = past + present, future = future.drop(1))
        }

    companion object {
        const val DEFAULT_LIMIT = 100
    }
}
