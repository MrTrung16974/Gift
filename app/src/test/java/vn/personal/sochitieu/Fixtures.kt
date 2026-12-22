package vn.personal.sochitieu

import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.defaultType
import java.time.LocalDateTime
import java.time.ZoneId

val ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
fun at(text: String): Long = LocalDateTime.parse(text).atZone(ZONE).toInstant().toEpochMilli()

fun tx(
    id: Long, bank: Bank = Bank.MB, direction: Direction = Direction.OUT, amount: Long = 500_000, time: Long = at("2026-12-22T10:00:00"),
    type: TxType = direction.defaultType(), balance: Long? = null, timeFromText: Boolean = false, fee: Long = 0,
    categoryId: Long? = null, review: Boolean = false, linked: Long? = null, content: String = "ck",
) = TransactionEntity(
    id = id, bank = bank, direction = direction, type = type, amount = amount, feeAmount = fee, balance = balance, occurredAt = time,
    postedAt = time, timeFromText = timeFromText, content = content, categoryId = categoryId, needsReview = review, linkedTransactionId = linked,
)
