package vn.bmy.leasing.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static vn.bmy.leasing.service.DocxTemplateTest.body;
import static vn.bmy.leasing.service.DocxTemplateTest.docx;
import static vn.bmy.leasing.service.DocxTemplateTest.p;
import static vn.bmy.leasing.service.DocxTemplateTest.part;
import static vn.bmy.leasing.service.DocxTemplateTest.r;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import vn.bmy.leasing.exception.DocxTemplateException;

/**
 * Chương trình chạy trong một JVM con với heap nhỏ ({@link DocxTemplateTest#acceptedWorstCasesFitInASmallHeap}): soát
 * rồi điền từng ca xấu nhất được nhận, và soát các ca phải bị từ chối, lần lượt, mỗi ca dựng đầu vào mới (ca trước đã
 * thành rác). Sai kết quả: ném {@link AssertionError} (mã thoát khác 0); hết bộ nhớ cũng vậy. Xong hết: in
 * {@link #DONE}. Tên ca không dấu để đầu ra đọc được dù bảng mã của JVM con là gì.
 */
final class DocxTemplateHeapProbe {

    static final String DONE = "HEAP-PROBE-DONE";

    private record Case(String name, Supplier<byte[]> docx, Map<String, String> values, String expected) {
    }

    private DocxTemplateHeapProbe() {
    }

    public static void main(String[] args) {
        System.out.printf("heap probe: max heap %d MB%n", Runtime.getRuntime().maxMemory() / (1024 * 1024));
        for (Case c : accepted()) {
            byte[] docx = c.docx().get();
            long started = System.nanoTime();
            DocxTemplate.inspect(docx);
            byte[] out = DocxTemplate.fill(docx, c.values());
            String xml = new String(part(out, "word/document.xml"), UTF_8);
            if (!xml.contains(c.expected()) || xml.contains("{{")) {
                throw new AssertionError(c.name() + ": tệp ra không như mong đợi");
            }
            System.out.printf("accepted %s: input %d KB, output %d KB, %d ms%n", c.name(), docx.length / 1024,
                    out.length / 1024, (System.nanoTime() - started) / 1_000_000);
        }
        for (Case c : rejected()) {
            byte[] docx = c.docx().get();
            long started = System.nanoTime();
            try {
                DocxTemplate.inspect(docx);
                throw new AssertionError(c.name() + ": phải bị từ chối");
            } catch (DocxTemplateException e) {
                if (e.reason() != DocxTemplateException.Reason.TOO_LARGE || !e.detail().equals(c.expected())) {
                    throw new AssertionError(c.name() + ": từ chối sai lý do " + e.reason() + " " + e.detail(), e);
                }
            }
            System.out.printf("rejected %s: input %d KB, %d ms%n", c.name(), docx.length / 1024,
                    (System.nanoTime() - started) / 1_000_000);
        }
        System.out.println(DONE);
    }

    /** Năm dòng, mỗi dòng 174 ký tự: 5 × 174 + 4 + 4 × 31 = 998 đơn vị (xuống dòng tính 32). */
    static String fiveLongLines() {
        String line = "Phí dịch vụ tầng trệt và hành lang chung, vệ sinh, bảo vệ, thang máy: 300.000 đồng/tháng ".repeat(3)
                .substring(0, 174);
        return String.join("\n", line, line, line, line, line);
    }

    static List<Case> accepted() {
        return List.of(
                // 90.000 đoạn ngắn, vài chỗ điền: sát 100.000 phần tử
                new Case("90000-short-paragraphs", () -> {
                    var content = new StringBuilder();
                    for (int i = 0; i < 90_000; i++) {
                        content.append(i % 30_000 == 0 ? p(r("Dieu {{a}}")) : "<w:p/>");
                    }
                    return docx(body(content.toString()));
                }, Map.of("a", "Ánh"), "Dieu Ánh"),
                // 33.300 đoạn, đoạn nào cũng có "{" (đoạn nào cũng được dựng), 1.990 chỗ điền: sát 100.000 phần tử
                new Case("33300-dense-paragraphs", () -> {
                    var content = new StringBuilder();
                    for (int i = 0; i < 33_300; i++) {
                        content.append("<w:p><w:r><w:t xml:space=\"preserve\">Dieu ").append(i)
                                .append(i < 1_990 ? ": {{a}} " : ": x { y ").append("</w:t></w:r></w:p>");
                    }
                    return docx(body(content.toString()));
                }, Map.of("a", "Ánh"), "Dieu 1989: Ánh "),
                // 2.000 chỗ điền trong một w:t, giá trị năm dòng dài: sát giới hạn chữ điền vào
                new Case("2000-placeholders-long-value", () -> docx(body(p(r("{{a}}".repeat(2_000))))),
                        Map.of("a", fiveLongLines()), "300.000 đồng/tháng"),
                // 2.000 chỗ điền, giá trị gần như toàn xuống dòng: 62.000 w:br mới
                new Case("2000-placeholders-line-breaks", () -> docx(body(p(r("{{a}}".repeat(2_000))))),
                        Map.of("a", "\n".repeat(31) + "x".repeat(8)), "xxxxxxxx"),
                // gần 5 MB chữ trong 2.000 đoạn, mỗi đoạn một chỗ điền, giá trị 1.000 ký tự
                new Case("5mb-text-2000-placeholders", () -> {
                    String filler = "x { y ".repeat(400);
                    var content = new StringBuilder();
                    for (int i = 0; i < 2_000; i++) {
                        content.append(p(r(filler + "{{a}}")));
                    }
                    return docx(body(content.toString()));
                }, Map.of("a", "z".repeat(1_000)), "zzzz"));
    }

    static List<Case> rejected() {
        return List.of(
                // mẫu của người rà soát: 290.000 lần {{cac_khoan_phi}} trong một w:t (4,93 MB chữ)
                new Case("290000-copies-in-one-text", () -> docx(body(p(r("{{cac_khoan_phi}}".repeat(290_000))))),
                        Map.of(), String.valueOf(DocxTemplate.MAX_PLACEHOLDERS)),
                // 700.000 chỗ sai dạng trong một w:t
                new Case("700000-malformed", () -> docx(body(p(r("{{ x }}".repeat(700_000))))),
                        Map.of(), String.valueOf(DocxTemplate.MAX_PLACEHOLDERS)));
    }
}
