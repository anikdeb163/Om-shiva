package com.example

import com.example.util.QrCodeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class QrCodeUtilsTest {

    @Test
    fun `buildMemberQrPayload generates SHIVASANGHA payload and parses cleanly`() {
        val payload = QrCodeUtils.buildMemberQrPayload("mem_123", "OS-2026-0001", "tok_abc")
        assertEquals("SHIVASANGHA|MEMBER|mem_123|OS-2026-0001|tok_abc", payload)

        val parsed = QrCodeUtils.parseMemberQrPayload(payload)
        assertNotNull(parsed)
        assertEquals("mem_123", parsed!!.memberId)
        assertEquals("OS-2026-0001", parsed.membershipNumber)
        assertEquals("tok_abc", parsed.qrToken)
    }

    @Test
    fun `parseMemberQrPayload accepts legacy OMSHIVA QR payloads`() {
        val parsed = QrCodeUtils.parseMemberQrPayload("OMSHIVA|MEMBER|mem_old|OS-2025-0009|tok_xyz")
        assertNotNull(parsed)
        assertEquals("mem_old", parsed!!.memberId)
        assertEquals("OS-2025-0009", parsed.membershipNumber)
        assertEquals("tok_xyz", parsed.qrToken)
    }

    @Test
    fun `parseMemberQrPayload parses shivasangha deep link URI`() {
        val parsed = QrCodeUtils.parseMemberQrPayload("shivasangha://member?id=mem_77&no=OS-2026-0077&t=tok_77")
        assertNotNull(parsed)
        assertEquals("mem_77", parsed!!.memberId)
        assertEquals("OS-2026-0077", parsed.membershipNumber)
        assertEquals("tok_77", parsed.qrToken)
    }

    @Test
    fun `parseMemberQrPayload supports membership number shortcut and rejects invalid text`() {
        val byNo = QrCodeUtils.parseMemberQrPayload("os-2026-0042")
        assertNotNull(byNo)
        assertEquals("OS-2026-0042", byNo!!.membershipNumber)

        assertNull(QrCodeUtils.parseMemberQrPayload(""))
        assertNull(QrCodeUtils.parseMemberQrPayload("https://example.com/random"))
        assertNull(QrCodeUtils.parseMemberQrPayload("shivasangha://member"))
    }
}
