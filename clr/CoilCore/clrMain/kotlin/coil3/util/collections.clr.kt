// CLR copy of coil-core/src/nonJvmCommonMain/kotlin/coil3/util/collections.nonJvmCommon.kt (coil 3.7.0)
// with one change: MutableEntry is a nested class instead of an inner class (DotKt bir2cir bug,
// see docs/clr-notes.md).
package coil3.util

internal actual fun <K : Any, V : Any> LruMutableMap(
    initialCapacity: Int,
    loadFactor: Float,
): MutableMap<K, V> = LruMutableMap(LinkedHashMap(initialCapacity, loadFactor))

private class LruMutableMap<K : Any, V : Any>(
    private val delegate: MutableMap<K, V>,
) : MutableMap<K, V> by delegate {

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() = delegate.entries.mapTo(mutableSetOf()) { LruMutableEntry(this, it) }

    override fun get(key: K): V? {
        // Remove then re-add the item to move it to the top of the insertion order.
        val item = delegate.remove(key)
        if (item != null) {
            delegate[key] = item
        }
        return item
    }

    override fun put(key: K, value: V): V? {
        // Remove then re-add the item to move it to the top of the insertion order.
        val item = delegate.remove(key)
        delegate[key] = value
        return item
    }

    override fun putAll(from: Map<out K, V>) {
        for ((key, value) in from) {
            put(key, value)
        }
    }

}

internal actual fun <K, V> Map<K, V>.toImmutableMap() = when {
    isEmpty() -> emptyMap()
    this is ImmutableMap -> this
    else -> ImmutableMap(LinkedHashMap(this))
}

private class ImmutableMap<K, V>(
    private val delegate: Map<K, V>,
) : Map<K, V> by delegate {

    override val entries: Set<Map.Entry<K, V>>
        get() = delegate.entries.mapTo(mutableSetOf(), ::ImmutableEntry)

    override fun equals(other: Any?) = delegate == other
    override fun hashCode() = delegate.hashCode()
    override fun toString() = delegate.toString()

    private class ImmutableEntry<K, V>(
        private val delegate: Map.Entry<K, V>,
    ) : Map.Entry<K, V> by delegate {
        override fun equals(other: Any?) = delegate == other
        override fun hashCode() = delegate.hashCode()
        override fun toString() = delegate.toString()
    }
}

internal actual fun <T> List<T>.toImmutableList() = when {
    isEmpty() -> emptyList()
    this is ImmutableList -> this
    else -> ImmutableList(ArrayList(this))
}

private class ImmutableList<T>(
    private val delegate: List<T>,
) : List<T> by delegate {

    override fun iterator(): Iterator<T> {
        return ImmutableIterator(delegate.iterator())
    }

    override fun listIterator(): ListIterator<T> {
        return ImmutableListIterator(delegate.listIterator())
    }

    override fun listIterator(index: Int): ListIterator<T> {
        return ImmutableListIterator(delegate.listIterator(index))
    }

    override fun equals(other: Any?) = delegate == other
    override fun hashCode() = delegate.hashCode()
    override fun toString() = delegate.toString()

    private class ImmutableIterator<T>(
        private val delegate: Iterator<T>,
    ) : Iterator<T> by delegate {
        override fun equals(other: Any?) = delegate == other
        override fun hashCode() = delegate.hashCode()
        override fun toString() = delegate.toString()
    }

    private class ImmutableListIterator<T>(
        private val delegate: ListIterator<T>,
    ) : ListIterator<T> by delegate {
        override fun equals(other: Any?) = delegate == other
        override fun hashCode() = delegate.hashCode()
        override fun toString() = delegate.toString()
    }
}

// CLR: was `private inner class MutableEntry` created through `::MutableEntry`; DotKt 0.9.37's
// bir2cir rejects that ("local inner construction ... has no exact existential owner
// 'kotlin.collections.MutableMap.MutableEntry<*>'"), so it is a nested class (renamed so it cannot resolve to MutableMap.MutableEntry) taking the outer map.
private class LruMutableEntry<K : Any, V : Any>(
    private val owner: LruMutableMap<K, V>,
    private val delegate: MutableMap.MutableEntry<K, V>,
) : MutableMap.MutableEntry<K, V> by delegate {

    override fun setValue(newValue: V): V {
        val oldValue = delegate.setValue(newValue)
        owner.put(key, value)
        return oldValue
    }
}
