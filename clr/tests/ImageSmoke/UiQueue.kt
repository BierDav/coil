/** The UI thread's work queue: any thread posts (delays finish on a timer thread), the test thread drains. */
class UiQueue {
    private val lock = Any()
    private val blocks = ArrayDeque<() -> Unit>()

    fun post(block: () -> Unit) {
        System.Threading.Monitor.Enter(lock)
        try { blocks.addLast(block) } finally { System.Threading.Monitor.Exit(lock) }
    }

    private fun next(): (() -> Unit)? {
        System.Threading.Monitor.Enter(lock)
        try { return blocks.removeFirstOrNull() } finally { System.Threading.Monitor.Exit(lock) }
    }

    fun drain() {
        while (true) {
            val block = next() ?: return
            block()
        }
    }
}
