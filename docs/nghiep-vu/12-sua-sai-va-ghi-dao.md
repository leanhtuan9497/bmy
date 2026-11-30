# 12. Sửa sai và ghi đảo

Nguồn: bản thiết kế mục 8.2 (phần sửa sai), 7.4, mục 5, 6.5, 6.6 · Dịch vụ: Tài chính (chính), Cho thuê, Thông báo · Màn hình: Chốt kỳ và hóa đơn nháp, Chi tiết hóa đơn, Sổ cái, Thu tiền và đối soát

## Mục đích

Sai sót sẽ xảy ra: đọc nhầm chỉ số, ghi thu nhầm hóa đơn, nhập nhầm khoản chi. Nghiệp vụ này quy định cách sửa mà **không sửa, không xóa** một dòng tiền nào đã ghi. Sổ cái chỉ thêm; mọi sửa sai là một dòng mới đảo dòng cũ, để lịch sử luôn giải thích được.

## Ai tham gia

- Người vận hành (nhân viên hoặc quản trị): sửa chỉ số, khoản phát sinh, bấm tính lại bản tính **chưa** phát hành.
- Quản trị: người duy nhất được tính lại bản tính **đã** phát hành và quyết toán đã chốt (Q-39), và người duy nhất được ghi đảo sổ (6.6).
- Cho thuê: tính lại và phát sự kiện với số lần tính mới; tự tính lại bản tính chưa phát hành khi dữ liệu của hợp đồng đổi (Q-30).
- Tài chính: thay hóa đơn nháp, ghi đảo hóa đơn, ghi đảo thanh toán và chi phí.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: phát hiện một số liệu sai đã đi vào hóa đơn hoặc sổ.
- Xong: có đúng một hóa đơn còn hiệu lực cho hợp đồng và kỳ đó, số trên sổ cái đúng, và mỗi dòng sai có một dòng đảo trỏ về nó.

## Các bước

### A. Tính lại trước khi phát hành (8.2)

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| A1 | Người vận hành | Sửa chỉ số hoặc khoản phát sinh của **một** hợp đồng, bấm tính lại. Không mở lại cả kỳ | Cho thuê: lần đọc đã sửa, số lần tính + 1 | "Khoản phải thu đã tính", khóa (mã bản tính, số lần tính mới) |
| A1b | Cho thuê (tự động) | Khi một thao tác đổi dữ liệu của hợp đồng (giai đoạn giá, ghi đè phí, lịch, số người, gia hạn, rút ngắn), tự tính lại mọi bản tính chưa phát hành của hợp đồng đó, trong cùng giao dịch (Q-30). Sửa chỉ số, khoản phát sinh của kỳ đã chốt, hay lần đọc nhận phòng: tự tính lại bản tính chứa kỳ đó (bản tính kỳ đầu tiên từ kỳ đó trở đi). Bản tính nào ra kết quả giống hệt thì không đổi, không có sự kiện | Cho thuê: số lần tính + 1 cho từng bản tính thật sự đổi | "Khoản phải thu đã tính" với số lần tính mới |
| A2 | Tài chính | Thay hóa đơn nháp cũ bằng bản mới. Không có bút toán nào vì nháp chưa ghi sổ. Bản tính mang cờ "hủy" (trở thành rỗng, ví dụ hợp đồng được rút ngắn): bỏ nháp | Tài chính: hóa đơn nháp mới; bản cũ bị thay | "Hóa đơn nháp đã tạo" |

### B. Tính lại sau khi phát hành (8.2)

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| B1 | Quản trị | Cùng thao tác: sửa rồi bấm tính lại, bắt buộc nhập lý do. Nhân viên bị từ chối; Cho thuê biết bản tính đã phát hành nhờ nghe sự kiện hóa đơn của Tài chính (Q-30, Q-35, Q-39) | Cho thuê: số lần tính + 1, lý do | "Khoản phải thu đã tính" (kèm lý do) |
| B2 | Tài chính | Trong một giao dịch: ghi đảo hóa đơn đã phát hành; chuyển tiền đã thu của hóa đơn cũ thành số dư trả thừa của hợp đồng; tạo hóa đơn nháp mới. Bản tính mang cờ "hủy": chỉ ghi đảo, không tạo nháp mới | Hóa đơn cũ "đã ghi đảo"; bút toán đảo; số dư trả thừa; hóa đơn nháp mới | "Hóa đơn nháp đã tạo" |
| B3 | Người vận hành | Xem lại và phát hành hóa đơn mới. Hạn đóng là ngày muộn hơn giữa hạn theo lịch và ngày phát hành lại cộng 3 ngày (Q-07) | Hóa đơn mới "đã phát hành"; bút toán; số dư trả thừa tự trừ vào | "Hóa đơn đã phát hành"; "đã thu đủ" nếu số dư đủ |

