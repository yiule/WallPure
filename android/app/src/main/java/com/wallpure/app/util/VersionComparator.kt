package com.wallpure.app.util

object VersionComparator {
    fun isNewer(current: String, latest: String): Boolean {
        val cur = parse(current)
        val lat = parse(latest)
        val maxLen = maxOf(cur.size, lat.size)
        for (i in 0 until maxLen) {
            val c = cur.getOrElse(i) { 0L }
            val l = lat.getOrElse(i) { 0L }
            if (l != c) return l > c
        }
        return false
    }

    private fun parse(raw: String): List<Long> = raw.trim()
        .trimStart('v', 'V')
        .substringBefore('-')
        .split('.')
        .map { it.trim().toLongOrNull() ?: 0L }
}
