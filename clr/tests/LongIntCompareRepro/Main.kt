fun gt(pos: Int, count: Long, limit: Int): Boolean = pos + count > limit

fun main() {
    println("gt=" + gt(0, 9L, 13))
}
