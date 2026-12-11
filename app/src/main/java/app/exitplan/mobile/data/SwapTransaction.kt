package app.exitplan.mobile.data

import java.util.Base64

internal fun signedMessageMatches(unsigned: String, signed: String): Boolean {
    val unsignedMessage = transactionMessage(unsigned) ?: return false
    val signedMessage = transactionMessage(signed) ?: return false
    return unsignedMessage.contentEquals(signedMessage)
}

private fun transactionMessage(transaction: String): ByteArray? {
    val bytes = try {
        Base64.getDecoder().decode(transaction)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.isEmpty()) return null

    // A Solana transaction prefixes its message with a compact-u16 count and 64-byte signatures.
    val first = bytes[0].toInt() and 0xff
    val hasSecondByte = first >= 0x80
    val second = if (hasSecondByte) bytes.getOrNull(1)?.toInt()?.and(0xff) ?: return null else 0
    if (hasSecondByte && second != 1) return null
    val signerCount = (first and 0x7f) + (second shl 7)
    val messageStart = (if (hasSecondByte) 2 else 1) + signerCount * 64
    if (signerCount == 0 || messageStart >= bytes.size) return null
    val headerStart = messageStart + if (bytes[messageStart].toInt() < 0) 1 else 0
    if (headerStart + 2 >= bytes.size || (bytes[headerStart].toInt() and 0xff) != signerCount) return null
    return bytes.copyOfRange(messageStart, bytes.size)
}
