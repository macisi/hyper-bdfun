package com.aritxonly.teakui

/** A centered segment viewport with the same number of neighbors on each side. */
@JvmInline
value class SegmentMaxDisplay private constructor(val count: Int) {
    companion object {
        val One = SegmentMaxDisplay(1)
        val Three = SegmentMaxDisplay(3)
        val Five = SegmentMaxDisplay(5)
        val All = SegmentMaxDisplay(Int.MAX_VALUE)

        /** For example, three neighbors on each side gives seven visible segments. */
        fun centered(neighborsPerSide: Int): SegmentMaxDisplay {
            require(neighborsPerSide in 0..(Int.MAX_VALUE / 2)) {
                "neighborsPerSide out of range: $neighborsPerSide"
            }
            return SegmentMaxDisplay(2 * neighborsPerSide + 1)
        }
    }
}

/** Converts a positive odd display count, including values supplied at runtime. */
fun Int.toSegmentMaxDisplayNumber(): SegmentMaxDisplay {
    require(this > 0 && this % 2 == 1) { "Segment maxDisplay must be a positive odd integer, got $this" }
    return SegmentMaxDisplay.centered(this / 2)
}
