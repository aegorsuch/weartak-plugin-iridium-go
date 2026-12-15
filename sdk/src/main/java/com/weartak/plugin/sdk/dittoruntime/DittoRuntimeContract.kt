package com.weartak.plugin.sdk.dittoruntime

object DittoRuntimeContract {
    const val VERSION = 1
    const val PLUGIN_PACKAGE = "com.weartak.plugin.ditto"
    const val RUNTIME_SERVICE = "com.weartak.plugin.ditto.runtime.DittoRuntimeServiceV1"
    const val RUNTIME_ACTION = "com.weartak.plugin.ditto.action.RUNTIME_V1"
    const val BIND_PERMISSION = "com.weartak.plugin.ditto.permission.BIND_DITTO_RUNTIME_V1"
    const val MAX_COT_UTF8_BYTES = 32_700
    const val MAX_CHAT_TEXT_UTF8_BYTES = 16_384
    const val MAX_CHAT_ID_UTF8_BYTES = 128
    const val MAX_LISTENERS_PER_LEASE = 8
}

object DittoRuntimeResultCode {
    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_LEASE = 3
    const val NOT_READY = 4
    const val LIMIT_EXCEEDED = 5
    const val UNSUPPORTED = 6
    const val INTERNAL_ERROR = 7
}

object DittoRuntimeState {
    const val UNKNOWN = 0
    /**
     * All runtime workers and transports have stopped and the native Ditto instance
     * is absent or its close succeeded. Errors and uncertain outcomes are not STOPPED.
     */
    const val STOPPED = 1
    const val STARTING = 2
    const val READY = 3
    const val STOPPING = 4
    const val ERROR = 5

    fun isKnown(state: Int): Boolean = state in UNKNOWN..ERROR
}
