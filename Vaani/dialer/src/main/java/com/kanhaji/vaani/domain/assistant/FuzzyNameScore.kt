package com.kanhaji.vaani.domain.assistant

/** Match each requested word to a distinct name word. An omitted surname adds no penalty. */
internal object FuzzyNameScore {
    fun score(query: Set<String>, name: Set<String>): Int {
        if (query.isEmpty() || name.isEmpty()) return 0
        if (name.containsAll(query)) return 100
        val available = (name - query).toMutableSet()
        val remaining = (query - name).toMutableSet()
        var total = (query.size - remaining.size) * 100
        while (available.isNotEmpty() && remaining.isNotEmpty()) {
            var best = 0
            var matchedQuery = ""
            var matchedName = ""
            for (word in remaining) {
                for (candidate in available) {
                    val similarity = similarity(word, candidate)
                    if (similarity > best) {
                        best = similarity
                        matchedQuery = word
                        matchedName = candidate
                    }
                }
            }
            if (best == 0) break
            remaining.remove(matchedQuery)
            available.remove(matchedName)
            total += best
        }
        return total / query.size
    }

    /** Optimal string alignment counts an adjacent transposition as a single edit. */
    private fun similarity(a: String, b: String): Int {
        val length = maxOf(a.length, b.length)
        // A very short fragment provides too little evidence for a fuzzy name match.
        if (minOf(a.length, b.length) < 3 || minOf(a.length, b.length) * 2 < length) return 0
        var older = IntArray(b.length + 1)
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + substitution)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    current[j] = minOf(current[j], older[j - 2] + 1)
                }
            }
            val reusable = older
            older = previous
            previous = current
            current = reusable
        }
        return 100 * (length - previous[b.length]) / length
    }
}
