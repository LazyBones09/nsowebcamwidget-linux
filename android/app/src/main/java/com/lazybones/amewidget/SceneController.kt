package com.lazybones.amewidget

/**
 * The scene and headpat logic of the original widget (main.qml), with no Android
 * code in it so it can be tested on its own. Same rules as the original:
 *  - the scene changes to a random one every cycle interval, but not while patted;
 *  - every tap plays the pat sound and restarts the pat timer;
 *  - the first tap switches to the headpat animation; later taps do not reload it;
 *  - when the pat timer runs out she returns to the scene she was on, and the
 *    scene timer starts over with a full interval.
 */
class SceneController(
    private val listener: Listener,
    private val scheduler: Scheduler,
    private val pickScene: () -> String?,
    private val patDelayMs: () -> Long,
    private val cycleMs: () -> Long,
) {
    interface Listener {
        /** Show [scene]. [persist] is false for the headpat animation, which isn't a scene to come back to. */
        fun show(scene: String, persist: Boolean)

        fun playPatSound()
    }

    interface Scheduler {
        fun postDelayed(task: Int, delayMs: Long, action: () -> Unit)
        fun cancel(task: Int)
    }

    companion object {
        const val HEADPAT = "ame_content.gif"
        private const val TASK_CYCLE = 1
        private const val TASK_PAT_END = 2
    }

    var current: String? = null
        private set
    private var previous: String? = null
    private var isPatted = false
    private var hasBeenPatted = false
    private var screenOn = true

    /** Begin with [initial] already on screen. */
    fun start(initial: String?, screenOn: Boolean) {
        current = initial
        this.screenOn = screenOn
        scheduleCycle()
    }

    /** A tap on Ame. */
    fun onPat() {
        listener.playPatSound()
        if (!isPatted) previous = current
        if (!hasBeenPatted) {
            current = HEADPAT
            listener.show(HEADPAT, false)
        }
        hasBeenPatted = true
        isPatted = true
        scheduler.cancel(TASK_CYCLE) // the scene timer only runs while not patted
        restartPatTimer()
    }

    fun setScreenOn(on: Boolean) {
        screenOn = on
        if (on) scheduleCycle() else scheduler.cancel(TASK_CYCLE)
    }

    fun onCycleIntervalChanged() {
        if (!isPatted) scheduleCycle()
    }

    fun onPatDelayChanged() {
        if (isPatted) restartPatTimer()
    }

    private fun restartPatTimer() {
        scheduler.cancel(TASK_PAT_END)
        scheduler.postDelayed(TASK_PAT_END, patDelayMs()) { endPat() }
    }

    private fun endPat() {
        isPatted = false
        hasBeenPatted = false
        previous?.let {
            current = it
            listener.show(it, true)
        }
        scheduleCycle()
    }

    private fun cycle() {
        pickScene()?.let {
            current = it
            listener.show(it, true)
        }
        scheduleCycle()
    }

    private fun scheduleCycle() {
        scheduler.cancel(TASK_CYCLE)
        if (!isPatted && screenOn) scheduler.postDelayed(TASK_CYCLE, cycleMs()) { cycle() }
    }
}
