package io.github.artcraftandroid.provizadian.engine

/**
 * Actions assignable to any of the 6 slots of the customizable QuickMenu radial wheel.
 */
enum class QuickMenuAction(
    val label: String,
    val shortLabel: String,
) {
    FLIP_HORIZONTAL("Flip Canvas Horizontal", "Flip H"),
    CLEAR_LAYER("Clear Active Layer", "Clear"),
    ALPHA_LOCK("Toggle Alpha Lock", "Alpha Lock"),
    MERGE_DOWN("Merge Down Layer", "Merge Down"),
    REFERENCE_LAYER("Toggle Reference Layer", "Reference"),
    FIT_SCREEN("Fit Canvas to Screen", "Fit Screen"),
    UNDO("Undo Last Action", "Undo"),
    REDO("Redo Last Action", "Redo"),
    NEW_LAYER("New Empty Layer", "New Layer"),
    DUPLICATE_LAYER("Duplicate Active Layer", "Dup Layer"),
    COPY_LAYER("Copy Active Layer", "Copy Layer"),
    EYEDROPPER_LOUPE("Loupe Eyedropper", "Eyedropper"),
    TOGGLE_ERASER("Toggle Brush / Eraser", "Eraser"),
    FLIP_VERTICAL("Flip Canvas Vertical", "Flip V"),
    SELECTION_TOOL("Selection Tool", "Select"),
    TRANSFORM_TOOL("Transform Layer", "Transform"),
    SYMMETRY_TOGGLE("Toggle Vertical Symmetry", "Symmetry"),
}

/**
 * Persisted 6-slot QuickMenu configuration supporting slot remapping via [MiniJson].
 */
data class QuickMenuConfig(
    val slots: List<QuickMenuAction> = defaultSlots(),
) {
    fun normalized(): QuickMenuConfig {
        val defaults = defaultSlots()
        val fixed = (0 until 6).map { i -> slots.getOrNull(i) ?: defaults[i] }
        return QuickMenuConfig(fixed)
    }

    fun withSlotUpdated(slotIndex: Int, action: QuickMenuAction): QuickMenuConfig {
        if (slotIndex !in 0 until 6) return this
        val next = normalized().slots.toMutableList()
        next[slotIndex] = action
        return QuickMenuConfig(next)
    }

    fun serialize(): String {
        val list = JsonList()
        normalized().slots.forEach { list.add(it.name) }
        return list.toString()
    }

    companion object {
        fun defaultSlots(): List<QuickMenuAction> = listOf(
            QuickMenuAction.FLIP_HORIZONTAL,
            QuickMenuAction.CLEAR_LAYER,
            QuickMenuAction.ALPHA_LOCK,
            QuickMenuAction.MERGE_DOWN,
            QuickMenuAction.REFERENCE_LAYER,
            QuickMenuAction.FIT_SCREEN,
        )

        fun deserialize(raw: String): QuickMenuConfig {
            if (raw.isBlank()) return QuickMenuConfig()
            return runCatching {
                val arr = MiniJson.parseList(raw)
                val defaults = defaultSlots()
                val loaded = (0 until 6).map { i ->
                    val name = arr.optString(i, "")
                    QuickMenuAction.entries.firstOrNull { it.name == name } ?: defaults[i]
                }
                QuickMenuConfig(loaded)
            }.getOrDefault(QuickMenuConfig())
        }
    }
}
