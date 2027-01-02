package vn.personal.sochitieu.domain

/** Đọc mã QR nhận tiền theo chuẩn VietQR (EMVCo): các trường nối nhau, mỗi trường gồm 2 số mã, 2 số độ dài, nội dung. */
object BankQr {
    /** @param bank tên ngân hàng, hoặc mã BIN nếu app chưa biết. */
    data class Info(val bank: String, val account: String, val name: String) {
        /** Dòng ghi vào tin nhắn: "MB Bank 0123456789 NGUYEN VAN A". */
        val line get() = listOf(bank, account, name).filter { it.isNotBlank() }.joinToString(" ")
    }

    /** @return null nếu không phải mã chuyển tiền ngân hàng, hoặc mã bị hỏng. */
    fun parse(payload: String): Info? {
        val root = fields(payload.trim())?.takeIf { it["00"] == "01" && valid(payload.trim()) } ?: return null
        val transfer = root["38"]?.let(::fields)?.takeIf { it["00"] == VIETQR } ?: return null
        val target = transfer["01"]?.let(::fields) ?: return null
        val account = target["01"]?.takeIf { it.isNotBlank() } ?: return null
        val bin = target["00"].orEmpty()
        return Info(BANKS[bin] ?: bin, account, root["59"].orEmpty().trim())
    }

    /** Bỏ số tiền và lời nhắn gắn sẵn: mỗi người trả một số khác nhau nên mã gửi cho nhóm không được ép số tiền. */
    fun withoutAmount(payload: String): String {
        val clean = payload.trim()
        if (parse(clean) == null) return clean
        val kept = fields(clean).orEmpty().filterKeys { it != "54" && it != "62" && it != "63" } + ("01" to "11")
        val body = kept.toSortedMap().entries.joinToString("") { (id, value) -> field(id, value) } + "6304"
        return body + crc(body)
    }

    /** Mã QR còn đúng với tài khoản đang ghi trong tin nhắn không; mã không phải của ngân hàng (ví điện tử) thì không kiểm được. */
    fun fits(payload: String, accountText: String): Boolean {
        val account = parse(payload)?.account ?: return true
        val compact = accountText.filterNot { it == ' ' || it == '.' || it == '-' }
        return Regex("(?<![0-9])${Regex.escape(account)}(?![0-9])", RegexOption.IGNORE_CASE).containsMatchIn(compact)
    }

    internal fun field(id: String, value: String) = id + value.length.toString().padStart(2, '0') + value

    /** CRC-16/CCITT-FALSE, 4 chữ số hex ở cuối mã. */
    internal fun crc(text: String): String {
        var crc = 0xFFFF
        text.toByteArray().forEach { b ->
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { crc = (if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1) and 0xFFFF }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    private fun valid(payload: String) =
        payload.length > 8 && payload.dropLast(4).endsWith("6304") && payload.takeLast(4).equals(crc(payload.dropLast(4)), ignoreCase = true)

    private fun fields(text: String): Map<String, String>? {
        val out = linkedMapOf<String, String>()
        var at = 0
        while (at < text.length) {
            val length = text.drop(at + 2).take(2).takeIf { it.length == 2 }?.toIntOrNull() ?: return null
            if (at + 4 + length > text.length) return null
            out[text.substring(at, at + 2)] = text.substring(at + 4, at + 4 + length)
            at += 4 + length
        }
        return out
    }

    internal const val VIETQR = "A000000727"
    private val BANKS = mapOf(
        "970422" to "MB Bank", "970407" to "Techcombank", "963388" to "Timo", "970436" to "Vietcombank", "970418" to "BIDV", "970415" to "VietinBank",
        "970405" to "Agribank", "970432" to "VPBank", "970423" to "TPBank", "970416" to "ACB", "970403" to "Sacombank", "970437" to "HDBank",
        "970441" to "VIB", "970443" to "SHB", "970431" to "Eximbank", "970426" to "MSB", "970448" to "OCB", "970440" to "SeABank",
        "970454" to "BVBank", "970449" to "LPBank", "970428" to "Nam A Bank", "970429" to "SCB", "970425" to "ABBANK", "970409" to "Bac A Bank",
        "970412" to "PVcomBank", "970419" to "NCB", "970427" to "VietABank", "970433" to "VietBank", "970438" to "BaoViet Bank", "970452" to "KienlongBank",
        "970424" to "Shinhan Bank", "546034" to "CAKE",
    )
}
