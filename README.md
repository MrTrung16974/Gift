# Sổ Chi Tiêu

App Android ghi thu chi từ thông báo ngân hàng, chạy hoàn toàn offline (không khai báo quyền `INTERNET`).

## Build

Cần JDK 17 và Android SDK 36.

    export JAVA_HOME=~/Library/Java/JavaVirtualMachines/ms-17.0.16/Contents/Home
    ./gradlew testDebugUnitTest     # unit test
    ./gradlew assembleRelease       # app/build/outputs/apk/release/app-release.apk

Bản release được ký bằng `release.jks` với mật khẩu trong `keystore.properties`. Hai file này không nằm trong git.
Hãy cất một bản sao ở nơi an toàn: mất chúng thì không thể cập nhật đè lên app đã cài.

## Android 15 trở lên che nội dung thông báo

Hệ thống có thể thay nội dung thông báo ngân hàng bằng "Sensitive notification content hidden", kể cả khi không có OTP.
App sẽ phát hiện và báo. Có hai cách xử lý:

1. Chỉ mở cho app này, qua adb, rồi tắt và bật lại quyền đọc thông báo:

       adb shell cmd appops set vn.personal.sochitieu RECEIVE_SENSITIVE_NOTIFICATIONS allow

2. Tắt "Thông báo nâng cao" trong cài đặt Thông báo. Mọi app có quyền đọc thông báo khi đó đều đọc được OTP.

## Khoản hàng tháng

Mỗi khoản có số tiền dự kiến, ngày đến hạn và từ khóa. Khoản chi có từ khóa khớp được tự gắn vào khoản đó, cho tháng
chưa đóng có hạn gần nhất (sớm tối đa 10 ngày, trễ tối đa 20 ngày); sai thì sửa trong chi tiết giao dịch.
Khoản đóng theo 6 tháng hoặc 1 năm (`everyMonths`, mốc `dueMonth`) hiện mọi tháng với phần cần để ra (số tiền chia đều), kế hoạch tháng
trừ phần đó; tháng đóng chỉ tính phần còn thiếu. Loại này được nhắc trước hạn nhưng không báo quá hạn.
Lời nhắc quá hạn và sắp đến hạn (3 ngày) nằm trong thông báo báo cáo hàng ngày.

## Khi ngân hàng không gửi thông báo

- **Chia sẻ biên lai:** chia sẻ ảnh biên lai tới "Ghi biên lai vào Sổ Chi Tiêu". ML Kit (mô hình nằm sẵn trong APK) đọc chữ trên máy,
  `ReceiptParser` tìm số tiền, người nhận, nội dung và giờ theo nhãn. Thông báo của cùng giao dịch đến sau trong 5 phút được gộp vào.
  Manifest gỡ các thành phần gửi số liệu của ML Kit.
