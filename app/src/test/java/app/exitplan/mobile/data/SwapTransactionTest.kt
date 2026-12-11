package app.exitplan.mobile.data

import java.util.Base64
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapTransactionTest {
    @Test
    fun acceptsAddedSignatureButRejectsChangedMessage() {
        val versionedMessage = byteArrayOf(0x80.toByte(), 1, 0, 1, 2, 3)
        val before = wire(ByteArray(64), versionedMessage)
        val signed = wire(ByteArray(64) { 42 }, versionedMessage)
        val changed = wire(ByteArray(64) { 42 }, versionedMessage + byteArrayOf(4))

        assertTrue(signedMessageMatches(before, signed))
        assertFalse(signedMessageMatches(before, changed))
    }

    @Test
    fun rejectsMalformedSignatureSection() {
        val valid = wire(ByteArray(64), byteArrayOf(1, 0, 1, 2, 3))
        assertFalse(signedMessageMatches(valid, "not base64"))
        assertFalse(signedMessageMatches(valid, wire(ByteArray(64), byteArrayOf(2, 0, 1))))
    }

    private fun wire(signature: ByteArray, message: ByteArray): String =
        Base64.getEncoder().encodeToString(byteArrayOf(1) + signature + message)
}
