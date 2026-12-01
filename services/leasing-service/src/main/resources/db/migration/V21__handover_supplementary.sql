-- Biên bản nhận phòng "bổ sung" của hợp đồng nhập (kế hoạch 2e, việc 3; Q-33): lập sau khi nhập, ghi ngày lập thật và
-- ghi chú, để có bản so khi trả phòng. Không mang chỉ số đồng hồ (chỉ số mở đầu là mốc tính tiền). Chỉ biên bản chính
-- nhận phòng mới là bổ sung; ghi chú bắt buộc. Các ràng buộc lặp lại quy tắc của dịch vụ làm chỗ dựa cuối.
alter table handover add column supplementary boolean not null default false;

alter table handover add constraint handover_supplementary_ck check (
    not supplementary or (kind = 'CHECK_IN' and parent_id is null));

alter table handover add constraint handover_supplementary_note_ck check (
    not supplementary or (notes is not null and btrim(notes) <> ''));