- **Báo cáo:** theo ngày, tuần (từ thứ Hai), tháng, năm hoặc khoảng tùy chọn; xuất Excel (`Xlsx.kt`, không dùng thư viện) hoặc CSV đúng kỳ đang xem.
- **Hóa đơn thuộc tháng nào** (`MonthlyBills.reportedAt`): mọi kỳ (ngày, tuần, tháng, năm, tùy chọn), Chia lương, Sổ chi, Excel và thông báo hàng ngày xếp khoản định kỳ hàng tháng vào tháng nó đóng cho: trả trễ thì tính vào ngày cuối tháng đó, trả sớm thì vào ngày đầu. Nhờ vậy tổng thu, tổng chi các ngày cộng lại bằng tháng, các tháng bằng năm. Khoản kỳ dài theo ngày trả thật.
- **Chia tiền tháng** (`MonthPlan.kt`): thu vào, trừ khoản cố định (Nhà 10 triệu và khoản định kỳ chưa xếp nhóm), phần còn lại chia theo tỷ lệ tự quy về 100%. Danh mục và khoản định kỳ được xếp vào từng nhóm (`plan_groups`), sửa trong Báo cáo → Tháng → Sửa. Luôn tính chung mọi ngân hàng.
- **Ngày bắt đầu tháng** (`MonthCycle.kt`, Cài đặt hoặc Báo cáo → Tháng → Đổi ngày): một ngày thường lệ cho mọi tháng, cộng ngoại lệ cho từng tháng (lệch tối đa 10 ngày). Bắt đầu sau ngày 15 thì mang tên tháng sau (26/12 – 25/1 là tháng 1). Áp dụng cho Sổ chi, Báo cáo tháng và năm, kế hoạch, hạn mức tháng, mục tiêu. Khoản định kỳ cũng theo tháng này: đóng trong tháng nào là của tháng đó, mỗi tháng một lần (`MonthlyBills.monthFor`); đổi ngày bắt đầu thì `Ledger.syncBillMonths` chuyển các lần đóng đã ghi.
- **Chi vào mục nào** (`PeriodReport.spendingByGroup`) gom theo đúng nhóm của Chia lương (`PlanPlacement` dùng chung), bên trong là khoản định kỳ và danh mục; tiết kiệm hiện riêng, không cộng vào tổng chi.
- **Đối chiếu chia lương với chi theo mục** (`MonthPlan.savedPart`): đã chi và để dành + phải đóng đã đóng − để dành + phần đóng bằng tiền để ra từ trước = tổng chi.
- **Còn được tiêu** (thẻ đầu Sổ chi, chỉ ở tháng này): cùng số `MonthPlan.left` với Báo cáo. Mức mỗi ngày (`perDay`) đã trừ phần định để dành, đầu tư, quỹ chưa chuyển đi (`toSave`).
- **Xem giao dịch của từng khoản:** chạm vào một dòng trong "Chia lương" để xem các giao dịch (`PlanLine.entries`) và khoản định kỳ chưa đóng (`PlanLine.dues`) làm nên con số đó; tổng luôn khớp với `used` và `due`.
- **Hạn mức chỉ tính chi tiêu** (`FixedCosts.kt`): bỏ khoản định kỳ, danh mục hóa đơn và nhóm có số tiền cố định (Nhà…). Hạn mức tổng chi còn bỏ các danh mục thuộc nhóm đầu tư, tiết kiệm, quỹ (`buildsUp`), cho nợ, trả nợ (`isDebt`). Hạn mức đặt riêng cho chính danh mục đó thì vẫn tính đủ.
- **Hạn mức ngày** (`DailyShares.kt`): đặt số tiền cố định, hoặc chia đều cho mọi ngày của tháng (`autoDaily`). Tổng chi chia phần lương được chia cho các khoản chi tiêu trong Chia lương (không gồm khoản cố định, để dành, nợ, khoản định kỳ), không theo hạn mức tháng; danh mục thì chia hạn mức tháng của nó. Không tính theo số còn lại nên tiêu nhiều hay ít thì mức mỗi ngày vẫn như nhau.
- **Báo sắp hết** (`AlertManager.kt`): hạn mức và từng khoản chi theo tỷ lệ trong kế hoạch tháng hiện đỏ và gửi thông báo khi dùng đến 80% và 100% (`PlanLine.level`, gồm cả tiền giữ cho khoản định kỳ). Khoản cố định, tiết kiệm, đầu tư, quỹ và khoản nối mục tiêu không báo; chưa có lương thì chưa báo.
- **Sổ lớn:** mọi màn hình dùng chung `AppContainer.transactions` (đọc cả sổ một lần). Việc chạy sau mỗi lần ghi (`Ledger.change`, `AlertManager`, `CategoryAsker`) chỉ được dùng truy vấn hẹp, không gọi `dao.transactions()`. Số tiền dài tự thu nhỏ trong `AmountText`, không bị cắt.
- **Tiền đem chia** (`PlanIncome.kt`): kế hoạch tháng chỉ chia tiền lương, nhận theo nội dung; thưởng và thu khác vẫn là thu nhưng để riêng. Người dùng bật tắt từng khoản (`inPlan`), khoản cùng nội dung sau đó theo lựa chọn gần nhất.
- **Hoàn tiền** (`Refunds.kt`): nơi giữ tiền trước rồi hoàn (Grab, MoMo) không tính vào thu lẫn chi. Khoản hoàn được gắn vào khoản đã trừ theo mã giao dịch chung, hoặc đúng số tiền trong 7 ngày ở cùng ngân hàng.
- **Chuyển tiền ngoài kế hoạch** (`PlanLine.fromExtra`): để dành, đầu tư, quỹ, nợ, tiền nhà vượt phần đã định thì lấy từ thưởng và thu khác trước, hết mới trừ vào lương; nên nhận thưởng rồi chuyển đi không làm đổi phần lương đem chia. Khoản định kỳ hàng tháng (`PlanLine.regular`) và chi tiêu hàng ngày vượt mức thì luôn trừ vào lương.
- **Chia tiền với người khác** (`Splits.kt`): chia đều theo số người, hoặc mỗi người một số (`shares`, phần còn lại là của mình); tiền vào đúng số của một người thì được gợi ý trước. Khoản chi giữ số đã trả, `owed` là số chờ nhận; tiền vào được gắn (`repaysId`) làm phần chi giảm (`reimbursed`), tính vào ngày của khoản chi và không phải thu nhập. Riêng "Còn được tiêu" tính tiền trả lại ở tháng nhận (`Splits.carried`), kể cả trả dư và hoàn tiền chưa gắn, nên mỗi khoản được cộng đúng một lần. `Ledger.change` gọi `Splits.repair` sau mỗi lần ghi nên xóa, sửa, đổi loại đều khớp lại.
- **Cộng nhiều khoản để chia chung** (`splitGroup`): một bữa ăn trả nhiều lần thì trong chi tiết khoản chi chọn "Cộng thêm khoản khác", hoặc nhấn giữ trong Sổ chi để chọn nhiều khoản (`Splits.select`) rồi bấm "Chia tiền". Cả nhóm được xem như một khoản (`Splits.whole`) khi chia, nhận tiền và gợi ý; từng khoản vẫn nằm riêng trong sổ, số chờ và số đã nhận được phân về theo tỷ lệ (`spread`, `allotReceived`) nên báo cáo theo mục và theo tháng vẫn đúng. Tiền trả lại gắn vào khoản nào trong nhóm cũng là trả cho cả nhóm.
- **Tên và tin nhắn khi chia tiền:** `names` giữ tên từng người theo thứ tự phần phải trả. Tiền trả lại là của ai (`Splits.payersOf`): người dùng chọn (`payer`), rồi tên trong nội dung, rồi người duy nhất có đúng số đó; không rõ thì hỏi, không tự nhận cho ai. `SplitMessage` soạn tin nhắn để người dùng tự gửi qua màn hình chia sẻ của máy; tài khoản nhận tiền chỉ lưu trong cài đặt trên máy.
- **Mã QR nhận tiền** (`BankQr.kt`, `ReceiveQr.kt`): đọc mã từ ảnh tải lên hoặc vừa sao chép bằng ZXing trên máy, điền ngân hàng và số tài khoản theo VietQR. Chỉ lưu nội dung mã trong cài đặt (không lưu ảnh), bỏ số tiền gắn sẵn, tự vẽ lại để gửi. Một mã dùng chung cho mọi lần đòi tiền; mã khác tài khoản đang ghi trong tin nhắn thì vẫn gửi được, app chỉ nhắc và cho ghi lại tài khoản theo mã.
- **Tiền ngoài sổ khi chia chung** (bảng "Cộng lại để chia chung"): hỏi ai đã trả. Mình trả tiền mặt thì ghi thành khoản chi thật rồi cộng vào nhóm. Người khác trả thì chỉ nằm trong `extras`: làm tăng tổng bữa (`Splits.totalOf`), trừ vào phần người đó, không bao giờ vào chi tiêu. `Splits.transfers` tính ai đưa ai bao nhiêu; chỉ phần đưa cho mình được ghi vào `shares`, `owed`, nên nợ, tin nhắn, báo cáo không cần biết tới `extras`. Mình trả ít hơn phần mình thì app chỉ nhắc phải đưa ai bao nhiêu, không theo dõi khoản nợ đó.
- **Tôi trả riêng** (`solo`): trừ ra trước, phần còn lại mới chia đều cho cả nhóm. Nhập số từng người thì bỏ số này.
- **Danh mục của cả bữa** (`MealCategory.kt`): chọn mục cho một khoản thì các khoản chia chung theo cùng, trừ khoản định kỳ và khoản đã tách nhiều mục. Lúc mới gộp, khoản chưa có mục hoặc do app đoán theo mục của bữa, mục tự chọn được giữ. Khoản đi theo ghi `FORGOTTEN` để app không học theo.
- **Nợ theo từng người** (`Splits.debts`, `DebtSection.kt`, trong bộ lọc Chờ trả): gom các bữa còn nợ theo tên (không phân biệt dấu, hoa thường). Một lần chuyển trả nhiều bữa (`Splits.settle`) vẫn là một giao dịch: `repaysId` giữ bữa cuối, `repayParts` giữ phần của các bữa khác, `Splits.pieces` tách ra khi tính; bữa cũ được trả trước. Chỉ gợi ý (`debtFor`) khi nội dung có tên người đó hoặc đúng tổng số nợ.
- **Chia một khoản ra nhiều mục** (`Parts.kt`): giao dịch giữ nguyên số tiền ngân hàng báo, `parts` ghi các phần thuộc mục khác, phần còn lại thuộc danh mục chính. Báo cáo, Chia lương, hạn mức, mục tiêu tách bằng `Parts.expand`. Không áp dụng cho khoản định kỳ, chuyển nội bộ, tiết kiệm.
- **Mục tiêu tích lũy** (`Goals.kt`): số hiện có người dùng nhập lúc chốt (`saved`, `since`) cộng tiền vào các nhóm kế hoạch được nối (`plan_groups.goalId`) từ đó về sau; rút tiết kiệm thì giảm. Đổi cách nối nhóm hoặc danh mục thì chốt lại trước. Tháng dự kiến đủ tính theo mức trung bình tối đa 3 tháng trước, chưa có thì theo kế hoạch.
- **Theo ngân hàng:** lọc cả trang báo cáo và file xuất theo một ngân hàng; thẻ "Theo ngân hàng" gồm cả tiền nội bộ và tiết kiệm.
- **Để dành vào nhóm nào:** khoản gửi tiết kiệm mặc định vào nhóm Tiết kiệm; chọn được Quỹ ngắn hạn, Đầu tư… trong chi tiết giao dịch (`PlanPlacement.savingGroupOf`), vẫn không tính là chi.
- **Tiết kiệm:** loại `SAVING` riêng, không tính vào thu, chi, hạn mức; tiền gửi (đã bù tiền rút) được trừ khỏi chênh lệch. Nhận theo nội dung (`Savings.kt`) hoặc bật tay; tiền lãi vẫn là thu.
- **Tự xếp danh mục** (`CategoryLearner.kt`): cùng người nhận (`Payee.kt`), rồi cùng nội dung, mà người dùng đã tự chọn giống nhau từ 2 lần; sau đó mới đến từ khóa. Người nhận từng thuộc nhiều mục thì luôn hỏi. Không đoán được thì `CategoryAsker` hỏi trên thông báo với 3 nút. Chỉ lựa chọn tay (`categorySource = MANUAL`) được dùng để học.
- **Gợi ý theo hoàn cảnh** (`Habits.byContext`): số tiền và giờ gần những lần đã tự chọn chỉ dùng để xếp thứ tự gợi ý trên thông báo, form ghi tay, màn hình Chưa phân loại; không bao giờ tự xếp. Từ khóa bổ sung nằm ở `Categorizer.MORE`, thêm một lần cho máy cũ. Siêu thị thuộc mục "Đi chợ, siêu thị" (nhóm Thực phẩm); máy cũ được tách khỏi Mua sắm một lần (`Ledger.splitGroceries`).
- **Ghi tay nhanh** (`QuickEntry.kt`): mở form là gõ số tiền; gõ nội dung thì hiện ngay mục `CategoryLearner` sẽ ghi (lưu với `categoryId = null` để không tự học theo chính nó); mục hay dùng đứng trước; chạm một khoản hay dùng để điền lại. Nhấn giữ biểu tượng app có "Ghi khoản chi".
- **Tự sao lưu** (`AutoBackup.kt`, `BackupSchedule.kt`): người dùng chọn thư mục và mật khẩu một lần; việc nền chạy mỗi ngày, đủ một tuần thì ghi một bản `.sctbackup` rồi giải mã lại để kiểm tra. Mật khẩu được bọc bằng Keystore. Giữ 4 bản mới nhất và chỉ xóa bản do chính lần cài này tạo. Hỏng thì báo một lần và thử lại hôm sau.
- **Ô ngoài màn hình chính** (`TodayWidget.kt`, `TodayMoney.kt`): theo hạn mức ngày của tổng chi; không có thì chia đều phần còn lại của kế hoạch tháng (đã trừ phần để dành) cho các ngày còn lại, mức của hôm nay đứng yên trong ngày. Cập nhật sau `AlertManager.evaluate` và mỗi 30 phút; theo chế độ ẩn số tiền.
- **Xếp hàng loạt** (`CategorizeSheet.kt`): các khoản chưa phân loại được gom theo người nhận, rồi theo nội dung (`CategoryLearner.groups`). Chọn mục cho một khoản thì app đề nghị xếp luôn các khoản giống vậy (`similar`), không đụng tới khoản đã chọn tay; có hoàn tác. Từ khóa vừa bị sửa sang mục khác thì lần sau hỏi lại.
- **Tiền vào** không cần xác nhận; chỉ khoản chi đọc bằng bộ đọc chung mới phải xem lại.
- **Zalo:** `ChatSender` chỉ nhận tin có người gửi là ngân hàng; tin khác không được lưu. Cùng giao dịch báo qua hai app chỉ ghi một lần.
- **Đối chiếu số tài khoản:** cặp cùng số tiền và giờ không được tự ghép nếu thông báo ghi rõ tài khoản bên kia không phải của mình.
- **Tài khoản của tôi:** thông báo có số tài khoản của mình ở ngân hàng khác được ghi là chuyển nội bộ; vế còn thiếu do app tự tạo
  (fingerprint `inferred|`), được thay bằng thông báo thật nếu đến trong 5 phút và biến mất khi tách cặp.
- **Đối chiếu số dư** (Cài đặt): số dư mong đợi = mốc gần nhất cộng trừ mọi giao dịch sau mốc của ngân hàng đó.

## Thêm bộ đọc cho một ngân hàng

1. Trong app: Cài đặt → Mẫu thông báo → Tạo bản đã che, kiểm tra kỹ rồi chia sẻ.
2. Đặt mẫu đã che vào `app/src/test/resources/samples/`. Không commit thông báo thật.
3. Viết một `BankParser` trả về `confident = true` và đăng ký trong `ParserRegistry`.

Ngân hàng chưa có bộ đọc riêng dùng `GenericParser`; giao dịch của nó phải được xác nhận trước khi tính vào tổng.

## Giả lập thông báo (chỉ bản debug)

Tag bắt đầu bằng `MB`, `TECHCOMBANK` hoặc `TIMO`:

    adb shell "cmd notification post -t 'MB' MB_1 'TK 03xxx: -50,000VND|SD: 900,000VND|ND: GRAB'"

Trên Android 15+, chạy lệnh appops ở trên với package `vn.personal.sochitieu.debug` trước.
