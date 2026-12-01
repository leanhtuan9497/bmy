-- Mẫu hợp đồng của cơ sở (kế hoạch 2e, việc 6; Q-49): loại tệp contract-template, chủ là cơ sở (PROPERTY). Nhãn của
-- tệp mẫu là tên tệp gốc (1 đến 200 ký tự). Nới các ràng buộc có tên của V16 bằng cách bỏ rồi thêm lại.
alter table stored_file drop constraint stored_file_kind_check;
alter table stored_file add constraint stored_file_kind_check
    check (kind in ('id-photo', 'contract-file', 'meter-photo', 'handover-photo', 'handover-signature',
                    'contract-template'));
alter table stored_file drop constraint stored_file_owner_type_check;
alter table stored_file add constraint stored_file_owner_type_check
    check (owner_type in ('TENANT', 'CONTRACT', 'METER_READING', 'HANDOVER', 'PROPERTY'));
alter table stored_file drop constraint stored_file_label_check;
alter table stored_file add constraint stored_file_label_check
    check (case kind
        when 'contract-file' then label is null or label in ('SIGNED_CONTRACT', 'APPENDIX', 'OTHER')
        when 'handover-photo' then label is not null and char_length(btrim(label)) between 1 and 100
        when 'contract-template' then label is not null and char_length(btrim(label)) between 1 and 200
        else true end);

-- Mẫu hợp đồng chỉ thuộc cơ sở, và cơ sở chỉ giữ mẫu hợp đồng.
alter table stored_file add constraint stored_file_template_owner_ck
    check ((kind = 'contract-template') = (owner_type = 'PROPERTY'));

-- Mỗi cơ sở tối đa một mẫu đã gắn. Mã giữ điều này bằng khóa cơ sở (FileService.complete); chỉ mục là lưới an toàn.
create unique index stored_file_contract_template_uq on stored_file (owner_id)
    where kind = 'contract-template' and status = 'ATTACHED';