Cơ chế A và B dùng chung cho cả ba loại bản tính: hóa đơn kỳ, hóa đơn đầu và quyết toán (Q-06). Hóa đơn đầu và hóa đơn cuối được phát hành ngay, nên tính lại chúng luôn đi theo B.

### C. Hủy một lần ghi nhận thu tiền

Bản thiết kế không có luồng riêng; quy tắc suy ra từ mục 5 ("sai thì ghi dòng đảo") và 6.6.

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| C1 | Quản trị | Chọn thanh toán sai (ghi tay nhầm, gán tay nhầm), nhập lý do, ghi đảo | Thanh toán "đã ghi đảo"; bút toán đảo đúng số tiền, đổi chỗ Nợ và Có; hóa đơn quay về trạng thái trước đó | Xem điểm còn mở 3 |
| C2 | Tài chính | Nếu thanh toán đến từ một dòng sao kê: dòng đó quay lại hàng "cần đối soát" | Giao dịch ngân hàng: cần đối soát | "Tiền về chưa khớp được" |
| C3 | Người vận hành | Ghi nhận lại cho đúng ([04](04-thu-tien-va-doi-soat.md)) | Thanh toán mới, bút toán mới | Tùy |

### D. Ghi đảo một khoản chi

Quản trị ghi đảo khoản chi (bút toán Nợ tiền mặt hoặc ngân hàng / Có chi phí), rồi ghi khoản đúng. Xem [09](09-chi-phi.md).

## Sơ đồ trạng thái

```
hóa đơn nháp ──tính lại──> bị thay (không dấu vết trên sổ)
hóa đơn đã phát hành / thu một phần / quá hạn / đã thu đủ ──tính lại──> đã ghi đảo
                                                                 └─ sinh ra: hóa đơn nháp mới (cùng bản tính, số lần tính lớn hơn)
thanh toán: đã ghi ──ghi đảo──> đã ghi đảo
bút toán: không có trạng thái; bút toán đảo trỏ về bút toán gốc
```

Hóa đơn "đã ghi đảo" là trạng thái cuối. Nó không xóa, vẫn xem được, không còn tính vào công nợ.

## Quy tắc phải giữ

