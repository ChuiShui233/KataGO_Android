package com.chuishui.katago

import kotlin.random.Random

/** Draw each loaded sample once per round, including across asynchronous loads. */
internal class StoneSoundSequence(private val random: Random = Random.Default) {
    data class Impact(val id: Int, val volume: Float, val rate: Float)
    private val loaded = mutableSetOf<Int>()
    private val remaining = mutableListOf<Int>()
    private var last = 0
    private var previous = 0

    @Synchronized fun loaded(id: Int) {
        if (id > 0 && loaded.add(id)) remaining.add(id)
    }

    @Synchronized fun next(): Impact? {
        if (loaded.isEmpty()) return null
        if (remaining.isEmpty()) remaining.addAll(loaded)
        val choices = remaining.filter { it != last && it != previous }
            .ifEmpty { remaining.filter { it != last } }.ifEmpty { remaining }
        val id = choices.random(random)
        remaining.remove(id)
        previous = last
        last = id
        return Impact(id, .54f + random.nextFloat() * .10f, .975f + random.nextFloat() * .05f)
    }
}
