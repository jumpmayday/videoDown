package com.videoplay.app.domain

import java.text.Collator
import java.util.Locale

/**
 * 剧集自然序：先季后集（S01E02 < S01E10，S1 在 S2 前）。
 * 无法解析季集时回退文件名 numeric 自然比较。
 */
object EpisodeSort {

    private val collator: Collator = Collator.getInstance(Locale.CHINA).apply {
        strength = Collator.PRIMARY
    }

    private val sxEx = Regex("""[Ss](\d+)\s*[Ee](\d+)""")
    private val cnSeasonEp = Regex("""第\s*(\d+)\s*季.*?第?\s*(\d+)\s*集""")
    private val dashPair = Regex("""(\d+)\s*[-_xX]\s*(\d+)""")
    private val epOnly = Regex("""(?:[Ee]|EP?\s*|第\s*)(\d+)\s*集?""", RegexOption.IGNORE_CASE)

    data class Key(
        val tier: Int,
        val season: Int,
        val episode: Int,
        val name: String
    ) : Comparable<Key> {
        override fun compareTo(other: Key): Int {
            val byTier = tier.compareTo(other.tier)
            if (byTier != 0) return byTier
            val bySeason = season.compareTo(other.season)
            if (bySeason != 0) return bySeason
            val byEp = episode.compareTo(other.episode)
            if (byEp != 0) return byEp
            return naturalCompare(name, other.name)
        }
    }

    fun keyOf(title: String): Key {
        sxEx.find(title)?.let { m ->
            return Key(0, m.groupValues[1].toInt(), m.groupValues[2].toInt(), title)
        }
        cnSeasonEp.find(title)?.let { m ->
            return Key(0, m.groupValues[1].toInt(), m.groupValues[2].toInt(), title)
        }
        dashPair.find(title)?.let { m ->
            return Key(0, m.groupValues[1].toInt(), m.groupValues[2].toInt(), title)
        }
        epOnly.find(title)?.let { m ->
            return Key(1, 0, m.groupValues[1].toInt(), title)
        }
        return Key(2, 0, 0, title)
    }

    fun compare(a: String, b: String): Int = keyOf(a).compareTo(keyOf(b))

    fun naturalCompare(a: String, b: String): Int {
        val partsA = tokenize(a)
        val partsB = tokenize(b)
        val n = minOf(partsA.size, partsB.size)
        for (i in 0 until n) {
            val pa = partsA[i]
            val pb = partsB[i]
            val cmp = when {
                pa is Long && pb is Long -> pa.compareTo(pb)
                pa is Long -> -1
                pb is Long -> 1
                else -> collator.compare(pa as String, pb as String)
            }
            if (cmp != 0) return cmp
        }
        return partsA.size.compareTo(partsB.size)
    }

    private fun tokenize(s: String): List<Any> {
        val out = ArrayList<Any>()
        val num = StringBuilder()
        val text = StringBuilder()
        fun flushNum() {
            if (num.isNotEmpty()) {
                out.add(num.toString().toLongOrNull() ?: 0L)
                num.clear()
            }
        }
        fun flushText() {
            if (text.isNotEmpty()) {
                out.add(text.toString())
                text.clear()
            }
        }
        for (ch in s) {
            if (ch.isDigit()) {
                flushText()
                num.append(ch)
            } else {
                flushNum()
                text.append(ch)
            }
        }
        flushNum()
        flushText()
        return out
    }
}
