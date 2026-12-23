package vn.personal.sochitieu.domain

enum class Bank(val label: String) {
    MB("MB Bank"),
    TECHCOMBANK("Techcombank"),
    TIMO("Timo"),
    OTHER("Khác"),
}

/** Chiều tiền thực tế theo ngân hàng báo. Không đổi khi giao dịch được phân loại lại. */
enum class Direction { IN, OUT }

enum class TxType { INCOME, EXPENSE, TRANSFER, SAVING }

enum class TransferState {
    NONE,

    /** Nội dung chứa tài khoản/tên của mình: hoãn cảnh báo trong lúc chờ thông báo đối ứng. */
    PENDING,
    AUTO,
    MANUAL,
}

enum class BudgetPeriod(val label: String) { DAY("Ngày"), WEEK("Tuần"), MONTH("Tháng") }

fun Direction.defaultType() = if (this == Direction.IN) TxType.INCOME else TxType.EXPENSE
