# 10. Tài sản và chủ nhà

Nguồn: bản thiết kế mục 7.1, 6.3, 6.5, 6.6, 6.8, mục 3 · Dịch vụ: Tài sản (chính); Cho thuê, Tài chính, Thông báo, Bảo trì giữ bản sao · Màn hình: Cơ sở và phòng, Sửa cơ sở phòng và đồ đạc, Chủ nhà

## Mục đích

Giữ danh mục gốc mà mọi dịch vụ khác dựa vào: ai là chủ, có những cơ sở nào, mỗi cơ sở có những phòng nào, trong phòng có đồ gì. Mỗi cơ sở gắn với một chủ nhà ngay từ đầu, kể cả khi chủ là chính chủ dự án, để phần 3 làm bảng kê cho chủ nhà khác mà không phải sửa nền.

Đây là nghiệp vụ của kế hoạch 1 (property-service), xây đầu tiên.

## Ai tham gia

- Quản trị: tạo và sửa chủ nhà, cơ sở, phòng, giá niêm yết; ngừng dùng và dùng lại chủ nhà, cơ sở, phòng.
- Nhân viên: xem mọi thứ; chỉ sửa được danh mục đồ đạc của phòng.
- Tài sản: giữ dữ liệu gốc, phát sự kiện.
- Các dịch vụ khác: giữ bản sao tối thiểu.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: khi thiết lập hệ thống; khi nhận thêm một cơ sở hoặc một chủ nhà; khi đổi thông tin, đổi đồ đạc, ngừng dùng một phòng, hoặc dùng lại một chủ nhà, cơ sở, phòng đã ngừng (Q-46).
- Xong: dữ liệu đã lưu ở Tài sản **và** sự kiện đã tới các dịch vụ nghe. Bản sao có thể chậm vài giây.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Quản trị | Tạo chủ nhà: tên, loại (chính chủ dự án hoặc chủ bên ngoài), liên hệ, tài khoản ngân hàng của chủ nhà | Tài sản: chủ nhà, phiên bản 1 | "Chủ nhà được tạo, sửa" |
| 2 | Quản trị | Tạo cơ sở thuộc một chủ nhà: tên, loại (tòa apartment, villa), địa chỉ | Tài sản: cơ sở | "Cơ sở được tạo, sửa" |
| 3 | Quản trị | Tạo phòng thuộc cơ sở: mã, tên, loại (phòng trong tòa nhà, nguyên villa), tầng, diện tích, giá thuê niêm yết, đang dùng | Tài sản: phòng | "Phòng được tạo, sửa" |
| 4 | Quản trị hoặc nhân viên | Lập và sửa danh mục đồ đạc của phòng: tên, số lượng, tình trạng | Tài sản: đồ đạc của phòng | "Đồ đạc của phòng được thay" |
| 5 | Các dịch vụ nghe | Cập nhật bản sao nếu số phiên bản mới hơn bản đang giữ | Bản sao ở Cho thuê, Tài chính, Thông báo, Bảo trì | Không |
| 6 | Quản trị | Sửa thông tin (tên, địa chỉ, giá niêm yết...): số phiên bản tăng một | Tài sản | Sự kiện "được tạo, sửa" mang **toàn bộ** trạng thái hiện tại |
| 7 | Quản trị | Ngừng dùng một phòng hoặc cơ sở. Tài sản từ chối nếu bản sao hợp đồng cho thấy đang có hợp đồng | Tài sản: phòng "ngừng" | "Phòng được tạo, sửa" |
| 8 | Quản trị | Dùng lại một chủ nhà, cơ sở hoặc phòng đã ngừng (Q-46), theo điều kiện ở "Sơ đồ trạng thái" | Tài sản: đối tượng "đang dùng", phiên bản tăng một | Sự kiện "được tạo, sửa" của đối tượng đó, `active` là đúng |
| 9 | Quản trị | "Phát lại toàn bộ" khi đưa một dịch vụ mới vào chạy | Không | Phát lại trạng thái hiện tại của mọi chủ nhà, cơ sở, phòng, đồ đạc |

Mọi thay đổi ở Tài sản và sự kiện tương ứng ghi trong cùng một giao dịch, qua bảng chờ gửi (6.5).

## Sơ đồ trạng thái

