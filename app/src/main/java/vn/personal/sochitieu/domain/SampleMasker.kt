package vn.personal.sochitieu.domain

import kotlin.random.Random

/**
 * Che thông báo thô để chia sẻ làm mẫu viết bộ đọc. Giữ nguyên cấu trúc (dấu câu, số chữ số, ngày giờ)
 * nhưng đổi số tiền, số tài khoản và tên. Đây là che gần đúng: người dùng phải xem lại trước khi gửi.
 */
class SampleMasker(private val ownValues: List<String>, private val random: Random = Random.Default) {

    fun mask(text: String): String {
        var s = text
        ownValues.filter { it.isNotBlank() }.forEach { s = replaceFolded(s, it) }
        s = NAME.replace(s, "TEN NGUOI")
        return NUMBER.replace(s) { m ->
            if (DATE_OR_TIME.matches(m.value)) m.value else scramble(m.value)
        }
    }

    private fun scramble(v: String) = v.map { if (it.isDigit()) random.nextInt(1, 10).digitToChar() else it }.joinToString("")

    /** Tìm theo dạng không dấu nhưng thay trên chuỗi gốc. */
    private fun replaceFolded(s: String, value: String): String {
        val target = value.foldVietnamese()
        val pattern = target.split(' ').joinToString("\\s+") { word -> word.map { charClass(it) }.joinToString("") }
        val mask = if (target.all { it.isDigit() }) target.map { '9' }.joinToString("") else "TEN CUA TOI"
        return Regex(pattern, RegexOption.IGNORE_CASE).replace(s, mask)
    }

    private fun charClass(c: Char): String = VARIANTS[c]?.let { "[$it]" } ?: Regex.escape(c.toString())

    private companion object {
        val DATE_OR_TIME = Regex("""\d{1,2}[/-]\d{1,2}[/-](?:\d{4}|\d{2})|\d{1,2}:\d{2}(?::\d{2})?""")
        val NUMBER = Regex("""${DATE_OR_TIME.pattern}|\d+(?:[.,]\d+)*""")
        val NAME = Regex(
            """\b(?:NGUYEN|TRAN|LE|PHAM|HOANG|HUYNH|PHAN|VU|VO|DANG|BUI|DO|HO|NGO|DUONG|LY|DINH|TRINH|MAI|LUONG|CAO|DAO|TA|TO|TRUONG|LAM|HA)(?: [A-Z]+){1,3}\b""",
        )
        val VARIANTS = mapOf(
            'A' to "AÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬaàáảãạăằắẳẵặâầấẩẫậ",
            'D' to "DĐdđ",
            'E' to "EÈÉẺẼẸÊỀẾỂỄỆeèéẻẽẹêềếểễệ",
            'I' to "IÌÍỈĨỊiìíỉĩị",
            'O' to "OÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢoòóỏõọôồốổỗộơờớởỡợ",
            'U' to "UÙÚỦŨỤƯỪỨỬỮỰuùúủũụưừứửữự",
            'Y' to "YỲÝỶỸỴyỳýỷỹỵ",
        )
    }
}
