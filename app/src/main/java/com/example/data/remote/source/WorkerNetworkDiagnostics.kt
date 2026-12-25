package com.example.data.remote.source

import java.time.Instant

/** Bounded, process-local report. Never records URL queries, IPs, headers, bodies or exception messages. */
internal object WorkerNetworkDiagnostics {
    private const val LIMIT = 80
    private const val MAX_EVENT_CHARS = 192
    private val events = ArrayDeque<String>()

    @Synchronized
    fun record(event: String) {
        if (events.size >= LIMIT) events.removeFirst()
        events.addLast("${Instant.now()} ${event.take(MAX_EVENT_CHARS)}")
    }

    @Synchronized
    fun report(): String = events.joinToString("\n")

    @Synchronized
    fun clear() = events.clear()
}