- Phòng (7.1): `đang dùng ⇄ ngừng`. Chuyển sang "ngừng" bị chặn khi đang có hợp đồng. Dùng lại (Q-46) đòi cơ sở đang dùng (409 `PARENT_INACTIVE`), và với villa đòi chưa có đơn vị khác đang dùng (409 `VILLA_ALREADY_HAS_UNIT`). Không có xóa.
- Cơ sở: `đang dùng ⇄ ngừng`. Mục 7.1 chỉ nêu trạng thái cho phòng, 6.8 nhắc cả cơ sở; mã làm theo đề xuất ở điểm còn mở 3. Ngừng bị chặn khi còn phòng đang dùng (409 `HAS_ACTIVE_CHILDREN`). Dùng lại (Q-46) đòi chủ nhà đang dùng (409 `PARENT_INACTIVE`) và không bật lại phòng của nó.
- Chủ nhà: `đang dùng ⇄ ngừng`; ngừng bị chặn khi còn cơ sở đang dùng (409 `HAS_ACTIVE_CHILDREN`); dùng lại không có điều kiện.
- Ở cả ba: ngừng hay dùng lại một đối tượng đã ở trạng thái đó thì 200, không ghi, không sự kiện, phiên bản giữ nguyên.
- "Đang thuê" hay "trống" **không** phải trạng thái của phòng ở Tài sản; đó là kết quả của lịch chiếm chỗ ở Cho thuê. Giao diện ghép hai nguồn.

## Quy tắc phải giữ

