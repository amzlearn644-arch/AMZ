package com.amz.messenger

import androidx.compose.runtime.mutableStateMapOf
import java.util.concurrent.CopyOnWriteArraySet
import com.amz.messenger.data.MessageDeliveryStatus

/**
 * Canonical in-memory status cache shared by the conversation list and chat.
 * READ always outranks DELIVERED, which always outranks SENT.
 */
object MessageStatusStore {
    private val states = mutableStateMapOf<String, MessageDeliveryStatus>()
    private val listeners = CopyOnWriteArraySet<(String) -> Unit>()

    fun addListener(listener: (String) -> Unit) { listeners.add(listener) }
    fun removeListener(listener: (String) -> Unit) { listeners.remove(listener) }

    fun update(values: Map<String, MessageDeliveryStatus>) {
        values.forEach { (messageId, incoming) ->
            val current = states[messageId]
            states[messageId] = strongest(current, incoming)
            if (current != states[messageId]) listeners.forEach { listener -> listener(messageId) }
        }
        // Keep this process cache bounded during long-lived sessions.
        if (states.size > 5_000) {
            val excess = states.keys.take(states.size - 4_000)
            excess.forEach(states::remove)
        }
    }

    fun status(messageId: String, fallback: MessageDeliveryStatus): MessageDeliveryStatus =
        strongest(fallback, states[messageId])

    fun snapshot(messageIds: Collection<String>): Map<String, MessageDeliveryStatus> =
        messageIds.mapNotNull { id -> states[id]?.let { id to it } }.toMap()

    private fun strongest(
        first: MessageDeliveryStatus?,
        second: MessageDeliveryStatus?
    ): MessageDeliveryStatus = listOfNotNull(first, second).maxByOrNull {
        when (it) {
            MessageDeliveryStatus.SENDING -> 0
            MessageDeliveryStatus.SENT -> 1
            MessageDeliveryStatus.DELIVERED -> 2
            MessageDeliveryStatus.READ -> 3
        }
    } ?: MessageDeliveryStatus.SENT
}
