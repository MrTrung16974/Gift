package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.domain.BankQr

class BankQrTest {
    private fun qr(bin: String = "970422", account: String = "0123456789", extra: String = "", name: String = ""): String {
        val f = BankQr::field
        val target = f("00", bin) + f("01", account)
        val body = f("00", "01") + f("01", if (extra.isEmpty()) "11" else "12") + f("38", f("00", BankQr.VIETQR) + f("01", target) + f("02", "QRIBFTTA")) +
            f("53", "704") + extra + f("58", "VN") + (if (name.isEmpty()) "" else f("59", name)) + "6304"
        return body + BankQr.crc(body)
    }

    @Test fun checksumMatchesTheStandard() = assertEquals("29B1", BankQr.crc("123456789"))

    @Test fun readsBankAndAccount() {
        assertEquals("MB Bank 0123456789", BankQr.parse(qr())?.line)
        assertEquals("Techcombank 19001 NGUYEN VAN A", BankQr.parse(qr("970407", "19001", name = "NGUYEN VAN A"))?.line)
        assertEquals("ngân hàng chưa biết thì giữ mã", "999999 0123456789", BankQr.parse(qr("999999"))?.line)
    }

    @Test fun rejectsOtherOrBrokenCodes() {
        assertNull(BankQr.parse("https://example.com"))
        assertNull(BankQr.parse(""))
        assertNull("sai một số thì không nhận", BankQr.parse(qr().replace("0123456789", "0123456780")))
    }

    @Test fun amountIsRemovedSoEveryoneCanPayTheirOwn() {
        val fixed = qr(extra = BankQr.field("54", "500000"))
        val clean = BankQr.withoutAmount(fixed)
        assertEquals(qr(), clean)
        assertEquals("mã khác giữ nguyên", "https://example.com", BankQr.withoutAmount("https://example.com"))
    }

    @Test fun onlyFitsItsOwnAccount() {
        assertTrue(BankQr.fits(qr(), "MB 0123 456 789 NGUYEN VAN A"))
        assertFalse(BankQr.fits(qr(), "MB 90123456789"))
        assertFalse(BankQr.fits(qr(), ""))
        assertTrue("ví điện tử không kiểm được", BankQr.fits("momo-code", "MB 1"))
    }
}