- Mỗi phòng gắn với một chủ nhà, kể cả khi chủ là chính chủ dự án (mục 3; quyết định đã chốt trong CLAUDE.md).
- Chủ nhà gắn ở cấp cơ sở; mọi phòng trong một cơ sở thuộc cùng một chủ (7.1) (đề xuất).
- Villa là một đơn vị cho thuê duy nhất, thuê nguyên căn (7.1) (đã chốt).
- Tài khoản ngân hàng của chủ nhà dùng để trả tiền cho chủ nhà ở phần 3; tài khoản thu tiền của khách cấu hình ở Tài chính (7.1) (không nhãn).
- Đồ đạc là danh sách đơn giản (tên, số lượng, tình trạng), làm mẫu cho biên bản bàn giao (7.1) (không nhãn).
- "Cấu hình" gồm chủ nhà, cơ sở, phòng và giá niêm yết; chỉ quản trị sửa được (6.6) (không nhãn; mục có sửa 28/11).
- Nhân viên sửa được danh mục đồ đạc của phòng, vì đó là việc hằng ngày (6.6) (không nhãn; mục có sửa 28/11).
- Kiểm tra vai trò làm ở từng dịch vụ; cổng chỉ kiểm tra mã đăng nhập hợp lệ (6.3, 6.6) (không nhãn; mục có sửa 28/11).
- Không ngừng dùng được một phòng hoặc cơ sở đang có hợp đồng; Tài sản biết nhờ bản sao hợp đồng từ Cho thuê (6.8) (đề xuất). Tài sản nghe "Hợp đồng được tạo, sửa" và giữ bản sao tối thiểu (hợp đồng, phòng, trạng thái). "Đang có hợp đồng" là hợp đồng "có hiệu lực" hoặc "đã báo kết thúc"; nháp và "chờ xử lý cọc" không chặn. Ngừng dùng phòng hoặc cơ sở có hợp đồng như vậy: 409 `HAS_ACTIVE_CONTRACT` ("Phòng đang có hợp đồng, chưa ngừng dùng được" / "Cơ sở còn phòng đang có hợp đồng"). Với cơ sở, kiểm cả phòng đã ngừng dùng, và kiểm trước "còn phòng đang dùng" (`HAS_ACTIVE_CHILDREN`). Đã xây ở kế hoạch 2b, việc 13 (Q-47; quyết định 29/11); chi tiết ở `docs/dich-vu/property-service.md`, mục "Bản sao hợp đồng".
- Nhận hợp đồng có hiệu lực trên một phòng đã ngừng: Tài sản vẫn ghi bản sao, ghi log cảnh báo (chỉ mã hợp đồng và mã phòng) và tăng số đo `bmy.property.contract.on.inactive.unit`, không tự đảo (Q-47; quyết định 29/11).
- Vì bản sao có thể chậm, Cho thuê cũng từ chối kích hoạt hợp đồng trên phòng đã ngừng dùng (6.8) (đề xuất).
- Không dịch vụ nào đọc database của Tài sản; chỉ nhận qua sự kiện (6.4, 6.5) (đề xuất ở 6.4).
- Sự kiện "được tạo, sửa" mang toàn bộ trạng thái và số phiên bản tăng dần; bên nhận bỏ qua bản cũ hơn (6.5) (không nhãn).
- Có thao tác "phát lại toàn bộ", chỉ quản trị gọi được; phát lại nhiều lần không gây hại (6.5) (không nhãn).
- Mọi thao tác ghi lại người tạo, người sửa cuối và thời điểm; chưa có lịch sử từng lần sửa (6.6) (không nhãn).
- Vai trò chủ nhà (chỉ xem) khai báo sẵn trong Keycloak nhưng chưa dùng; phần 3 gắn tài khoản với bản ghi chủ nhà bằng mã người dùng Keycloak (6.6) (không nhãn).
- Tài sản không giữ và không cần biết lịch đóng tiền. Bộ mặc định của cơ sở (trả trước hay trả sau, hạn đóng cố định hay theo ngày bắt đầu hợp đồng) nằm ở Cho thuê, gắn với mã cơ sở; nghiệp vụ này chạy như nhau với mọi lịch, và kế hoạch 1 không phải chừa trường nào cho nó (7.2b; cài đặt đã chốt, cách tổ chức là đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Chủ nhà / cơ sở / phòng được tạo, sửa | Tài sản | Cho thuê, Tài chính, Thông báo, Bảo trì | Cập nhật bản sao (mã, tên, địa chỉ, thuộc chủ nào) |
| Đồ đạc của phòng được thay | Tài sản | Cho thuê | Cập nhật mẫu biên bản bàn giao |
| Hợp đồng được tạo, sửa | Cho thuê | Tài sản | Biết phòng nào đang có hợp đồng để chặn việc ngừng dùng |

Ở kế hoạch 1 chưa có dịch vụ nào nghe. Sự kiện phát khi chưa có ai nghe không được giữ lại; vì thế mới cần "phát lại toàn bộ".

## Ngoại lệ và sửa sai

- **Tạo nhầm phòng hoặc cơ sở:** không có xóa. Ngừng dùng, hoặc sửa lại thông tin; ngừng nhầm thì dùng lại được (Q-46).
- **Ngừng dùng phòng đúng lúc Cho thuê đang kích hoạt hợp đồng:** một trong hai bên sẽ chặn; nếu cả hai cùng lọt (cửa sổ vài giây) thì phòng "ngừng" mà có hợp đồng. Khi nhận sự kiện hợp đồng có hiệu lực cho một phòng đã ngừng, Tài sản ghi log cảnh báo và tăng số đo; không tự đảo (Q-47).
- **Đổi giá niêm yết:** không ảnh hưởng hợp đồng đang chạy; hợp đồng có giá thuê theo giai đoạn riêng ([05](05-gia-han-va-tang-gia.md)).
- **Đổi đồ đạc sau khi đã có biên bản:** biên bản đã ký giữ nguyên nội dung lúc ký; mẫu mới chỉ áp cho biên bản lập sau.
- **Đổi tên phòng:** hóa đơn đã phát hành giữ tên cũ (ảnh chụp tại thời điểm phát hành, 6.5); bản sao ở các dịch vụ đổi theo.
- **Đổi chủ nhà của một cơ sở:** xem điểm còn mở 2.
- **Bản sao lệch:** kiểm tra hàng đợi lỗi của dịch vụ nghe; cần thì phát lại toàn bộ.

## Ví dụ trong dữ liệu mẫu

- Hai chủ nhà: `[TÊN CỦA BẠN]` (chính chủ dự án, 2 cơ sở) và `[TÊN CHỦ NHÀ KHÁC]` (chưa có cơ sở). Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 4.
- Apartment 12 phòng, 4 tầng, mã P.101 đến P.401, diện tích 22–30 m², giá niêm yết P.401 là 7.000.000 ₫; Villa là một đơn vị, 3 phòng ngủ (mục 4).
- Đồ đạc dùng làm mẫu biên bản: giường và nệm, tủ quần áo, rèm cửa, máy lạnh, chìa khóa (mục 7, mục 8).

## Kiểm thử cần có

- Tạo chủ nhà, cơ sở, phòng: mỗi lần có đúng một sự kiện trong bảng chờ gửi, cùng giao dịch; giao dịch lỗi thì không có sự kiện.
- Sửa ba lần liên tiếp: phiên bản 1, 2, 3, 4; mỗi sự kiện mang toàn bộ trạng thái.
- Hai người sửa cùng một phòng đồng thời: không mất cập nhật, phiên bản không trùng.
- Nhân viên: tạo hoặc sửa chủ nhà, cơ sở, phòng, giá niêm yết bị từ chối (403); sửa đồ đạc được; xem được hết.
- Không có mã đăng nhập: 401 ở cổng và ở dịch vụ.
- Mã phòng trùng trong một cơ sở: từ chối với `code` ổn định; cùng mã ở hai cơ sở: được.
- Phòng không thể tạo dưới cơ sở không tồn tại; cơ sở không thể tạo dưới chủ nhà không tồn tại.
- Ngừng dùng phòng đang có hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" (theo bản sao): từ chối với 409 `HAS_ACTIVE_CONTRACT`. Hợp đồng nháp hoặc "chờ xử lý cọc": ngừng được. Sau khi hợp đồng kết thúc: được. Ngừng cơ sở có phòng đang có hợp đồng như vậy: từ chối.
- Nhận sự kiện hợp đồng có hiệu lực cho phòng đã ngừng: có log cảnh báo và số đo tăng; phòng vẫn "ngừng", hợp đồng không bị đụng.
- Dùng lại (chỉ quản trị): đã đang dùng thì 200, không sự kiện, phiên bản giữ nguyên; cơ sở dưới chủ nhà đã ngừng, phòng dưới cơ sở đã ngừng: 409 `PARENT_INACTIVE`; dùng lại cơ sở không bật lại phòng; villa đã có đơn vị khác đang dùng: 409 `VILLA_ALREADY_HAS_UNIT`; dùng lại phòng song song với ngừng dùng cơ sở của nó không để lại phòng đang dùng dưới cơ sở đã ngừng; hai lần dùng lại cùng một phòng song song đều 200, đúng một sự kiện.
- Phát lại toàn bộ: số sự kiện bằng số đối tượng; gọi hai lần không làm bản sao sai; nhân viên gọi bị từ chối.
- Bên nghe (viết ở kế hoạch 2): sự kiện phiên bản cũ đến sau bị bỏ qua; sự kiện trùng bị bỏ qua.
- Tên có dấu ("Tầng 3", địa chỉ tiếng Việt) nguyên vẹn qua API, database, sự kiện.
- Lỗi trả về dạng `application/problem+json` có `code`.
- Giá niêm yết: số nguyên, không âm; diện tích có phần lẻ được.

## Màn hình liên quan

- [Cơ sở và phòng](../man-hinh/02-rooms.md)
- [Sửa cơ sở, phòng và đồ đạc](../man-hinh/21-propertyedit.md)
- [Chủ nhà](../man-hinh/22-owners.md)
- [Lịch phòng](../man-hinh/06-timeline.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

1. **Đã chốt (Q-47; quyết định 29/11):** "đang có hợp đồng" là "có hiệu lực" hoặc "đã báo kết thúc". Hợp đồng nháp và "chờ xử lý cọc" không chặn, vì nháp chưa giữ lịch và phòng đã trống khi chờ cọc. Ngừng dùng khi đang có hợp đồng: 409 `HAS_ACTIVE_CONTRACT`.
2. Đổi chủ nhà của một cơ sở. Bản thiết kế không cấm và không tả. Bút toán cũ đã gắn chủ nhà cũ. (đề xuất) Cho đổi, có ngày hiệu lực là thời điểm sửa; bút toán sau đó gắn chủ mới, bút toán trước giữ nguyên. Chặn đổi khi cơ sở còn hóa đơn chưa thu đủ, cho đến khi phần 3 thiết kế kỹ.
3. Cơ sở có trường "đang dùng hay ngừng" không? 7.1 chỉ ghi cho phòng, 6.8 nhắc cả cơ sở. (đề xuất) Có; ngừng cơ sở đòi mọi phòng đã ngừng.
4. **Đã chốt (Q-46; quyết định 29/11; đã xây ở kế hoạch 2a):** vẫn không có xóa; ngừng dùng là đủ. Đối tượng đã ngừng thì quản trị dùng lại được, theo điều kiện ở "Sơ đồ trạng thái".
5. **Đã chốt (Q-47; quyết định 29/11):** phòng "ngừng" mà vẫn có hợp đồng do hai bên cùng lọt trong cửa sổ chậm: khi Tài sản nhận sự kiện hợp đồng có hiệu lực cho một phòng đã ngừng, nó ghi cảnh báo vận hành (log và số đo); không tự đảo.
6. Tài sản có phải dịch vụ ra đời sau so với Cho thuê không? Không: Tài sản ra trước. Nhưng nó chỉ bắt đầu nghe sự kiện hợp đồng khi Cho thuê có mặt; ở kế hoạch 1, việc chặn ngừng dùng chưa có dữ liệu để chặn. Kế hoạch 2b (việc 13) thêm hàng đợi `property.contract-copy`; hợp đồng tạo trước khi hàng đợi có mặt chỉ tới được bằng "phát lại toàn bộ" của Cho thuê (Q-38).
7. Mã phòng có đổi được sau khi tạo không? Mã phòng có thể nằm trong mã hóa đơn (dữ liệu mẫu: `HD2611P203`). (đề xuất) Đổi được; mã hóa đơn đã sinh không đổi.
8. Một cơ sở nhiều tài khoản nhận tiền hoặc tài khoản riêng theo cơ sở: dữ liệu để sẵn ở Tài chính (8.3), không nằm ở Tài sản.
9. Tình trạng đồ đạc là chữ tự do hay danh mục? (đề xuất) Danh mục ngắn (mới, tốt, cũ, hỏng) kèm ghi chú, để so nhận và trả cạnh nhau có nghĩa.
