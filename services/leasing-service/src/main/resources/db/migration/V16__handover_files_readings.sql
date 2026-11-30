-- Ảnh theo khu vực, chữ ký và chỉ số đồng hồ của biên bản bàn giao (kế hoạch 2d, việc 4; Q-18, Q-48, Q-53, Q-55).

-- Tệp: chủ thể HANDOVER; loại handover-photo (nhãn là khu vực, 1 đến 100 ký tự) và handover-signature. Nới các ràng
-- buộc có tên (V8). Ràng buộc nhãn của V3 (mặc định đặt tên stored_file_label_check) chỉ nói về tệp hợp đồng.
alter table stored_file drop constraint stored_file_kind_check;
alter table stored_file add constraint stored_file_kind_check
    check (kind in ('id-photo', 'contract-file', 'meter-photo', 'handover-photo', 'handover-signature'));
alter table stored_file drop constraint stored_file_owner_type_check;
alter table stored_file add constraint stored_file_owner_type_check
    check (owner_type in ('TENANT', 'CONTRACT', 'METER_READING', 'HANDOVER'));
alter table stored_file drop constraint stored_file_label_check;
alter table stored_file add constraint stored_file_label_check
    check (case kind
        when 'contract-file' then label is null or label in ('SIGNED_CONTRACT', 'APPENDIX', 'OTHER')
        when 'handover-photo' then label is not null and char_length(btrim(label)) between 1 and 100
        else true end);

-- Lần lấy chỉ số lúc trả phòng: MOVE_OUT, một lần mỗi (đồng hồ, hợp đồng); thuộc một biên bản. Lượng dùng của đoạn cuối
-- do quyết toán tính nên usage để trống. Lần đọc nhận phòng cũng ghi lại biên bản đã nhập nó.
alter table meter_reading add column handover_id uuid references handover (id);

alter table meter_reading drop constraint meter_reading_kind_ck;
alter table meter_reading add constraint meter_reading_kind_ck check (
    (kind = 'MOVE_IN' and contract_id is not null and period_id is null and usage is null and not replaced)
    or (kind = 'MOVE_OUT' and contract_id is not null and period_id is null and usage is null)
    or (kind = 'PERIOD' and period_id is not null));
alter table meter_reading add constraint meter_reading_handover_ck check (
    handover_id is null or kind in ('MOVE_IN', 'MOVE_OUT'));

create unique index meter_reading_move_out_uq on meter_reading (meter_id, contract_id) where kind = 'MOVE_OUT';
create index meter_reading_move_out_contract_idx on meter_reading (contract_id) where kind = 'MOVE_OUT';
create index meter_reading_handover_idx on meter_reading (handover_id) where handover_id is not null;

-- Số lần thay bộ chỉ số của biên bản: đổi theo để mọi lần ghi chỉ số đều tăng phiên bản biên bản đúng một lần (như
-- items_revision với hạng mục; chỉ số nằm ở bảng khác nên không tự làm @Version nhảy).
alter table handover add column readings_revision int not null default 0;
