package com.ldacmanager.android.bluetooth

data class ConnectedDevice(
    val address: String,
    val name: String,
    val associated: Boolean,
    val codec: CodecInfo? = null,
    val error: String? = null
)