# Bài làm CinemaBox – Database + Backend

Họ tên: Mai Sơn Việt
Mã sinh viên:101113
Lớp: HCM-CNTT1-K24

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Dùng một câu UPDATE có điều kiện `available_seats >= quantity` để giữ ghế nguyên tử trong CSDL; vì vậy các request cùng suất chiếu được tuần tự hoá ở dòng suất chiếu và không thể bán vượt ghế. Giao dịch giữ khoá dòng qua lúc gọi cổng thanh toán; tăng `LOCK_TIMEOUT` để request chờ không bị từ chối nhầm khi có nhiều request. Đã kiểm chứng bằng test đồng thời đặt thành công và test đồng thời trộn thanh toán thành công/thất bại.

### Cách bạn hoàn tác khi thanh toán lỗi

Giảm ghế và gọi cổng thanh toán trong cùng transaction. Khi `PaymentFailedException` được ném, Spring rollback thay đổi số ghế; bản ghi booking chỉ được lưu sau khi thanh toán thành công nên không tạo booking CONFIRMED cho giao dịch bị từ chối.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- `BookingApiTest.paymentFailureRollsBackSeatAndBooking`: payment bị từ chối thì số ghế và số booking CONFIRMED không đổi.
- `BookingApiTest.simultaneousBookingsNeverOversell`: nhiều request cùng đặt thành công, kiểm tra số ghế, số booking và payment_ref.
- `BookingApiTest.simultaneousPaymentFailuresDoNotConsumeSeats`: nhiều luồng đồng thời trộn thanh toán thành công/thất bại, kiểm tra chỉ booking thành công trừ ghế.
- `BookingApiTest.goldDiscountAndCancellationRestoreSeats`: giảm 20% cho GOLD và huỷ vé trả lại ghế.
- `CoreApiTest`: kiểm tra API phòng, tạo khách/validation/email trùng, phân trang và JSON hỏng.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Hoàn thiện các API CinemaBox và giữ dữ liệu đặt vé đúng khi đồng thời. | Dùng UPDATE có điều kiện trong transaction để giữ ghế; chỉ lưu booking sau khi thanh toán thành công để lỗi thanh toán rollback được. | Giữ cách cập nhật nguyên tử và thứ tự xử lý. Bổ sung kiểm tra số ghế/payment_ref qua test đơn và test đồng thời; `.\gradlew.bat test` chạy xanh. |
| 2 | Làm API khách hàng/phòng và định dạng lỗi theo đề. | Dùng DTO, Bean Validation, service/repository; phân trang bằng `PageRequest`, đếm suất chiếu bằng truy vấn count. | Giữ mô hình controller–service–repository và DTO; chuẩn hoá `fullName` trước validation để tên chỉ có khoảng trắng không lọt qua độ dài tối thiểu. Kiểm chứng bằng `CoreApiTest`. |
| 3 | Viết và kiểm tra sáu câu SQL cùng bảng employees. | Dùng JOIN/LEFT JOIN, GROUP BY/HAVING và ràng buộc DB cho bảng mới. | Giữ cách viết theo cột nghiệp vụ, dùng DISTINCT khi đếm phim và lọc CONFIRMED trong điều kiện JOIN để vẫn giữ thể loại chưa có vé. Đã chạy các script trên H2 MySQL mode cùng schema/data mẫu. |
