
package com.ldacmanager.android.data

enum class LdacQuality(
    val codecValue: Long,
    val title: String,
    val description: String
) {
    HIGH(
        1000L,
        "990 / 909 kbps",
        "Optimized for audio quality"
    ),

    BALANCED(
        1001L,
        "660 / 606 kbps",
        "Balanced quality and stability"
    ),

    CONNECTION(
        1002L,
        "330 / 303 kbps",
        "Optimized for connection quality"
    ),

    ADAPTIVE(
        1003L,
        "Best Effort",
        "Adaptive bitrate"
    );

    companion object {
        fun fromCodecValue(value: Long): LdacQuality? {
            return when (value) {
                1000L -> HIGH
                1001L -> BALANCED
                1002L -> CONNECTION
                3L, 1003L -> ADAPTIVE
                else -> null
            }
        }
    }
}
