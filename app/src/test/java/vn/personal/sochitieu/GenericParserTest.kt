package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.parser.GenericParser

/** Mẫu ở đây là phỏng đoán để kiểm tra các dấu hiệu chung, không phải mẫu thật của ngân hàng. */
class GenericParserTest {
    private val posted = at("2026-12-22T10:01:30")
    private fun parse(text: String, title: String = "") = GenericParser(ZONE).parse(title, text, posted)

    @Test fun debitWithCommaSeparators() {
        val p = parse("TK 03xxx789|GD: -50,000VND 22/12/26 10:00|SD: 1,234,567VND|ND: GRAB thanh toan")!!
        assertEquals(Direction.OUT, p.direction)
        assertEquals(50_000L, p.amount)
        assertEquals(1_234_567L, p.balance)
        assertEquals("GRAB thanh toan", p.content)
        assertEquals(at("2026-12-22T10:00:00"), p.occurredAt)
        assertTrue(p.timeFromText)
        assertFalse(p.confident)
    }

    @Test fun creditInTitleWithCurrencyFirst() {
        val p = parse("Tài khoản: 1903xxxx\nSố dư: VND 2,000,000\nluong thang 12", title = "+ VND 1,500,000")!!
        assertEquals(Direction.IN, p.direction)
        assertEquals(1_500_000L, p.amount)
        assertEquals(2_000_000L, p.balance)
        assertFalse(p.timeFromText)
        assertEquals(posted, p.occurredAt)
    }

    @Test fun verbWithDotSeparators() {
        val up = parse("Tài khoản 8900xxx vừa tăng 100.000 VND vào 22/12/2026 10:00. Số dư hiện tại: 5.000.000 VND. Mô tả: ABC")!!
        assertEquals(Direction.IN to 100_000L, up.direction to up.amount)
        assertEquals(5_000_000L, up.balance)
        val down = parse("Tài khoản 8900xxx vừa giảm 1.100.000 VND. Số dư hiện tại: 5.000.000 VND.")!!
        assertEquals(Direction.OUT to 1_100_000L, down.direction to down.amount)
    }

    @Test fun missingBalance() {
        val p = parse("TK 123xxx456: -200.000đ. ND: tien an")!!
        assertEquals(200_000L, p.amount)
        assertNull(p.balance)
    }

    @Test fun decimalsAreNotPartOfTheAmount() {
        assertEquals(1_234_567L, parse("TK 123xxx: -1,234,567.00 VND. SD: 10,000.00 VND")!!.amount)
    }

    @Test fun numbersInsideContentAreIgnored() {
        val p = parse("TK 123xxx|GD: +300,000VND|SD: 900,000VND|ND: tra no -999,000 VND SD: 1")!!
        assertEquals(300_000L, p.amount)
        assertEquals(900_000L, p.balance)
    }

    @Test fun farAwayDateFallsBackToPostTime() {
        assertEquals(posted, parse("TK 123xxx: -200.000đ. SD: 1.000.000đ. Han 01/01/2030 10:00")!!.occurredAt)
    }

    @Test fun nonTransactionsAreIgnored() {
        assertNull(parse("Ưu đãi hoàn tiền đến 500.000đ khi thanh toán bằng thẻ"))
        assertNull(parse("Nhận ngay voucher 100.000đ, giảm giá -50.000đ cho đơn đầu tiên"))
        assertNull(parse("Mã OTP của bạn là 123456 cho giao dịch -500.000 VND"))
        assertNull(parse("Phiên bản mới đã sẵn sàng, cập nhật trước 31/12/2026"))
    }
}
