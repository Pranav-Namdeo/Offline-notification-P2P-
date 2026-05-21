package com.example.offlinenotification.models

enum class MessageType {
    VERIFICATION_REQUEST,
    VERIFICATION_RESPONSE,
    OVERRIDE_REQUEST,
    OVERRIDE_RESPONSE
}

data class NetworkMessage(
    val type: MessageType,
    val senderName: String,
    val payload: String = "" // Can hold status or secret code
)

enum class ReceiverStatus {
    NOT_SENT,
    PENDING,
    OVERRIDE_REQUESTED,
    VERIFIED,
    REJECTED
}
