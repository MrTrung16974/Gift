package vn.personal.sochitieu.domain

import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Khi nào tự sao lưu và giữ lại những bản nào. */
object BackupSchedule {
    const val KEEP = 4
    private val WEEK = TimeUnit.DAYS.toMillis(7)

    /** Việc nền chạy mỗi ngày nhưng lệch giờ, nên cho sớm nửa ngày để không trễ thành 8 ngày. */
    private val SLACK = TimeUnit.HOURS.toMillis(12)

    /** [lastAt] là lần thành công gần nhất, 0 là chưa có; nằm ở tương lai là đồng hồ từng chạy sai. */
    fun isDue(lastAt: Long, now: Long): Boolean = lastAt <= 0 || lastAt > now || now - lastAt >= WEEK - SLACK

    fun fileName(date: LocalDate) = "so-chi-tieu-tu-dong-$date.sctbackup"

    /**
     * [files] do chính app tạo, cũ trước; [added] là bản vừa ghi. Người dùng tự xóa một bản thì bản mới có thể mang lại đúng tên đó,
     * nên bỏ tên cũ đi để không xóa nhầm bản mới. @return các bản được giữ và các bản thừa.
     */
    fun split(files: List<String>, added: String): Pair<List<String>, List<String>> = (files - added + added).let { it.takeLast(KEEP) to it.dropLast(KEEP) }
}
