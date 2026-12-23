package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BalanceCheckEntity
import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.domain.BalanceGap
import vn.personal.sochitieu.domain.BalanceReconciler
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.ChatSender
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.OcrLine
import vn.personal.sochitieu.domain.ReceiptParser
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TransferMatcher.Evidence
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.parser.GenericParser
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

    // Tài khoản của mình
    private val own = listOf(
        OwnAccountEntity(1, "19031234567890", Bank.TECHCOMBANK), OwnAccountEntity(2, "0349998888", Bank.MB), OwnAccountEntity(3, "NGUYEN VAN A"),
    )
    private fun source(text: String, bank: Bank = Bank.MB, accounts: List<OwnAccountEntity> = own) = TransferMatcher.ownCounterpart(text, bank, accounts)

    @Test fun ownAccountNumberTellsTheOtherBank() {
        assertEquals(Bank.TECHCOMBANK, source("TK 0349998888|GD: +500,000VND|TU: NGUYEN VAN A - 19031234567890|ND: ck"))
        assertEquals(Bank.TECHCOMBANK, source("tu TK 1903xxxx7890 chuyen den"))
        assertEquals(Bank.TECHCOMBANK, source("tu ******7890"))
        assertEquals(Bank.MB, source("chuyen toi 0349998888", Bank.TECHCOMBANK))
    }

    @Test fun unrelatedNumbersAreNotOwnAccounts() {
        assertNull("chỉ có tài khoản nhận của chính ngân hàng này", source("TK 0349998888: +500,000VND"))
        assertNull("số dài hơn", source("ref 190312345678901"))
        assertNull("số cuối khác", source("tu 1903xxxx7891"))
        assertNull("thấy quá ít số", source("tu xxx890"))
        assertNull("tên không đủ chắc", source("NGUYEN VAN A chuyen tien"))
        assertNull("chưa chọn ngân hàng", source("tu 19031234567890", accounts = listOf(OwnAccountEntity(1, "19031234567890"))))
        assertNull("hai ngân hàng cùng khớp", source("19031234567890 8901112223", accounts = own + OwnAccountEntity(4, "8901112223", Bank.TIMO)))
    }

    @Test fun onlyNumbersCountAsAccounts() {
        assertEquals("19031234567890", TransferMatcher.accountDigits("1903 1234 5678 90"))
        assertNull(TransferMatcher.accountDigits("12345"))
        assertNull(TransferMatcher.accountDigits("NGUYEN VAN A"))
    }

    private fun evidence(out: String, into: String) = TransferMatcher.evidence(out, Bank.TECHCOMBANK, into, Bank.MB, own)

    @Test fun accountNumbersConfirmOrContradictAPair() {
        assertEquals(Evidence.CONFIRMED, evidence("TK 1903xxx -500,000 ND: ck", "+500,000 TU: NGUYEN VAN A - 19031234567890"))
        assertEquals(Evidence.CONFIRMED, evidence("chuyen den 0349998888", "+500,000 ND: ck"))
        assertEquals(Evidence.UNKNOWN, evidence("TK 19031234567890: -500,000 ND: ck luc 10:00 22/12/2026", "TK 0349998888: +500,000 ND: ck"))
        assertEquals("người khác gửi đến", Evidence.CONFLICT, evidence("-500,000 ND: ck", "+500,000 TU: LE B - 9704000011112222"))
        assertEquals("gửi cho người khác", Evidence.CONFLICT, evidence("Chuyển đến tài khoản 9999888877", "+500,000 ND: ck"))
        assertEquals("chưa khai số tài khoản", Evidence.UNKNOWN,
            TransferMatcher.evidence("den 9999888877", Bank.TECHCOMBANK, "x", Bank.MB, emptyList()))
    }

    // Tin qua Zalo
    @Test fun onlyBankSendersAreReadFromZalo() {
        val on = setOf(Bank.TECHCOMBANK, Bank.MB)
        assertEquals(Bank.TECHCOMBANK, ChatSender.bankOf("Techcombank", "x", on))
        assertEquals(Bank.TECHCOMBANK, ChatSender.bankOf("Techcombank (3 tin nhắn)", "x", on))
        assertEquals(Bank.TECHCOMBANK, ChatSender.bankOf("Zalo", "Techcombank: Số dư thay đổi", on))
        assertEquals(Bank.MB, ChatSender.bankOf("MB Bank", "x", on))
        assertNull("bạn bè nhắc tên ngân hàng", ChatSender.bankOf("Lan", "Techcombank vừa trừ 500,000 VND", on))
        assertNull(ChatSender.bankOf("Nhóm MB hội bạn", "x", on))
        assertNull("đang tắt", ChatSender.bankOf("Techcombank", "x", emptySet()))
    }

    @Test fun zaloStyleBalanceMessages() {
        fun p(t: String) = GenericParser(ZONE).parse("Techcombank", t, now)
        val a = p("Thông báo biến động số dư\nTài khoản: 1903xxxx7890\nSố tiền GD: -VND 1,200,000\nSố dư: VND 3,400,000\nNội dung: tien nha\nKhông chia sẻ OTP cho bất kỳ ai")!!
        assertEquals(listOf(Direction.OUT, 1_200_000L, 3_400_000L, "tien nha"), listOf(a.direction, a.amount, a.balance, a.content))
        assertEquals(50_000L, p("TK 1903xxxx7890 giảm 50.000 VND lúc 10:05 22/12/2026. Số dư: 100.000 VND")!!.amount)
        assertNull("mã OTP", p("Mã OTP 123456 để chuyển 500,000 VND"))
        assertNull("quảng cáo", p("Ưu đãi hoàn tiền đến 500.000 VND khi mở thẻ"))
    }
}
