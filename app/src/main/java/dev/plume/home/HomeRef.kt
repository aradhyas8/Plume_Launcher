package dev.plume.home

internal data class HomeRef(val group: String, val key: String)

internal data class Pending(val ref: HomeRef?, val seq: Int)

internal fun pendingAfterDrain(current: Pending?, drained: Pending): Pending? =
    current?.takeUnless { it.seq == drained.seq }
