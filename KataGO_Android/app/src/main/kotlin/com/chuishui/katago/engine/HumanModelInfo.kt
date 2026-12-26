package com.chuishui.katago.engine

import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Reads only the textual prefix shared by KataGo's text and binary ModelDesc formats. */
internal object HumanModelInfo {
    const val DEFAULT_PROFILE = "rank_5k"
    val ranks = (20 downTo 1).map { "${it}k" } + (1..9).map { "${it}d" }
    val years = listOf(2023, 2020, 2015, 2000, 1980, 1950, 1900, 1850, 1800)
    fun validProfile(value: String?): String {
        val group = value?.substringBefore('_')
        val level = value?.substringAfter('_')
        return when {
            value == null -> DEFAULT_PROFILE
            group in listOf("rank", "preaz") && level in ranks -> value
            group == "proyear" && level in years.map { it.toString() } -> value
            else -> DEFAULT_PROFILE
        }
    }
    private val profileKey = Regex("humanSLProfile[0-9]*")

    fun requiresProfile(file: File): Boolean = file.inputStream().use { requiresProfile(it) }

    internal fun requiresProfile(source: InputStream): Boolean {
        val input = source.buffered()
        input.mark(2)
        val compressed = input.read() == 0x1f && input.read() == 0x8b
        input.reset()
        return (if (compressed) GZIPInputStream(input).buffered() else input).use { readHeader(it) }
    }

    fun configure(human: Boolean, config: String, profile: String? = DEFAULT_PROFILE): String {
        if (!human) return config
        // Indexed profiles override the global profile in Setup::loadParams. Avoid a blank
        // override reaching the native evaluator, whose fatalError exits the JNI process.
        val base = config.lineSequence().filterNot {
            profileKey.matches(it.substringBefore('=').trim())
        }.joinToString("\n")
        return base.trimEnd() + "\nhumanSLProfile = ${validProfile(profile)}\n"
    }

    private fun readHeader(input: InputStream): Boolean {
        var remaining = 4096
        fun next(): Int {
            require(remaining-- > 0) { "KataGo model header too long" }
            return input.read().also { require(it >= 0) { "Truncated KataGo model header" } }
        }
        fun token(): String {
            var c = next()
            while (c == 32 || c in 9..13) c = next()
            val text = StringBuilder()
            while (c != 32 && c !in 9..13) {
                require(c in 33..126 && text.length < 96) { "Invalid KataGo model header" }
                text.append(c.toChar())
                c = next()
            }
            return text.toString()
        }
        fun integer() = token().toIntOrNull() ?: throw IllegalArgumentException("Invalid KataGo model header integer")
        // Mirror cpp/neuralnet/desc.cpp ModelDesc and modelversion.cpp, not the filename.
        require(token().matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid KataGo model name" }
        val version = integer()
        require(version in 3..17) { "Unsupported KataGo model version: $version" }
        repeat(2) { require(integer() > 0) { "Invalid KataGo input channels" } }
        if (version >= 13) repeat(7) {
            val value = token().toDoubleOrNull()
            require(value != null && value.isFinite() && value > 0) { "Invalid KataGo model scaling" }
        }
        if (version < 15) return false
        val meta = integer()
        require(meta in 0..1) { "Unsupported KataGo metadata version: $meta" }
        require(integer() in 0..1) { "Invalid KataGo pass-alive option" }
        repeat(6) { require(integer() == 0) { "Unsupported KataGo model option" } }
        return meta == 1
    }
}