- Một dòng tiền đã ghi không bao giờ bị sửa hoặc xóa; sai thì ghi dòng đảo (mục 5) (không nhãn).
- Sổ cái ghi kép, chỉ thêm (7.4) (không nhãn).
- Hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (7.4) (không nhãn).
- Hóa đơn đã phát hành chỉ hủy được bằng ghi đảo, không xóa (7.4) (không nhãn).
- Trước phát hành: sửa một hợp đồng rồi tính lại; số lần tính tăng một; Tài chính thay nháp cũ bằng bản mới; không mở lại cả kỳ (8.2) (đề xuất).
- Sau phát hành: cùng thao tác tính lại; Tài chính ghi đảo hóa đơn đã phát hành và tạo nháp mới; tiền đã thu chuyển thành số dư trả thừa và tự trừ vào hóa đơn mới (8.2) (đề xuất).
- Tính lại bản tính chưa phát hành: nhân viên làm được. Tính lại bản tính đã phát hành và quyết toán đã chốt: chỉ quản trị (6.6, 8.2; Q-39; chủ dự án duyệt 29/11), bắt buộc lý do (Q-30; quyết định 29/11).
- Khi một thao tác đổi dữ liệu của hợp đồng, Cho thuê tự tính lại mọi bản tính chưa phát hành của hợp đồng đó trong cùng giao dịch (8.2; Q-30; quyết định 29/11). Tính lại lỗi thì cả thao tác bị hủy. Kết quả giống hệt bản đang có thì không tăng số lần tính, không phát sự kiện (kế hoạch 2c, việc 10).
- Bản tính đã phát hành không bao giờ bị tự tính lại; nếu thay đổi làm nó khác đi thì Cho thuê đánh dấu nó "cần tính lại" và trả nó trong kết quả của thao tác, để quản trị tính lại kèm lý do (kế hoạch 2c, việc 10; suy từ Q-30).
- Sửa chỉ số, xác nhận chỉ số bất thường, thêm, sửa, xóa khoản phát sinh của kỳ đã chốt, và lần đọc nhận phòng: nhân viên làm được khi bản tính chứa kỳ đó chưa phát hành; đã phát hành thì chỉ quản trị (kế hoạch 2c, việc 10; suy từ Q-30, Q-39). Khoản phát sinh nhập sau khi kỳ đã chốt mặc định vào kỳ đang mở; muốn đưa vào kỳ đã chốt thì chọn kỳ đó và bản tính kỳ đó được tính lại (Q-21); hợp đồng không có bản tính ở kỳ đó (kỳ bị bỏ vì rỗng) thì không thêm được vào kỳ đó.
- Tính lại bản tính kỳ giữ đúng khoảng ngày tiền thuê đã lưu (Q-12, Q-30), rồi nối thêm các tháng tiền thuê mới thu được tính từ ngày cuối cùng đã tính tiền thuê của hợp đồng (T) + 1, có kỳ được gán không sau kỳ của bản tính đó (Q-25: gia hạn trước khi phát hành thì nháp kỳ 12 tự tính lại có tháng 1; phán quyết R6 của nhóm xây, đợt sửa sau rà soát toàn nhánh kế hoạch 2c). Vì luôn bắt đầu từ T + 1, tính lại không bao giờ thu trùng một ngày đã có ở bản tính khác. Bản tính đã phát hành mà sẽ được nối thêm thì chỉ bị đánh dấu "cần tính lại"; lần chốt kỳ sau thu các tháng đó, rồi bản đó tính lại ra giống hệt.
- Ngoại lệ của "giữ khoảng ngày": hợp đồng đã báo trả với ngày ra X thì tính lại bản tính **kỳ** cắt dòng tiền thuê về X (dòng nằm hẳn sau X bị bỏ, dòng chứa X cắt đến X và chia theo ngày của tháng tiền thuê theo lịch đã lưu), không nối gì sau X; hóa đơn kỳ của hợp đồng đã báo trả không mang tiền thuê sau ngày ra (Q-23). Hóa đơn đầu không bị cắt (Q-28). Như mọi lần tính lại: bản đã phát hành chỉ bị đánh dấu, quản trị tính lại bằng tay thì cùng phép cắt; hết dòng thì bản tính thành hủy. Hủy báo trả thì các tháng được nối lại từ T + 1 (phán quyết R2 của nhóm xây, kế hoạch 2d việc 2, vòng sửa 1).
- Tính lại không áp quy tắc "đã qua ngày kết thúc trước ngày đọc thì bỏ qua" (Q-25): quy tắc đó chỉ quyết lúc chốt kỳ. Hợp đồng bị rút ngắn về trước ngày đọc của một kỳ đã chốt sớm thì bản tính kỳ đó vẫn giữ điện nước và khoản phát sinh, phí tháng chia ngày đến ngày kết thúc mới (đợt sửa sau rà soát toàn nhánh kế hoạch 2c).
- Sửa chỉ số kỳ N ghi lại ngay lượng dùng đã lưu của lần đọc kỳ N+1 (mốc của nó đổi), kể cả khi bản tính kỳ N+1 đã phát hành; bản tính đó chỉ bị đánh dấu "cần tính lại", hóa đơn đã phát hành giữ số cũ cho tới khi quản trị tính lại (kế hoạch 2c, việc 10).
- Cho thuê biết bản tính nào đã phát hành nhờ nghe sự kiện hóa đơn của Tài chính; trước khi có Tài chính, mọi bản tính được coi là chưa phát hành (Q-35; quyết định 29/11).
- Tại mọi thời điểm, mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2) (đề xuất).
- Mỗi bản tính có một mã cố định cho mỗi bộ (hợp đồng, loại, kỳ), loại là hóa đơn đầu, kỳ hoặc quyết toán. Mỗi khóa (mã bản tính, số lần tính) chỉ được xử lý một lần; hóa đơn đầu và quyết toán tính lại bằng đúng cơ chế của hóa đơn kỳ (8.2 bước 3; Q-06; quyết định 29/11).
- Tính lại giữ nguyên khoảng ngày và lịch đã lưu trong bản tính, không đọc lại lịch hiện tại của hợp đồng; với các khoảng đã lưu chỉ tính lại số tiền (Q-12, Q-30; quyết định 29/11). Tháng tiền thuê mới thu được sau gia hạn thì được nối thêm như mục trên (Q-25).
- Sửa chỉ số kỳ N khi kỳ N+1 đã tính: Cho thuê đánh dấu bản tính kỳ N+1 của phòng đó là "cần tính lại"; người vận hành bấm từng cái theo thứ tự thời gian; không phát sự kiện dây chuyền (Q-30; quyết định 29/11).
- Bản tính trở thành rỗng thì được gửi với cờ "hủy"; Tài chính bỏ nháp hoặc ghi đảo hóa đơn (Q-30; quyết định 29/11).
- Hóa đơn thay thế có hạn đóng không sớm hơn ngày phát hành lại cộng 3 ngày (Q-07; chủ dự án duyệt 29/11).
- Nhân viên không ghi đảo sổ; chỉ quản trị (6.6) (không nhãn; mục có sửa 28/11).
- Mọi nghiệp vụ tiền sinh bút toán trong cùng giao dịch với dữ liệu của nó (7.4) (không nhãn).
- Số dư trả thừa theo hợp đồng, là nợ phải trả, không phải doanh thu (7.4) (đề xuất).
- Một khoản tiền về không bao giờ được ghi nhận hai lần, kể cả sau khi ghi đảo rồi ghi lại (mục 5) (không nhãn).
- Lịch sử từng lần sửa chưa có ở phần 1; riêng tiền thì sổ cái là lịch sử đầy đủ (6.6) (không nhãn).
- Chỉ số mới không nhỏ hơn chỉ số trước vẫn áp dụng khi sửa (7.2) (không nhãn).
- Tính lại và ghi đảo phải đúng với cả hợp đồng trả trước lẫn trả sau, cả hạn đóng cố định lẫn theo ngày bắt đầu hợp đồng: bản tính lại thu đúng tháng tiền thuê và đúng kỳ đọc của hóa đơn gốc, không làm ngày nào bị tính hai lần hoặc bỏ sót. Hóa đơn của hợp đồng có lịch riêng cũng là một hóa đơn kỳ, được tính lại và ghi đảo như mọi hóa đơn kỳ (7.2b, 8.2; cài đặt đã chốt; Q-05).
- Sửa lịch đóng tiền không phải là một thao tác sửa sai: nó không đổi bản tính đã có, kể cả đã phát hành; lịch mới chỉ áp dụng cho bản tính chưa tạo, và phần lệch tự thành một dòng tiền thuê chia theo ngày. Không có thao tác "áp lịch lùi về trước"; hóa đơn đã phát hành theo lịch sai thì tính lại từng cái (7.2b; Q-08; quyết định 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Khoản phải thu đã tính (số lần tính mới; có thể mang cờ "hủy" và lý do) | Cho thuê | Tài chính | Số lần tính nhỏ hơn bản đang giữ thì bỏ; bằng thì không làm gì; lớn hơn thì thay hóa đơn nháp, hoặc ghi đảo hóa đơn đã phát hành rồi tạo nháp mới (Q-37) |
| Hóa đơn nháp đã tạo | Tài chính | Thông báo | Mở việc "hóa đơn chờ phát hành" |
| Hóa đơn đã phát hành | Tài chính | Thông báo, Cho thuê | Thông báo gửi hóa đơn mới cho khách; Cho thuê ghi nhận bản tính đã phát hành để kiểm quyền tính lại (Q-35) |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc cần chú ý |
| Tiền về chưa khớp được | Tài chính | Thông báo | Dòng sao kê quay lại hàng cần đối soát sau khi ghi đảo thanh toán |

Bảng 6.5 không có sự kiện "hóa đơn đã ghi đảo". Xem điểm còn mở 3.

## Ngoại lệ và sửa sai

- **Sự kiện tính lại đến sai thứ tự** (số lần tính 3 đến trước 2): Tài chính giữ bản có số lần tính lớn nhất; bản 2 đến sau bị bỏ qua (6.5, quy tắc thứ tự).
- **Hóa đơn mới nhỏ hơn số đã thu:** phần dư nằm lại ở số dư trả thừa, tự trừ vào hóa đơn kế tiếp, hoặc hoàn cùng cọc khi trả phòng.
- **Hóa đơn mới lớn hơn số đã thu:** sau khi phát hành và trừ số dư, hóa đơn mới ở trạng thái "thu một phần"; hạn đóng là ngày muộn hơn giữa hạn theo lịch và ngày phát hành lại cộng 3 ngày (Q-07).
- **Sửa chỉ số của kỳ cũ khi kỳ sau đã chốt:** chỉ số cuối kỳ cũ là chỉ số đầu kỳ sau, nên cả hai kỳ sai. Cho thuê đánh dấu bản tính kỳ sau của phòng đó là "cần tính lại"; người vận hành bấm tính lại từng cái theo thứ tự thời gian (Q-30).
- **Khách chuyển khoản theo mã của hóa đơn đã ghi đảo:** không tự khớp, vào hàng cần đối soát.
- **Ghi đảo nhầm:** không "đảo của đảo". Ghi lại nghiệp vụ gốc như một nghiệp vụ mới.
- **Sai ở hóa đơn đầu, hóa đơn cuối:** tính lại bản tính tương ứng bằng đúng cơ chế số lần tính của hóa đơn kỳ (Q-06); chỉ quản trị, bắt buộc lý do.
- **Sai ở số dư mở đầu của hợp đồng nhập:** sửa hoặc hủy được khi hợp đồng chưa có bản tính kỳ nào; Tài chính ghi đảo bút toán mở sổ cũ rồi ghi bản mới ([02](02-nhap-hop-dong-dang-chay.md); Q-32).
- **Sai ở phiếu xử lý cọc:** thuộc Tài chính, chưa có đường sửa riêng. Xem điểm còn mở 2.
- **Nhập nhầm lịch đóng tiền, phát hiện sau khi đã phát hành vài hóa đơn:** quản trị sửa lịch; lịch mới áp cho bản tính chưa tạo; hóa đơn cũ theo lịch sai thì tính lại từng cái nếu cần (Q-08).
- **Sai cấu hình phí làm sai nhiều hóa đơn:** sửa cấu hình, rồi tính lại từng hợp đồng; không có tính lại cả kỳ.

## Ví dụ trong dữ liệu mẫu

- Ghi thu tay nhầm: 01/12 15:10 ghi tiền mặt 6.898.000 ₫ cho `HD2611P204` trong khi khách đã chuyển khoản; 01/12 15:25 ghi đảo (Nợ phải thu của khách / Có tiền mặt, 6.898.000 ₫). Cả hai dòng đều nằm lại trên sổ. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 12.
- Nghi trùng, chưa cần ghi đảo: `HD2611P202` ghi tay 03/12, dòng sao kê 6.752.500 ₫ chờ xác nhận là cùng một khoản (mục 6). Xác nhận đúng thì không có bút toán nào thêm.
- Chỉ số bất thường nhưng đúng, không phải tính lại: P.305, 262 kWh (mục 5).
- Dữ liệu mẫu chưa có ca tính lại sau phát hành. Khi dựng dữ liệu thử cần thêm một ca.

## Kiểm thử cần có

- Tính lại trước phát hành: còn đúng một hóa đơn nháp; sổ cái không có dòng nào; bản nháp cũ không phát hành được nữa.
- Tính lại ba lần liên tiếp; ba sự kiện đến theo thứ tự đảo: kết quả cuối là bản số lần tính lớn nhất.
- Phát hành hàng loạt đúng lúc một sự kiện tính lại đến: không có hai hóa đơn còn hiệu lực cho cùng hợp đồng và kỳ (ràng buộc ở cơ sở dữ liệu).
- Tính lại sau phát hành, chưa thu đồng nào: bút toán đảo bằng đúng bút toán phát hành, đổi chỗ Nợ và Có; phải thu của khách về 0 cho hóa đơn cũ.
- Tính lại sau khi thu một phần; sau khi thu đủ: số dư trả thừa bằng đúng số đã thu; tổng tiền mặt và ngân hàng không đổi.
- Hóa đơn mới nhỏ hơn, bằng, lớn hơn số đã thu: trạng thái lần lượt là đã thu đủ còn dư trả thừa, đã thu đủ dư 0, thu một phần.
- Sau mọi ca: tổng Nợ bằng tổng Có trên toàn sổ; số dư phải thu bằng tổng số còn nợ của các hóa đơn còn hiệu lực; số dư tài khoản trả thừa bằng tổng số dư trả thừa các hợp đồng.
- Không có lệnh UPDATE hay DELETE nào chạy được trên bảng bút toán, kể cả từ tài khoản database của dịch vụ (quyền ở mức database).
- Ghi đảo thanh toán: nhân viên bị từ chối (403); quản trị được; đảo hai lần cùng một thanh toán bị từ chối.
- Ghi đảo thanh toán của hóa đơn đã thu đủ và đã quá hạn đóng: hóa đơn quay về quá hạn, việc cần chú ý xuất hiện lại.
- Ghi đảo thanh toán đến từ sao kê: dòng sao kê quay lại "cần đối soát" và nạp lại tệp không tạo dòng thứ hai.
- Tính lại hóa đơn đã bị trừ số dư trả thừa: số dư được trả lại đúng một lần.
- Trang công khai của hóa đơn đã ghi đảo: không còn hiện mã QR.
- Nhân viên bấm tính lại bản tính chưa phát hành: được. Nhân viên bấm tính lại bản tính đã phát hành hoặc quyết toán đã chốt: 403, số lần tính không tăng. Quản trị: được, thiếu lý do thì bị từ chối.
- Tự tính lại: thêm giai đoạn giá, sửa ghi đè phí, sửa người ở cùng, gia hạn khi hợp đồng có bản tính chưa phát hành mà số tiền đổi thì số lần tính tăng một trong cùng giao dịch; số tiền không đổi (ví dụ sửa lịch, vì tính lại dùng lịch đã lưu) thì không tăng, không sự kiện; bản tính đã phát hành không đổi, được đánh dấu "cần tính lại" nếu sẽ khác đi.
- Tính lại hóa đơn đầu và quyết toán: cùng cơ chế số lần tính; Tài chính ghi đảo hóa đơn cũ và tạo bản mới.
- Tính lại sau khi lịch đóng tiền của hợp đồng đã đổi: bản tính lại giữ khoảng ngày, kỳ và hạn đóng đã lưu, không theo lịch mới.
- Sửa chỉ số kỳ N khi kỳ N+1 đã tính: bản tính kỳ N+1 của phòng đó được đánh dấu "cần tính lại"; không có sự kiện nào tự phát cho kỳ N+1 cho đến khi người vận hành bấm.
- Bản tính trở thành rỗng (hợp đồng được rút ngắn): sự kiện mang cờ "hủy"; Tài chính bỏ nháp, hoặc ghi đảo hóa đơn đã phát hành mà không tạo nháp mới.
- Sự kiện có số lần tính bằng bản đang giữ (phát lại toàn bộ): Tài chính không làm gì.
- Hóa đơn thay thế phát hành khi hạn cũ đã qua hoặc còn dưới 3 ngày: hạn mới là ngày phát hành lại cộng 3 ngày; còn từ 3 ngày trở lên: giữ hạn cũ.

## Màn hình liên quan

- [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md) (tính lại), [Đọc đồng hồ](../man-hinh/04-meter.md) (sửa chỉ số)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md) (ghi đảo, lịch sử), [Sổ cái](../man-hinh/29-ledger.md)
- [Thu tiền và đối soát](../man-hinh/10-reconcile.md), [Ghi thu bằng tay](../man-hinh/28-manualpayment.md)
- [Hóa đơn gửi khách](../man-hinh/05-invoice.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

Các điểm 1, 5, 6, 11, 12 và phần của Cho thuê trong điểm 2, 9 đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Các điểm 3, 4, 7, 8, 10 thuộc Tài chính, để kế hoạch 3 chốt. Số thứ tự giữ nguyên để các tham chiếu dạng `12#6` không lệch.

1. **Đã chốt (Q-39, chủ dự án duyệt 29/11; Q-30, Q-35, quyết định 29/11):** nhân viên tính lại được bản tính chưa phát hành; bản tính đã phát hành chỉ quản trị tính lại, bắt buộc lý do. Cho thuê biết trạng thái phát hành nhờ nghe sự kiện hóa đơn của Tài chính.
2. **Phần của Cho thuê đã chốt (Q-06, Q-32; quyết định 29/11):** hóa đơn đầu, hóa đơn kỳ và quyết toán dùng chung một cơ chế, khóa (hợp đồng, loại, kỳ, số lần tính), tức (mã bản tính, số lần tính); số dư mở đầu sửa hoặc hủy được khi hợp đồng chưa có bản tính kỳ nào. **Còn mở, thuộc Tài chính (kế hoạch 3):** sửa phiếu xử lý cọc, và quyết toán có còn tính lại được sau khi cọc đã hoàn không. (đề xuất) Quyết toán chỉ tính lại được khi cọc chưa hoàn.
3. Bảng 6.5 thiếu sự kiện "Hóa đơn đã ghi đảo" và "Thanh toán đã ghi đảo". Không có chúng, Thông báo vẫn nhắc khách trả một hóa đơn đã hủy, và việc quá hạn không đóng hoặc không mở lại. (đề xuất) Thêm cả hai; hoặc gộp thành một sự kiện "Hóa đơn được tạo, sửa" mang toàn bộ trạng thái và số phiên bản, đúng kiểu 6.5 khuyên.
4. Hóa đơn thay thế dùng mã chuyển khoản và đường link mới hay giữ của hóa đơn cũ? Khách có thể đã lưu mã QR cũ. (đề xuất) Mã mới (thêm hậu tố số lần tính, vẫn trong 19 ký tự); đường link cũ chuyển hướng sang hóa đơn thay thế và nói rõ hóa đơn cũ đã hủy.
5. **Đã chốt (Q-07; chủ dự án duyệt 29/11):** hạn đóng của hóa đơn thay thế là ngày muộn hơn giữa hạn theo lịch và ngày phát hành lại cộng 3 ngày. Lịch nhắc tính theo hạn đã ghi trên hóa đơn.
6. **Đã chốt (Q-30; quyết định 29/11):** sửa chỉ số kỳ N khi kỳ N+1 đã tính: Cho thuê đánh dấu bản tính kỳ N+1 của phòng đó là "cần tính lại"; người vận hành bấm từng cái theo thứ tự thời gian; không phát sự kiện dây chuyền.
7. Cách ghi bút toán khi ghi đảo hóa đơn đã thu tiền. 8.2 chỉ nói "tiền đã thu chuyển thành số dư trả thừa". (đề xuất) Hai bút toán: đảo toàn bộ bút toán phát hành (Nợ doanh thu / Có phải thu), rồi chuyển phần đã thu (Nợ phải thu / Có tiền khách trả thừa). Thanh toán gốc giữ nguyên, không ghi đảo.
8. Ghi đảo có giới hạn thời gian hay khóa sổ theo tháng không? Phần 3 sẽ lập bảng kê cho chủ nhà từ sổ cái; ghi đảo vào tháng đã lập bảng kê sẽ làm bảng kê cũ sai. (đề xuất) Bút toán đảo luôn ghi vào ngày hôm nay, không ghi lùi; khóa sổ để phần 3 thiết kế.
9. **Phần của Cho thuê đã chốt (Q-30; quyết định 29/11):** tính lại bản tính đã phát hành bắt buộc nhập lý do; lý do đi theo sự kiện "khoản phải thu đã tính". **Còn mở, thuộc Tài chính (kế hoạch 3):** lý do khi ghi đảo thanh toán, khoản chi, và nơi hiển thị. (đề xuất) Bắt buộc, lưu trên bút toán đảo, hiện ở màn Sổ cái.
10. Số hóa đơn (số chính thức, 7.4) của bản thay thế là số mới hay giữ số cũ? Liên quan nghĩa vụ hóa đơn điện tử chưa xác minh (mục 10). (đề xuất) Số mới, có trường trỏ về hóa đơn bị thay.
11. **Đã chốt (Q-30, Q-08; quyết định 29/11):** tính lại dùng lịch và khoảng ngày đã lưu trong bản tính, không đọc lại lịch hiện tại của hợp đồng.
12. **Đã chốt (Q-08, Q-30; quyết định 29/11):** không có thao tác "áp lịch lùi về trước". Quản trị sửa lịch; lịch mới áp cho bản tính chưa tạo, phần lệch tự thành một dòng tiền thuê chia theo ngày ở hóa đơn kế tiếp; hóa đơn đã phát hành theo lịch sai thì tính lại từng cái.
