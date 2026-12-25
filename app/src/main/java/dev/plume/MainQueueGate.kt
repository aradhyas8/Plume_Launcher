package dev.plume

/** Main-thread FIFO ownership queue: callers never block; a released slot runs the next task inline. */
internal class MainQueueGate {
    private var owner: Any? = null
    private val queue = ArrayDeque<Pair<Any, () -> Unit>>()

    fun acquire(owner: Any, task: () -> Unit) {
        if (this.owner == null) {
            this.owner = owner
            task()
        } else {
            queue.addLast(owner to task)
        }
    }

    fun release(owner: Any) {
        if (this.owner !== owner) {
            queue.removeAll { it.first === owner }
            return
        }
        if (queue.isEmpty()) {
            this.owner = null
        } else {
            val (nextOwner, task) = queue.removeFirst()
            this.owner = nextOwner
            task()
        }
    }
}
