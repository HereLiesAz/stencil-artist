package com.hereliesaz.stencilartist.core

/**
 * Lifecycle of a processing notice. Only a [blocking] generation (the first heavy load of a newly
 * opened image) shows a tip; it receives the next tip, regardless of whether its predecessor's
 * overlay is still visible. Completion leaves that tip open; only an acknowledgement after
 * completion can hide it. Re-processing after a setting change is non-blocking: it sets
 * [processing] (and so [updating]) but never shows, advances or blocks on a tip.
 */
data class LoadingNotice private constructor(
    val tipIndex: Int,
    val visible: Boolean,
    val processing: Boolean,
    val blocking: Boolean,
) {
    constructor() : this(-1, false, false, false)

    /** Work is running without a blocking tip: show only a small, non-blocking indicator. */
    val updating: Boolean get() = processing && !blocking

    /**
     * Start or restart work. A blocking generation advances the tip exactly once. A non-blocking
     * one never advances it: it keeps a still-running blocking load blocking (it is still the
     * first load), and otherwise hides any acknowledged tip and only marks work in progress.
     */
    fun begin(tipCount: Int, blocking: Boolean = true): LoadingNotice {
        require(tipCount > 0)
        if (blocking) return LoadingNotice((tipIndex + 1) % tipCount, true, true, true)
        if (visible && processing) return this
        return LoadingNotice(tipIndex, false, true, false)
    }

    /** Current work ended. Keep its tip visible until acknowledged. */
    fun finish(): LoadingNotice = if (processing) copy(processing = false, blocking = visible) else this

    /** A tap or Continue may dismiss only a completed notice. */
    fun dismiss(): LoadingNotice = if (visible && !processing) copy(visible = false, blocking = false) else this
}
