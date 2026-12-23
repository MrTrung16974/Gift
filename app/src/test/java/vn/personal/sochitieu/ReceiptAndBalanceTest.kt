package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BalanceCheckEntity
import vn.personal.sochitieu.domain.BalanceGap
import vn.personal.sochitieu.domain.BalanceReconciler
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.OcrLine
import vn.personal.sochitieu.domain.ReceiptParser
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.sameAsReceipt

/** Bố cục biên lai ở đây là phỏng đoán, không phải mẫu thật của ngân hàng. */
class ReceiptAndBalanceTest {
    private val now = at("2026-12-22T10:10:00")
    private fun line(text: String, top: Int, left: Int = 60, height: Int = 40) = OcrLine(text, left, top, left + text.length * 20, top + height)
    private fun parse(vararg l: OcrLine) = ReceiptParser(ZONE).parse(l.toList(), now)

    @Test fun twoColumnReceipt() {
        val r = parse(
            line("11:23", 20), line("Chuyển khoản thành công", 200, height = 50), line("1.250.000 đ", 280, 300, 80),
            line("Người nhận", 450), line("TRẦN VĂN BÌNH", 452, 600), line("Số tài khoản", 520), line("0123456789", 520, 600),
            line("Phí", 590), line("3.300 đ", 590, 700), line("Nội dung", 660), line("tien an trua", 660, 600), line("nhom ban", 710, 600),
            line("Thời gian", 780), line("22/12/2026 10:05:30", 780, 550), line("Mã giao dịch", 850), line("FT26356987654321", 850, 560),
        )
        assertEquals(1_250_000L, r.amounts.first())
        assertFalse(3_300L in r.amounts)
        assertEquals("TRẦN VĂN BÌNH", r.recipient)
        assertEquals("tien an trua nhom ban", r.note)
        assertEquals(at("2026-12-22T10:05:30"), r.occurredAt)
        assertFalse(r.notCompleted)
    }

    @Test fun stackedLabels() {
        val r = parse(
            line("Số tiền", 100), line("VND 500,000", 150), line("Tên người nhận", 230), line("NGUYEN THI C", 280),
            line("Lời nhắn", 360), line("tien nha", 410), line("Số dư", 500), line("VND 9,000,000", 550), line("10:01 ngày 22 tháng 12, 2026", 620),
        )
        assertEquals(listOf(500_000L), r.amounts)
        assertEquals("tien nha - NGUYEN THI C", r.content)
        assertEquals(at("2026-12-22T10:01:00"), r.occurredAt)
    }

    @Test fun missingPiecesStayEmpty() {
        val r = parse(line("11:23", 20), line("Xin chào", 200), line("0987654321", 300))
        assertTrue(r.amounts.isEmpty())
        assertNull(r.occurredAt)
        assertEquals("", r.content)
    }

    @Test fun badOrFutureDatesAreIgnored() {
        assertNull(parse(line("45/12/2026 10:00", 10)).occurredAt)
        assertNull(parse(line("22/12/2027 10:00", 10)).occurredAt)
    }

    @Test fun failedTransferIsFlagged() = assertTrue(parse(line("Giao dịch thất bại", 10), line("50.000 đ", 80)).notCompleted)

    @Test fun letterOInsideNumbersIsZero() = assertEquals(listOf(100_000L), parse(line("Số tiền 100.0O0 VND", 10)).amounts)

    @Test fun findsTheTransactionAlreadyRecorded() {
        val txs = listOf(tx(1, Bank.TECHCOMBANK, amount = 50_000, time = now - 60_000), tx(2, Bank.MB, amount = 50_000, time = now))
        assertEquals(1L, sameAsReceipt(txs, Bank.TECHCOMBANK, 50_000, now)?.id)
        assertNull(sameAsReceipt(txs, Bank.TECHCOMBANK, 50_001, now))
        assertNull(sameAsReceipt(txs, Bank.TECHCOMBANK, 50_000, now + 11 * 60_000))
    }

    // Đối chiếu số dư
    private val check = BalanceCheckEntity(1, Bank.TECHCOMBANK, 10_000_000, now)

    @Test fun expectedBalanceUsesEveryMovementAfterTheCheck() {
        val txs = listOf(
            tx(1, Bank.TECHCOMBANK, amount = 1, time = now), // Đã nằm trong số dư đã nhập.
            tx(2, Bank.TECHCOMBANK, amount = 500_000, time = now + 1),
            tx(3, Bank.TECHCOMBANK, Direction.IN, amount = 200_000, time = now + 2),
            tx(4, Bank.TECHCOMBANK, amount = 1_003_300, fee = 3_300, type = TxType.TRANSFER, time = now + 3, linked = 9),
            tx(5, Bank.MB, amount = 70_000, time = now + 4),
        )
        assertEquals(10_000_000L - 500_000 + 200_000 - 1_003_300, BalanceReconciler.expected(check, txs))
    }

    @Test fun gapIsExplainedByAnUnlinkedTransferElsewhere() {
        val txs = listOf(
            tx(1, Bank.MB, Direction.IN, amount = 500_000, time = now + 1), tx(2, Bank.MB, Direction.IN, amount = 500_000, time = now - 1),
            tx(3, Bank.MB, Direction.IN, amount = 500_000, time = now + 1, linked = 8), tx(4, Bank.MB, amount = 500_000, time = now + 1),
        )
        val missing = BalanceGap(10_000_000, 9_500_000)
        assertEquals(-500_000L, missing.difference)
        assertEquals(listOf(1L), BalanceReconciler.transferCandidates(check, missing, txs).map { it.id })
        assertEquals(listOf(4L), BalanceReconciler.transferCandidates(check, BalanceGap(9_500_000, 10_000_000), txs).map { it.id })
        assertTrue(BalanceReconciler.transferCandidates(check, BalanceGap(1, 1), txs).isEmpty())
    }
}
