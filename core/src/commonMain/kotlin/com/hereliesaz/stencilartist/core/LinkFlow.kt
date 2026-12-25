package com.hereliesaz.stencilartist.core

/**
 * How much of its lift load each island of a linked group can send down through links to the anchored stock.
 * Island i weighs [demand] i; a link carries up to its force either way; a ground link carries a force off
 * the group. The answer is the max-min fair flow: first the largest multiple of every island's load that can
 * be carried at once, which fixes the islands behind the tightest cut; then the largest multiple for the
 * rest, with the fixed islands' flow still passing through them; and so on.
 */
internal class LinkFlow(private val demand: DoubleArray) {
    /** Islands fixed together, and the multiple of their load (their safety factor) that reaches the ground. */
    class Level(val safety: Double, val members: List<Int>)

    private val n = demand.size
    private val ground = DoubleArray(n)
    private val link = List(n) { HashMap<Int, Double>() }

    fun ground(node: Int, force: Double) { ground[node] += force }

    fun link(a: Int, b: Int, force: Double) {
        link[a][b] = (link[a][b] ?: 0.0) + force
        link[b][a] = (link[b][a] ?: 0.0) + force
    }

    /** Scratch: an island's place in the part being solved. */
    private val at = IntArray(n)

    /**
     * The levels; every island is in exactly one, and a level comes before every better-held level it links to.
     * Parts no longer linked to one another are solved apart.
     */
    fun levels(): List<Level> {
        val levels = ArrayList<Level>()
        val open = BooleanArray(n) { true }
        // Flow already arriving from fixed islands, which an open island has to pass on.
        val carried = DoubleArray(n)
        val tolerance = 1e-9 * maxOf(1e-9, ground.sum())
        val parts = arrayListOf(List(n) { it })
        val seen = IntArray(n)
        var pass = 0
        while (parts.isNotEmpty()) {
            val nodes = parts.removeAt(parts.size - 1)
            var safety = (nodes.sumOf { ground[it] - carried[it] } / nodes.sumOf { demand[it] }).coerceAtLeast(0.0)
            var tight: List<Int>
            var rounds = 0
            while (true) {
                val stuck = stuck(nodes, open, safety, carried, tolerance)
                tight = stuck.nodes
                if (stuck.shortfall <= tolerance * 10 || safety == 0.0 || ++rounds > 60) break
                // The cut that stopped the flow bounds the multiple its islands can have.
                val inside = tight.toHashSet()
                val cut = tight.sumOf { a -> ground[a] + link[a].entries.sumOf { (b, c) -> if (open[b] && b !in inside) c else 0.0 } }
                val next = ((cut - tight.sumOf { carried[it] }) / tight.sumOf { demand[it] }).coerceAtLeast(0.0)
                if (next >= safety) break
                safety = next
            }
            if (tight.isEmpty()) tight = nodes // nothing binds: they share the last multiple
            levels += Level(safety, tight)
            for (a in tight) open[a] = false
            for (a in tight) for ((b, c) in link[a]) if (open[b]) carried[b] += c
            pass++
            for (first in nodes) {
                if (!open[first] || seen[first] == pass) continue
                seen[first] = pass
                val part = arrayListOf(first)
                var next = 0
                while (next < part.size) for (b in link[part[next++]].keys) if (open[b] && seen[b] != pass) { seen[b] = pass; part += b }
                parts += part
            }
        }
        return levels
    }

    private class Stuck(val shortfall: Double, val nodes: List<Int>)

    /**
     * Max flow (Dinic) from a source supplying each of the open [nodes] [safety] times its load, and what it has
     * to pass on, to the ground. Returns what could not be sent and the nodes left with no spare route down.
     */
    private fun stuck(nodes: List<Int>, open: BooleanArray, safety: Double, carried: DoubleArray, tolerance: Double): Stuck {
        val size = nodes.size
        val source = size
        val sink = size + 1
        for ((i, a) in nodes.withIndex()) at[a] = i
        val head = IntArray(size + 2) { -1 }
        val to = ArrayList<Int>()
        val next = ArrayList<Int>()
        val room = ArrayList<Double>()
        fun arc(a: Int, b: Int, forward: Double, back: Double) {
            to += b; room += forward; next += head[a]; head[a] = to.size - 1
            to += a; room += back; next += head[b]; head[b] = to.size - 1
        }
        var wanted = 0.0
        for ((i, a) in nodes.withIndex()) {
            val supply = safety * demand[a] + carried[a]
            wanted += supply
            if (supply > 0.0) arc(source, i, supply, 0.0)
            if (ground[a] > 0.0) arc(i, sink, ground[a], 0.0)
            for ((b, c) in link[a]) if (open[b] && b > a) arc(i, at[b], c, c)
        }
        val depth = IntArray(size + 2)
        val queue = IntArray(size + 2)
        val arcs = IntArray(size + 2)
        var sent = 0.0
        while (true) {
            depth.fill(-1)
            depth[source] = 0
            queue[0] = source
            var tail = 1
            var first = 0
            while (first < tail) {
                val a = queue[first++]
                var e = head[a]
                while (e >= 0) {
                    if (room[e] > tolerance && depth[to[e]] < 0) { depth[to[e]] = depth[a] + 1; queue[tail++] = to[e] }
                    e = next[e]
                }
            }
            if (depth[sink] < 0) break
            head.copyInto(arcs)
            val path = ArrayList<Int>()
            var a = source
            while (true) {
                if (a == sink) {
                    var push = Double.MAX_VALUE
                    for (e in path) push = minOf(push, room[e])
                    for (e in path) { room[e] -= push; room[e xor 1] += push }
                    sent += push
                    path.clear()
                    a = source
                    continue
                }
                var e = arcs[a]
                while (e >= 0 && !(room[e] > tolerance && depth[to[e]] == depth[a] + 1)) e = next[e]
                arcs[a] = e
                if (e >= 0) { path += e; a = to[e]; continue }
                if (a == source) break
                depth[a] = -1
                a = to[path.removeAt(path.size - 1) xor 1]
            }
        }
        // Walk residual arcs backwards from the ground: whoever is not reached cannot send any more.
        val free = BooleanArray(size + 2)
        free[sink] = true
        queue[0] = sink
        var tail = 1
        var first = 0
        while (first < tail) {
            var e = head[queue[first++]]
            while (e >= 0) {
                val from = to[e]
                if (!free[from] && room[e xor 1] > tolerance) { free[from] = true; queue[tail++] = from }
                e = next[e]
            }
        }
        return Stuck(wanted - sent, nodes.filterIndexed { i, _ -> !free[i] })
    }
}
