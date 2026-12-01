package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;
import vn.bmy.leasing.service.ContractTemplateFields.Data;
import vn.bmy.leasing.service.ContractTemplateFields.Field;
import vn.bmy.leasing.service.ContractTemplateFields.OccupantLine;

/** Danh sách trường và bản đồ giá trị của mẫu hợp đồng (kế hoạch 2e, việc 6): Java thuần. */
class ContractTemplateFieldsTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    static Data empty() {
        return new Data(null, null, null, null, null, null, null, null, null, null, null, List.of(),
                LocalDate.of(2026, 6, 1), null, 6_000_000, 6_000_000, PaymentSchedule.DEFAULT, List.of(), TODAY);
    }

    @Test void valuesHaveExactlyTheListedFieldsAndNeverNull() {
        List<String> names = ContractTemplateFields.fields().stream().map(Field::name).toList();
        assertThat(names).doesNotHaveDuplicates().hasSize(23);
        Map<String, String> values = ContractTemplateFields.values(empty());
        assertThat(values.keySet()).containsExactlyElementsOf(names);
        assertThat(values.values()).doesNotContainNull();
        assertThat(values).containsEntry("ten_khach", "").containsEntry("ngay_sinh", "")
                .containsEntry("dia_chi_co_so", "").containsEntry("nguoi_o_cung", "")
                .containsEntry("so_nguoi_o", "1").containsEntry("ngay_ket_thuc", "không thời hạn")
                .containsEntry("cac_khoan_phi", "").containsEntry("ngay_lap", "01/12/2026")
                .containsEntry("ngay_lap_chu", "ngày 01 tháng 12 năm 2026");
        assertThat(ContractTemplateFields.fields()).allSatisfy(f -> {
            assertThat(f.description()).isNotBlank();
            assertThat(f.example()).isNotNull();
        });
    }

    @Test void moneyAndWords() {
        assertThat(ContractTemplateFields.money(6_000_000)).isEqualTo("6.000.000");
        assertThat(ContractTemplateFields.money(0)).isEqualTo("0");
        assertThat(ContractTemplateFields.money(999)).isEqualTo("999");
        assertThat(ContractTemplateFields.money(11_967_742)).isEqualTo("11.967.742");
        assertThat(ContractTemplateFields.money(45_000_000_000L)).isEqualTo("45.000.000.000");
        Data d = new Data("Chủ", "Cơ sở", "Địa chỉ", "P.401", "Phòng 401", "Mai Khánh Linh", "012", LocalDate.of(1995,
                2, 3), "Việt Nam", "0903", "a@b.vn", List.of(new OccupantLine("Mai Văn An", null, "Anh"),
                new OccupantLine("Mai Thị Bé", "0789", null)), LocalDate.of(2026, 12, 10), LocalDate.of(2027, 12, 9),
                7_000_000, 11_967_742, PaymentSchedule.DEFAULT, List.of("Điện: theo bảng giá bậc thang của cơ sở",
                        "Phí dịch vụ: 300.000 đồng/tháng"), TODAY);
        Map<String, String> v = ContractTemplateFields.values(d);
        assertThat(v).containsEntry("tien_thue", "7.000.000").containsEntry("tien_thue_bang_chu", "Bảy triệu đồng")
                .containsEntry("tien_coc", "11.967.742")
                .containsEntry("tien_coc_bang_chu",
                        "Mười một triệu chín trăm sáu mươi bảy nghìn bảy trăm bốn mươi hai đồng")
                .containsEntry("so_nguoi_o", "3").containsEntry("nguoi_o_cung", "Mai Văn An, Anh\nMai Thị Bé, 0789")
                .containsEntry("ngay_sinh", "03/02/1995").containsEntry("ngay_bat_dau", "10/12/2026")
                .containsEntry("ngay_ket_thuc", "09/12/2027")
                .containsEntry("cac_khoan_phi", "Điện: theo bảng giá bậc thang của cơ sở\nPhí dịch vụ: 300.000 đồng/tháng");
    }

    @Test void scheduleSentences() {
        assertThat(ContractTemplateFields.scheduleSentence(PaymentSchedule.DEFAULT, LocalDate.of(2026, 6, 1)))
                .isEqualTo("Trả trước, hạn đóng ngày 5 hằng tháng");
        assertThat(ContractTemplateFields.scheduleSentence(
                new PaymentSchedule(ScheduleKind.FIXED_DAY, 10, RentTiming.POSTPAID, 1), LocalDate.of(2026, 6, 1)))
                .isEqualTo("Trả sau, hạn đóng ngày 10 tháng kế tiếp");
        assertThat(ContractTemplateFields.scheduleSentence(
                new PaymentSchedule(ScheduleKind.FIXED_DAY, 0, RentTiming.PREPAID, 20), LocalDate.of(2026, 6, 1)))
                .isEqualTo("Trả trước, hạn đóng vào ngày cuối mỗi tháng");
        assertThat(ContractTemplateFields.scheduleSentence(
                new PaymentSchedule(ScheduleKind.FIXED_DAY, 0, RentTiming.POSTPAID, 20), LocalDate.of(2026, 6, 1)))
                .isEqualTo("Trả sau, hạn đóng vào ngày cuối của tháng kế tiếp");
        assertThat(ContractTemplateFields.scheduleSentence(
                new PaymentSchedule(ScheduleKind.START_DAY, null, RentTiming.PREPAID, 7), LocalDate.of(2026, 11, 16)))
                .isEqualTo("Trả trước, hạn đóng ngày 16 hằng tháng (tháng thuê tính từ ngày bắt đầu hợp đồng)");
        assertThat(ContractTemplateFields.scheduleSentence(
                new PaymentSchedule(ScheduleKind.START_DAY, null, RentTiming.POSTPAID, 19), LocalDate.of(2027, 1, 31)))
                .isEqualTo("Trả sau, hạn đóng ngày 31 hằng tháng, khi hết mỗi tháng thuê (tháng thuê tính từ ngày bắt "
                        + "đầu hợp đồng; tháng không có ngày 31 thì đóng ngày cuối tháng)");
    }

    @Test void controlCharactersAndIllegalXmlAreStripped() {
        assertThat(ContractTemplateFields.sanitize("A\u0000B\u0001C\u000BD\u001FE\tF\nG\rH￾I￿J"))
                .isEqualTo("ABCDE\tF\nGHIJ");
        assertThat(ContractTemplateFields.sanitize("x\uD800y\uDC00z😀")).isEqualTo("xyz😀");
        assertThat(ContractTemplateFields.sanitize("Phạm Quốc Bảo & <con>")).isEqualTo("Phạm Quốc Bảo & <con>");
        Data d = new Data("Chủ\u0007", null, null, null, null, "Bảo\u0000", null, null, null, null, null, List.of(),
                LocalDate.of(2026, 6, 1), null, 1, 1, PaymentSchedule.DEFAULT, List.of("Phí\u0003"), TODAY);
        Map<String, String> v = ContractTemplateFields.values(d);
        assertThat(v).containsEntry("ten_chu_nha", "Chủ").containsEntry("ten_khach", "Bảo")
                .containsEntry("cac_khoan_phi", "Phí");
    }
}
