package vn.bmy.leasing.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.DocxTemplateException.Reason;

/**
 * Mẫu thử dựng bằng mã (không có tệp nhị phân trong kho). Tệp ra được kiểm về cấu trúc: đọc lại zip theo tiêu đề cục
 * bộ và theo thư mục trung tâm, phân tích lại mọi phần XML, duyệt tiêu đề cục bộ; không mở bằng Word.
 */
class DocxTemplateTest {

    static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\r\n";
    static final String NS = "xmlns:w=\"" + W + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
            + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
            + " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\" mc:Ignorable=\"w14\"";
    static final String MAIN_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";
    static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
    static final byte[] IMAGE = randomBytes(5_000, 42);

    // ---------- điền ----------

    @Test
    void fillsSimplePlaceholder() {
        byte[] docx = docx(body(p(r("Bên thuê: {{ten_khach}}."))));

        byte[] out = DocxTemplate.fill(docx, Map.of("ten_khach", "Nguyễn Văn An"));

        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("Bên thuê: Nguyễn Văn An.");
        assertValidDocx(out);
    }

    @Test
    void placeholderSplitAcrossRunsIsFilled() {
        // Word tách chỗ điền thành nhiều đoạn chữ khác định dạng, chen dấu lỗi chính tả và dấu trang
        String para = "<w:p><w:pPr><w:jc w:val=\"both\"/></w:pPr>"
                + "<w:r><w:rPr><w:b/></w:rPr><w:t xml:space=\"preserve\">Ông/bà {{ten_</w:t></w:r>"
                + "<w:proofErr w:type=\"spellStart\"/><w:bookmarkStart w:id=\"0\" w:name=\"_GoBack\"/>"
                + "<w:r><w:rPr><w:i/></w:rPr><w:t>kh</w:t></w:r>"
                + "<w:bookmarkEnd w:id=\"0\"/><w:proofErr w:type=\"spellEnd\"/>"
                + "<w:r><w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">ach}} ký tên</w:t></w:r></w:p>";
        byte[] docx = docx(body(para));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("ten_khach");
        assertThat(DocxTemplate.inspect(docx).unfillable()).isEmpty();
        byte[] out = DocxTemplate.fill(docx, Map.of("ten_khach", "Trần Thị Bình"));

        Document doc = parse(part(out, "word/document.xml"));
        assertThat(paragraphs(doc)).containsExactly("Ông/bà Trần Thị Bình ký tên");
        List<Element> runs = elements(doc, "r");
        assertThat(runs).hasSize(3);
        // giá trị nằm ở đoạn chữ chứa "{{", giữ định dạng đậm của đoạn đó
        assertThat(text(runs.get(0))).isEqualTo("Ông/bà Trần Thị Bình");
        assertThat(elements(runs.get(0), "b")).hasSize(1);
        assertThat(text(runs.get(1))).isEmpty();
        assertThat(text(runs.get(2))).isEqualTo(" ký tên");
        assertThat(elements(runs.get(2), "i")).hasSize(1);
        // dấu trang, dấu lỗi chính tả và định dạng đoạn còn nguyên
        assertThat(elements(doc, "bookmarkStart")).hasSize(1);
        assertThat(elements(doc, "proofErr")).hasSize(2);
        assertThat(elements(doc, "jc")).hasSize(1);
        for (Element t : elements(doc, "t")) {
            assertThat(t.getAttributeNS(XMLConstants.XML_NS_URI, "space")).isEqualTo("preserve");
        }
        assertValidDocx(out);
    }

    @Test
    void bracesSplitOneCharacterPerRun() {
        byte[] docx = docx(body(p(r("X ") + r("{") + r("{") + r("a") + r("}") + r("}") + r(" Y"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a");
        byte[] out = DocxTemplate.fill(docx, Map.of("a", "Ánh"));

        Document doc = parse(part(out, "word/document.xml"));
        assertThat(paragraphs(doc)).containsExactly("X Ánh Y");
        assertThat(text(elements(doc, "r").get(1))).isEqualTo("Ánh");
    }

    @Test
    void twoPlaceholdersInOneParagraph() {
        String para = "<w:p>" + r("{{a}} và {{b}}, lại {{a}}; x{{a}}y{{b") + r("}}z{{c}}") + "</w:p>";
        byte[] docx = docx(body(para));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a", "b", "c");
        byte[] out = DocxTemplate.fill(docx, Map.of("a", "Một", "b", "Hai", "c", "Ba"));

        Document doc = parse(part(out, "word/document.xml"));
        assertThat(paragraphs(doc)).containsExactly("Một và Hai, lại Một; xMộtyHaizBa");
        List<Element> runs = elements(doc, "r");
        assertThat(text(runs.get(0))).isEqualTo("Một và Hai, lại Một; xMộtyHai");
        assertThat(text(runs.get(1))).isEqualTo("zBa");
    }

    @Test
    void valuesAreInsertedLiterallyAndEmptyValueRemovesPlaceholder() {
        byte[] docx = docx(body(p(r("[{{a}}]")) + p(r("[{{b}}]"))));

        byte[] out = DocxTemplate.fill(docx, Map.of("a", "{{b}} $1 \\ \\1 $", "b", ""));

        // giá trị chèn vào không được tìm chỗ điền lần nữa; $ và \ không phải cú pháp thay thế
        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("[{{b}} $1 \\ \\1 $]", "[]");
        assertValidDocx(out);
    }

    @Test
    void placeholdersInsideTransparentWrappersAreFilled() {
        String hyperlink = "<w:p><w:hyperlink r:id=\"rId9\">" + r("{{a}}") + "</w:hyperlink></w:p>";
        String sdt = "<w:p><w:sdt><w:sdtPr><w:alias w:val=\"x\"/></w:sdtPr><w:sdtContent>" + r("{{b}}")
                + "</w:sdtContent></w:sdt></w:p>";
        String ins = "<w:p><w:ins w:id=\"1\" w:author=\"A\">" + r("{{c}}") + "</w:ins></w:p>";
        String smartTag = "<w:p><w:smartTag w:uri=\"urn:x\" w:element=\"place\">" + r("{{d}}") + "</w:smartTag></w:p>";
        // tách qua ranh giới của vỏ liên kết
        String across = "<w:p>" + r("{{e") + "<w:hyperlink w:anchor=\"x\">" + r("_f}}") + "</w:hyperlink></w:p>";
        byte[] docx = docx(body(hyperlink + sdt + ins + smartTag + across));

        assertThat(DocxTemplate.inspect(docx).unfillable()).isEmpty();
        byte[] out = DocxTemplate.fill(docx, Map.of("a", "A1", "b", "B1", "c", "C1", "d", "D1", "e_f", "EF"));

        Document doc = parse(part(out, "word/document.xml"));
        assertThat(paragraphs(doc)).containsExactly("A1", "B1", "C1", "D1", "EF");
        assertThat(elements(doc, "hyperlink")).hasSize(2);
        assertThat(elements(doc, "alias")).hasSize(1);
        assertValidDocx(out);
    }

    @Test
    void deletedAndMovedFromTextDoesNotLeakIntoMatches() {
        String delText = "<w:p>" + r("{{a") + "<w:del w:id=\"1\" w:author=\"A\"><w:r><w:delText>XX</w:delText></w:r></w:del>"
                + r("}}") + "</w:p>";
        String delT = "<w:p>" + r("{{b") + "<w:del w:id=\"2\" w:author=\"A\"><w:r><w:t>YY</w:t></w:r></w:del>" + r("}}") + "</w:p>";
        String moved = "<w:p><w:moveFrom w:id=\"3\" w:author=\"A\">" + r("{{cu}}") + "</w:moveFrom>"
                + "<w:moveTo w:id=\"4\" w:author=\"A\">" + r("{{moi}}") + "</w:moveTo></w:p>";
        byte[] docx = docx(body(delText + delT + moved));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.placeholders()).containsExactly("a", "b", "moi");
        assertThat(inspection.unfillable()).isEmpty();
        assertThat(inspection.malformed()).isEmpty();
        byte[] out = DocxTemplate.fill(docx, Map.of("a", "A", "b", "B", "moi", "M"));

        String xml = new String(part(out, "word/document.xml"), UTF_8);
        assertThat(xml).contains("<w:delText>XX</w:delText>", ">YY</w:t>", ">{{cu}}</w:t>");
        assertValidDocx(out);
    }

    @Test
    void fillsHeaderFooterAndTableCell() {
        String table = "<w:tbl><w:tblPr/><w:tr><w:tc><w:tcPr/>" + p(r("Phòng {{ma_phong}}")) + "</w:tc>"
                + "<w:tc>" + p(r("Giá: {{gia_thue}}")) + "</w:tc></w:tr></w:tbl>";
        byte[] docx = docx(body(table),
                hdr(p(r("Hợp đồng số {{so_hop_dong}}"))),
                ftr(p(r("Trang chân {{so_hop_dong}}"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("gia_thue", "ma_phong", "so_hop_dong");
        byte[] out = DocxTemplate.fill(docx, Map.of("ma_phong", "P.401", "gia_thue", "6.000.000", "so_hop_dong", "HD-2026-007"));

        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("Phòng P.401", "Giá: 6.000.000");
        assertThat(paragraphs(part(out, "word/header1.xml"))).containsExactly("Hợp đồng số HD-2026-007");
        assertThat(paragraphs(part(out, "word/footer1.xml"))).containsExactly("Trang chân HD-2026-007");
        assertValidDocx(out);
    }

    @Test
    void realisticTextBoxFillsBothAlternateCopies() {
        String box = "<w:p>" + r("Trước ") + "<w:r><mc:AlternateContent>"
                + "<mc:Choice Requires=\"wps\"><w:drawing><wp:anchor xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\">"
                + "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\">"
                + "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
                + "<wps:wsp xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:txbx><w:txbxContent>"
                + p(r("Hộp {{ma_") + r("phong}}")) + "</w:txbxContent></wps:txbx></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></mc:Choice>"
                + "<mc:Fallback><w:pict><v:shape xmlns:v=\"urn:schemas-microsoft-com:vml\"><v:textbox><w:txbxContent>"
                + p(r("Hộp {{ma_phong}}")) + "</w:txbxContent></v:textbox></v:shape></w:pict></mc:Fallback>"
                + "</mc:AlternateContent></w:r>" + r(" sau") + "</w:p>";
        byte[] docx = docx(body(box));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.placeholders()).containsExactly("ma_phong");
        assertThat(inspection.unfillable()).isEmpty();
        byte[] out = DocxTemplate.fill(docx, Map.of("ma_phong", "P.401"));

        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("Trước  sau", "Hộp P.401", "Hộp P.401");
        assertValidDocx(out);
    }

    @Test
    void valuesAreXmlEscapedAndKeepDiacritics() {
        String composed = Normalizer.normalize("Nguyễn Thị Ánh & con <1> \"x\" 'y' 😀", Normalizer.Form.NFC);
        String decomposed = Normalizer.normalize("Lê Văn Đức Ưng", Normalizer.Form.NFD);
        assertThat(decomposed).isNotEqualTo(Normalizer.normalize(decomposed, Normalizer.Form.NFC));
        byte[] docx = docx(body(p(r("A: {{a}}")) + p(r("B: {{b}}")) + p(r("Giữ nguyên: Điều 5 &amp; &lt;khoản&gt;"))));

        byte[] out = DocxTemplate.fill(docx, Map.of("a", composed, "b", decomposed));

        byte[] xmlBytes = part(out, "word/document.xml");
        String xml = new String(xmlBytes, UTF_8);
        assertThat(xml).startsWith(DECL + "<w:document ");
        assertThat(xml).contains("Nguyễn Thị Ánh &amp; con &lt;1&gt;").doesNotContain("xmlns:xml");
        assertThat(xml).contains(decomposed);
        assertThat(paragraphs(parse(xmlBytes))).containsExactly("A: " + composed, "B: " + decomposed,
                "Giữ nguyên: Điều 5 & <khoản>");
        assertValidDocx(out);
    }

    @Test
    void namespaceUsedOnlyByIgnorableSurvivesRewrite() {
        byte[] out = DocxTemplate.fill(docx(body(p(r("{{a}}")))), Map.of("a", "x"));

        Element root = parse(part(out, "word/document.xml")).getDocumentElement();
        assertThat(root.getAttribute("xmlns:w14")).isEqualTo("http://schemas.microsoft.com/office/word/2010/wordml");
        assertThat(root.getAttribute("mc:Ignorable")).isEqualTo("w14");
    }

    @Test
    void utf8ByteOrderMarkIsKept() {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] document = concat(bom, body(p(r("{{a}}"))).getBytes(UTF_8));
        List<Part> parts = new ArrayList<>(baseParts(body("")));
        parts.set(2, new Part("word/document.xml", document, true));

        byte[] out = DocxTemplate.fill(zip(parts), Map.of("a", "Ánh"));

        byte[] written = part(out, "word/document.xml");
        assertThat(Arrays.copyOf(written, 3)).isEqualTo(bom);
        assertThat(new String(written, 3, DECL.length(), UTF_8)).isEqualTo(DECL);
        assertThat(paragraphs(written)).containsExactly("Ánh");
    }

    @Test
    void storedDocumentIsRewrittenWithCorrectSizeAndCrc() {
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.set(2, new Part("word/document.xml", parts.get(2).data(), false));

        byte[] out = DocxTemplate.fill(zip(parts), Map.of("a", "Nguyễn Thị Ánh"));

        assertThat(methods(out).get("word/document.xml")).isEqualTo(ZipEntry.STORED);
        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("Nguyễn Thị Ánh");
        assertValidDocx(out);
    }

    @Test
    void largeDeflatedPartIsWrittenCorrectly() {
        var content = new StringBuilder();
        var random = new Random(5);
        // 1.900 chỗ điền: dưới giới hạn 2.000 chỗ điền (phán quyết R13)
        for (int i = 0; i < 1_900; i++) {
            content.append(p(r("Điều " + i + ": " + Long.toHexString(random.nextLong()) + " {{a}} "
                    + Long.toHexString(random.nextLong()))));
        }
        byte[] docx = docx(body(content.toString()));
        assertThat(part(docx, "word/document.xml").length).isGreaterThan(64 * 1024);

        byte[] out = DocxTemplate.fill(docx, Map.of("a", "Lê Văn Cường"));

        assertThat(part(out, "word/document.xml").length).isGreaterThan(64 * 1024);
        assertThat(paragraphs(part(out, "word/document.xml"))).hasSize(1_900).allMatch(s -> s.contains(" Lê Văn Cường "));
        assertValidDocx(out);
    }

    @Test
    void multilineValueBecomesLineBreaks() {
        byte[] docx = docx(body(p("<w:r><w:rPr><w:b/></w:rPr><w:t>Người ở cùng: {{nguoi_o_cung}}.</w:t></w:r>")));

        byte[] out = DocxTemplate.fill(docx, Map.of("nguoi_o_cung", "Lê Văn Cường\nPhạm Thị Dung\r\nVõ Minh Em\tem út"));

        Document doc = parse(part(out, "word/document.xml"));
        assertThat(paragraphs(doc)).containsExactly("Người ở cùng: Lê Văn Cường\nPhạm Thị Dung\nVõ Minh Em\tem út.");
        List<Element> runs = elements(doc, "r");
        assertThat(runs).hasSize(1);
        assertThat(elements(runs.get(0), "br")).hasSize(2);
        assertThat(elements(runs.get(0), "tab")).hasSize(1);
        assertThat(elements(runs.get(0), "b")).hasSize(1);
        assertValidDocx(out);
    }

    @Test
    void unknownPlaceholderIsReported() {
        byte[] docx = docx(body(p(r("{{ten_khach}} ở {{ma_phong}}"))));

        assertThatThrownBy(() -> DocxTemplate.fill(docx, Map.of("ten_khach", "An", "thua", "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .isNotInstanceOf(DocxTemplateException.class)
                .hasMessageContaining("ma_phong")
                .hasMessageNotContaining("ten_khach");
        // giá trị thừa bị bỏ qua
        byte[] out = DocxTemplate.fill(docx, Map.of("ten_khach", "An", "ma_phong", "P.401", "thua", "x"));
        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("An ở P.401");
    }

    @Test
    void invalidCharacterInValueIsRejected() {
        byte[] docx = docx(body(p(r("{{a}}"))));
        assertThatThrownBy(() -> DocxTemplate.fill(docx, Map.of("a", "x\u0001y")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("{{a}}");
        assertThatThrownBy(() -> DocxTemplate.fill(docx, Map.of("a", "x\uD800y")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("{{a}}");
    }

    @Test
    void otherZipEntriesAreByteIdentical() {
        byte[] header = (DECL + "<w:hdr " + NS + ">" + p(r("Không có chỗ điền")) + "</w:hdr>").getBytes(UTF_8);
        byte[] docx = zip(List.of(
                new Part("[Content_Types].xml", contentTypes("").getBytes(UTF_8), true),
                new Part("_rels/.rels", rootRels("word/document.xml").getBytes(UTF_8), true),
                new Part("word/document.xml", body(p(r("{{a}}"))).getBytes(UTF_8), true),
                new Part("word/header1.xml", header, true),
                new Part("word/media/image1.png", IMAGE, false),
                // phần không tìm chỗ điền; có ngoặc lẻ nhưng không có dạng chỗ điền (có thì mẫu bị từ chối, xem
                // placeholderInPartThatIsNotFilledIsRejected)
                new Part("docProps/core.xml", (DECL + "<cp:coreProperties xmlns:cp=\"urn:x\">Ký hiệu {x} không phải chỗ điền</cp:coreProperties>").getBytes(UTF_8), true)));

        byte[] out = DocxTemplate.fill(docx, Map.of("a", "Ánh"));

        Map<String, byte[]> before = unzip(docx);
        Map<String, byte[]> after = unzip(out);
        assertThat(after.keySet()).containsExactlyElementsOf(before.keySet());
        for (String name : before.keySet()) {
            if (!name.equals("word/document.xml")) {
                assertThat(after.get(name)).as(name).isEqualTo(before.get(name));
            }
        }
        assertThat(methods(out)).isEqualTo(methods(docx));
        assertThat(methods(out).get("word/media/image1.png")).isEqualTo(ZipEntry.STORED);
        assertValidDocx(out);
    }

    @Test
    void placeholdersListsDistinctNamesAndMalformedOnes() {
        byte[] docx = docx(body(p(r("{{b_1}} {{a}} {{b_1}}")) + p(r("{{Hoa}} {{ co_cach }} {mot} {{gach-ngang}} {{}} {{{a}}}"))),
                hdr(p(r("{{c}}"))), ftr(p(r("{{a}}{{d}}"))));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.placeholders()).containsExactly("a", "b_1", "c", "d");
        assertThat(inspection.malformed()).containsExactly("{{ co_cach }}", "{{Hoa}}", "{{gach-ngang}}", "{{{a}}}", "{{}}");
        assertThat(DocxTemplate.placeholders(docx)).isEqualTo(inspection.placeholders());
    }

    @Test
    void manyPlaceholdersInOneParagraphIsLinear() {
        largeParagraph(false);
    }

    @Test
    void manyPlaceholdersWithTabsInOneParagraphIsLinear() {
        largeParagraph(true);
    }

    /**
     * Một đoạn rất nhiều đoạn chữ: 90.000 {@code w:t} (không tab), hoặc 45.000 {@code w:t} mỗi cái kèm một
     * {@code w:tab}; đúng 2.000 cái là chỗ điền {{a}} (giới hạn số chỗ điền, phán quyết R13), các cái khác là chữ có
     * dấu "{" (nên đoạn vẫn được dựng và quét). Dùng {@code w:t} trần (không bọc {@code w:r}) để ở dưới giới hạn
     * 100.000 phần tử (phán quyết R12). Bản bậc hai (b96983e) cần 7,8 s và 35 s cho 50.000 đoạn chữ có {@code w:r} và
     * 50.000 chỗ điền; với 2.000 chỗ điền, phép thử này chủ yếu canh phần tuyến tính theo số đoạn chữ và ranh giới.
     */
    static void largeParagraph(boolean tabs) {
        var para = new StringBuilder("<w:p>");
        int count = tabs ? 45_000 : 90_000;
        int every = (count + DocxTemplate.MAX_PLACEHOLDERS - 1) / DocxTemplate.MAX_PLACEHOLDERS;
        for (int i = 0; i < count; i++) {
            para.append(i % every == 0 ? "<w:t>{{a}}</w:t>" : "<w:t xml:space=\"preserve\">x{ </w:t>");
            if (tabs) {
                para.append("<w:tab/>");
            }
        }
        byte[] docx = docx(body(para.append("</w:p>").toString()));
        long started = System.nanoTime();
        assertTimeout(Duration.ofSeconds(10), () -> {
            assertThat(DocxTemplate.placeholders(docx)).containsExactly("a");
            byte[] out = DocxTemplate.fill(docx, Map.of("a", "Ánh"));
            assertThat(new String(part(out, "word/document.xml"), UTF_8)).doesNotContain("{{a}}");
        });
        System.out.printf("largeParagraph(tabs=%s): %d ms%n", tabs, (System.nanoTime() - started) / 1_000_000);
    }

    // ---------- không điền được: báo, và fill từ chối cả mẫu ----------

    @Test
    void placeholderAcrossTabBreakOrFieldIsReportedAndFillRefuses() {
        String tab = "<w:p>" + r("{{qua_") + "<w:r><w:tab/></w:r>" + r("tab}}") + "</w:p>";
        String br = "<w:p><w:r><w:t>{{qua_</w:t><w:br/><w:t>br}}</w:t></w:r></w:p>";
        String field = "<w:p>" + r("{{qua_") + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
                + "<w:r><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("1")
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + r("field}}") + "</w:p>";
        byte[] docx = docx(body(tab + br + field + p(r("{{tot}}"))));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.placeholders()).containsExactly("qua_1field", "qua_br", "qua_tab", "tot");
        assertThat(inspection.unfillable()).containsExactly("qua_1field", "qua_br", "qua_tab");
        assertThat(DocxTemplate.unfillablePlaceholders(docx)).isEqualTo(inspection.unfillable());

        Map<String, String> values = Map.of("qua_tab", "X", "qua_br", "X", "qua_1field", "X", "tot", "Tốt");
        assertReason(() -> DocxTemplate.fill(docx, values), Reason.UNFILLABLE_PLACEHOLDER);
        assertThatThrownBy(() -> DocxTemplate.fill(docx, values))
                .hasMessageContaining("{{qua_tab}}").hasMessageContaining("{{qua_br}}").hasMessageNotContaining("tot");
    }

    @Test
    void placeholderInsideUnsupportedElementIsReported() {
        String alternate = "<w:p><mc:AlternateContent><mc:Choice Requires=\"w14\">" + r("{{trong_mc}}")
                + "</mc:Choice><mc:Fallback>" + r("{{trong_mc}}") + "</mc:Fallback></mc:AlternateContent></w:p>";
        byte[] docx = docx(body(alternate + p(r("{{ngoai}}"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("ngoai", "trong_mc");
        assertThat(DocxTemplate.unfillablePlaceholders(docx)).containsExactly("trong_mc");
        assertReason(() -> DocxTemplate.fill(docx, Map.of("ngoai", "N", "trong_mc", "X")), Reason.UNFILLABLE_PLACEHOLDER);
    }

    @Test
    void nameBothFillableAndUnfillableIsUnfillable() {
        byte[] docx = docx(body(p(r("{{ten}}")) + "<w:p>" + r("{{te") + "<w:r><w:tab/></w:r>" + r("n}}") + "</w:p>"));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.placeholders()).containsExactly("ten");
        assertThat(inspection.unfillable()).containsExactly("ten");
        assertReason(() -> DocxTemplate.fill(docx, Map.of("ten", "X")), Reason.UNFILLABLE_PLACEHOLDER);
    }

    @Test
    void malformedPlaceholderMakesFillRefuse() {
        byte[] docx = docx(body(p(r("{{ten_khach}} {{ ten_khach }}"))));

        assertThat(DocxTemplate.inspect(docx).malformed()).containsExactly("{{ ten_khach }}");
        assertThatThrownBy(() -> DocxTemplate.fill(docx, Map.of("ten_khach", "X")))
                .isInstanceOf(DocxTemplateException.class)
                .hasMessageContaining("{{ ten_khach }}")
                .satisfies(e -> assertThat(((DocxTemplateException) e).reason()).isEqualTo(Reason.UNFILLABLE_PLACEHOLDER));
    }

    // ---------- an toàn ----------

    @Test
    void rejectsNonZip() {
        assertReason(() -> DocxTemplate.placeholders(randomBytes(300, 7)), Reason.NOT_ZIP);
        assertReason(() -> DocxTemplate.placeholders(new byte[0]), Reason.NOT_ZIP);
        assertReason(() -> DocxTemplate.placeholders(null), Reason.NOT_ZIP);
        byte[] whole = docx(body(p(r("{{a}}"))));
        assertReason(() -> DocxTemplate.placeholders(Arrays.copyOf(whole, 120)), Reason.NOT_ZIP);
        byte[] noDocument = zip(List.of(new Part("[Content_Types].xml", contentTypes("").getBytes(UTF_8), true)));
        assertReason(() -> DocxTemplate.placeholders(noDocument), Reason.MISSING_DOCUMENT);
    }

    @Test
    void rejectsTemplateAndMisplacedMainPart() {
        // .dotx đổi tên thành .docx
        List<Part> template = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        template.set(0, new Part("[Content_Types].xml", contentTypes("")
                .replace(MAIN_TYPE, "application/vnd.openxmlformats-officedocument.wordprocessingml.template.main+xml")
                .getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(template)), Reason.NOT_DOCUMENT);

        // phần chính nằm chỗ khác, word/document.xml chỉ là mồi
        List<Part> decoy = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        decoy.set(1, new Part("_rels/.rels", rootRels("word/main.xml").getBytes(UTF_8), true));
        // (thân thật không có chỗ điền: có thì bị từ chối sớm hơn, UNFILLABLE_PLACEHOLDER, vì phần đó không được tìm)
        decoy.add(new Part("word/main.xml", body(p(r("Thân thật"))).getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(decoy)), Reason.NOT_DOCUMENT);

        // không có _rels/.rels
        List<Part> noRels = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        noRels.remove(1);
        assertReason(() -> DocxTemplate.placeholders(zip(noRels)), Reason.NOT_DOCUMENT);

        // đích có dấu / đầu và loại nội dung lấy từ Default của xml: vẫn nhận
        List<Part> viaDefault = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        viaDefault.set(0, new Part("[Content_Types].xml", (DECL
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"XML\" ContentType=\"" + MAIN_TYPE + "\"/>"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"png\" ContentType=\"image/png\"/></Types>").getBytes(UTF_8), true));
        viaDefault.set(1, new Part("_rels/.rels", rootRels("/word/document.xml").getBytes(UTF_8), true));
        assertThat(DocxTemplate.placeholders(zip(viaDefault))).containsExactly("a");
    }

    @Test
    void rejectsMacroFile() {
        List<Part> vba = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        vba.add(new Part("word/vbaProject.bin", randomBytes(100, 3), true));
        assertReason(() -> DocxTemplate.fill(zip(vba), Map.of("a", "x")), Reason.MACRO_ENABLED);

        List<Part> vbaData = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        vbaData.add(new Part("word/vbaData.xml", (DECL + "<wne:vbaSuppData xmlns:wne=\"urn:x\"/>").getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(vbaData)), Reason.MACRO_ENABLED);

        List<Part> macroType = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        macroType.set(0, new Part("[Content_Types].xml", contentTypes("")
                .replace(MAIN_TYPE, "application/vnd.ms-word.document.macroEnabled.main+xml").getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(macroType)), Reason.MACRO_ENABLED);

        // phần vba đổi tên, chỉ lộ qua loại nội dung
        List<Part> renamed = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        renamed.set(0, new Part("[Content_Types].xml", contentTypes(
                "<Override PartName=\"/word/data7.bin\" ContentType=\"application/vnd.ms-office.vbaProject\"/>").getBytes(UTF_8), true));
        renamed.add(new Part("word/data7.bin", randomBytes(100, 4), true));
        assertReason(() -> DocxTemplate.placeholders(zip(renamed)), Reason.MACRO_ENABLED);

        // tên viết hoa khác
        List<Part> upper = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        upper.add(new Part("Word/VBAProject.BIN", randomBytes(100, 3), true));
        assertReason(() -> DocxTemplate.placeholders(zip(upper)), Reason.MACRO_ENABLED);
    }

    @Test
    void rejectsExternalRelationships() {
        String attachedTemplate = "<Relationship Id=\"rId1\" Type=\"" + REL + "attachedTemplate\""
                + " Target=\"file:///C:/Users/x/Normal.dotm\" TargetMode=\"External\"/>";
        assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/settings.xml.rels", rels(attachedTemplate))),
                Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.RELATIONSHIP, "attachedTemplate");

        String linkedImage = "<Relationship Id=\"rId2\" Type=\"" + REL + "image\" Target=\"http://example.invalid/x.png\""
                + " TargetMode=\"external\"/>";
        assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(linkedImage))),
                Reason.EXTERNAL_RELATIONSHIP);

        String oleLink = "<Relationship Id=\"rId3\" Type=\"" + REL + "oleObject\" Target=\"file:///x.xlsx\" TargetMode=\"External\"/>";
        assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(oleLink))),
                Reason.EXTERNAL_RELATIONSHIP);

        // liên kết ra ngoài thì được
        String hyperlink = "<Relationship Id=\"rId4\" Type=\"" + REL + "hyperlink\" Target=\"https://example.invalid/\""
                + " TargetMode=\"External\"/>";
        assertThat(DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(hyperlink)))).containsExactly("a");
    }

    @Test
    void rejectsActiveContent() {
        for (String type : List.of("oleObject", "package", "control", "aFChunk")) {
            String rel = "<Relationship Id=\"rId5\" Type=\"" + REL + type + "\" Target=\"embeddings/x.bin\"/>";
            assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(rel))),
                    Reason.ACTIVE_CONTENT, DocxTemplateException.DetailKind.RELATIONSHIP, type);
        }
        List<Part> activeX = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        activeX.set(0, new Part("[Content_Types].xml", contentTypes(
                "<Override PartName=\"/word/activeX/activeX1.xml\" ContentType=\"application/vnd.ms-office.activeX+xml\"/>")
                .getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(activeX)), Reason.ACTIVE_CONTENT);
    }

    @Test
    void rejectsDangerousFieldCodes() {
        // DDEAUTO tách qua hai w:instrText, có khoảng trắng đầu
        String dde = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
                + "<w:r><w:instrText xml:space=\"preserve\">  DDE</w:instrText></w:r>"
                + "<w:r><w:instrText xml:space=\"preserve\">AUTO c:\\\\x \"y\"</w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + r("{{a}}") + "</w:p>";
        assertReason(() -> DocxTemplate.placeholders(docx(body(dde))), Reason.ACTIVE_CONTENT);

        for (String name : List.of("dde", "IncludePicture", "INCLUDETEXT", "import")) {
            String simple = "<w:p><w:fldSimple w:instr=\" " + name + " &quot;http://x.invalid/a&quot; \">" + r("x")
                    + "</w:fldSimple>" + r("{{a}}") + "</w:p>";
            assertReason(() -> DocxTemplate.placeholders(docx(body(simple))), Reason.ACTIVE_CONTENT);
        }

        // ở phần không có chỗ điền (chú thích cuối trang) cũng bị bắt
        String footnotes = DECL + "<w:footnotes " + NS + "><w:footnote w:id=\"1\"><w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
                + "<w:r><w:instrText>INCLUDETEXT x</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"
                + "</w:footnote></w:footnotes>";
        assertReason(() -> DocxTemplate.placeholders(withPart("word/footnotes.xml", footnotes)), Reason.ACTIVE_CONTENT);

        // mục lục: trường HYPERLINK và PAGEREF nằm trong KẾT QUẢ của TOC (sau separate) thì nhận
        String toc = "<w:p>" + field("TOC \\o \"1-3\" \\h") + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                + field("HYPERLINK \\l \"_Toc1\"") + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("Điều 1")
                + field("PAGEREF _Toc1 \\h") + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("2")
                + END + END + END + "</w:p>" + p(r("{{a}}"));
        assertThat(DocxTemplate.placeholders(docx(body(toc)))).containsExactly("a");
        // "Trang X / Y": hai trường cạnh nhau, không lồng
        String pageOf = "<w:p>" + r("Trang ") + field("PAGE") + END + r(" / ") + field("NUMPAGES") + END + "</w:p>" + p(r("{{a}}"));
        assertThat(DocxTemplate.placeholders(docx(body(pageOf)))).containsExactly("a");
    }

    static final String END = "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

    /** Mở một trường {@code fldChar begin} với mã {@code code} (chưa separate, chưa end). */
    static String field(String code) {
        return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> " + code
                + " </w:instrText></w:r>";
    }

    static byte[] fieldDoc(String code) {
        return docx(body("<w:p>" + field(code) + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("x") + END
                + "</w:p>" + p(r("{{a}}"))));
    }

    @Test
    void fieldNamesFollowAnAllowlist() {
        for (String code : List.of("PAGE", "page \\* MERGEFORMAT", "NUMPAGES", "SECTIONPAGES", "SECTION", "DATE \\@ \"dd/MM/yyyy\"",
                "TIME", "CREATEDATE", "SAVEDATE", "PRINTDATE", "TOC \\o", "TC \"x\"", "REF _Ref1 \\h", "PAGEREF _Ref1",
                "NOTEREF _Ref2", "SEQ Bang \\* ARABIC", "STYLEREF 1", "HYPERLINK \"https://bmy.example/\"", "FORMTEXT",
                "FORMCHECKBOX", "FORMDROPDOWN", "SYMBOL 183 \\f Symbol", "EQ \\f(1,2)", "QUOTE \"x\"", "=SUM(ABOVE)",
                "= 6000000 * 2")) {
            assertThat(DocxTemplate.placeholders(fieldDoc(code))).as(code).containsExactly("a");
        }
        for (String code : List.of("LINK Excel.Sheet.12 \"C:\\\\x.xlsx\" \"\"", "DATABASE \\d \"x.mdb\"", "MERGEFIELD ten",
                "NEXT", "ASK x \"?\"", "FILLIN \"?\"", "MACROBUTTON Macro1 Bấm", "GOTOBUTTON x y", "AUTOTEXT x", "IF 1 = 1 \"a\"",
                "DDEAUTO x y", "INCLUDETEXT \"x\"", "includepicture \"http://x.invalid/a.png\"", "IMPORT x")) {
            String name = code.split(" ")[0].toUpperCase(java.util.Locale.ROOT);
            assertReason(() -> DocxTemplate.placeholders(fieldDoc(code)), Reason.ACTIVE_CONTENT,
                    DocxTemplateException.DetailKind.FIELD, name);
        }
        // trường không tên
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("")), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.FIELD, "");
        // w:fldSimple theo cùng danh sách
        String simple = "<w:p><w:fldSimple w:instr=\" MERGEFIELD ten \">" + r("x") + "</w:fldSimple></w:p>" + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(simple))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.FIELD, "MERGEFIELD");
        String simplePage = "<w:p><w:fldSimple w:instr=\" PAGE \">" + r("1") + "</w:fldSimple></w:p>" + p(r("{{a}}"));
        assertThat(DocxTemplate.placeholders(docx(body(simplePage)))).containsExactly("a");
    }

    @Test
    void fieldNestedInAnInstructionIsRejected() {
        // tên trường có thể do trường trong dựng ra: { { QUOTE "IN" }CLUDETEXT ... }
        String nested = "<w:p>" + field("") + field("QUOTE \"PAGE\"") + END
                + "<w:r><w:instrText> x</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + END + "</w:p>"
                + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(nested))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.NESTED_FIELD, "");
        // công thức chứa trường cũng bị từ chối (không có ngoại lệ nào cho lồng trong mã trường)
        String formula = "<w:p>" + field("=") + field("NUMPAGES") + END + "<w:r><w:instrText>-1</w:instrText></w:r>" + END
                + "</w:p>" + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(formula))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.NESTED_FIELD, "=");
        // w:fldSimple đặt trong mã của trường khác
        String simpleInside = "<w:p>" + field("PAGE") + "<w:fldSimple w:instr=\"NUMPAGES\"/>" + END + "</w:p>" + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(simpleInside))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.NESTED_FIELD, "PAGE");
    }

    @Test
    void instructionInsideAlternateContentIsRejected() {
        String alt = "<w:p><w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing><w:txbxContent><w:p>"
                + field("PAGE") + END + "</w:p></w:txbxContent></w:drawing></mc:Choice><mc:Fallback/></mc:AlternateContent></w:r></w:p>"
                + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(alt))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.ELEMENT, "AlternateContent");
    }

    @Test
    void hyperlinkFieldTargetFollowsTheSchemeRule() {
        for (String code : List.of("HYPERLINK \"https://bmy.example/a\"", "HYPERLINK \"http://x.example\"",
                "HYPERLINK \"mailto:a@b.example\"", "HYPERLINK \"tel:+84901234567\"", "HYPERLINK \\l \"_Toc1\"",
                "HYPERLINK HTTPS://X.EXAMPLE")) {
            assertThat(DocxTemplate.placeholders(fieldDoc(code))).as(code).containsExactly("a");
        }
        for (String code : List.of("HYPERLINK \"file:///C:/x.docx\"", "HYPERLINK \"\\\\\\\\srv\\\\share\\\\x.docx\"",
                "HYPERLINK \"javascript:alert(1)\"", "HYPERLINK \"ms-word:ofe|u|https://x\"", "HYPERLINK \"x.docx\"",
                "HYPERLINK \"//srv/x\"")) {
            assertReason(() -> DocxTemplate.placeholders(fieldDoc(code)), Reason.EXTERNAL_RELATIONSHIP,
                    DocxTemplateException.DetailKind.FIELD, "HYPERLINK");
        }
    }

    @Test
    void relationshipModeAndTargetRules() {
        String rid = "<Relationship Id=\"rId7\" Type=\"" + REL;
        // TargetMode có khoảng trắng, hoặc giá trị lạ: vẫn là ra ngoài
        for (String rel : List.of(rid + "image\" Target=\"http://x.invalid/a.png\" TargetMode=\" External \"/>",
                rid + "image\" Target=\"media/a.png\" TargetMode=\"Extern\"/>",
                // không khai TargetMode nhưng đích có lược đồ, hoặc bắt đầu bằng \\ hay //
                rid + "image\" Target=\"https://x.invalid/a.png\"/>",
                rid + "image\" Target=\"\\\\srv\\share\\a.png\"/>",
                rid + "image\" Target=\"//srv/share/a.png\" TargetMode=\"Internal\"/>")) {
            assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(rel))),
                    Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.RELATIONSHIP, "image");
        }
        // liên kết ra ngoài: chỉ http, https, mailto, tel
        for (String target : List.of("https://bmy.example/", "HTTP://x.example", "mailto:a@b.example", "tel:+84901234567")) {
            String rel = rid + "hyperlink\" Target=\"" + target + "\" TargetMode=\"External\"/>";
            assertThat(DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(rel)))).as(target)
                    .containsExactly("a");
        }
        for (String target : List.of("file:///C:/x.docx", "\\\\srv\\share\\x.docx", "javascript:alert(1)",
                "ms-word:ofe|u|https://x", "x.docx")) {
            String rel = rid + "hyperlink\" Target=\"" + target + "\" TargetMode=\"External\"/>";
            assertReason(() -> DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(rel))),
                    Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.RELATIONSHIP, "hyperlink");
        }
        // trong tệp, khai rõ Internal: nhận
        String internal = rid + "image\" Target=\"media/image1.png\" TargetMode=\"Internal\"/>";
        assertThat(DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels", rels(internal)))).containsExactly("a");
    }

    @Test
    void mailMergeIsRejected() {
        String settings = DECL + "<w:settings " + NS + "><w:mailMerge><w:mainDocumentType w:val=\"formLetters\"/>"
                + "<w:dataType w:val=\"textFile\"/></w:mailMerge></w:settings>";
        assertReason(() -> DocxTemplate.placeholders(withPart("word/settings.xml", settings)), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.ELEMENT, "mailMerge");
    }

    @Test
    void partsWithXmlContentTypeAreScannedWhateverTheirName() {
        // đầu trang tên .bin, khai loại nội dung header: được quét (trường nguy hiểm bị bắt)
        String headerType = "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml";
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.set(0, new Part("[Content_Types].xml", contentTypes("<Override PartName=\"/word/f1.bin\" ContentType=\""
                + headerType + "\"/>").getBytes(UTF_8), true));
        parts.add(new Part("word/f1.bin", hdr("<w:p>" + field("INCLUDETEXT \"x\"") + END + "</w:p>").getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.FIELD, "INCLUDETEXT");

        // đầu trang tên .bin an toàn: chỗ điền trong đó được tìm và điền
        parts.set(parts.size() - 1, new Part("word/f1.bin", hdr(p(r("Số {{so}}"))).getBytes(UTF_8), true));
        byte[] ok = zip(parts);
        assertThat(DocxTemplate.placeholders(ok)).containsExactly("a", "so");
        assertThat(paragraphs(part(DocxTemplate.fill(ok, Map.of("a", "A", "so", "HD-1")), "word/f1.bin"))).containsExactly("Số HD-1");

        // phần .bin khai loại xml qua Default: được quét (DOCTYPE bị bắt)
        List<Part> byDefault = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        byDefault.set(0, new Part("[Content_Types].xml", contentTypes("<Default Extension=\"dat\" ContentType=\"application/xml\"/>")
                .getBytes(UTF_8), true));
        byDefault.add(new Part("customXml/item1.dat", "<!DOCTYPE x [<!ENTITY a \"b\">]><x>&a;</x>".getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(byDefault)), Reason.DOCTYPE);

        // phần nhị phân thật (ảnh) không bị đọc như XML
        assertThat(DocxTemplate.placeholders(docx(body(p(r("{{a}}")))))).containsExactly("a");
    }

    @Test
    void malformedCoversBraceRunsNestingAndLength() {
        String longName = "a".repeat(65);
        byte[] docx = docx(body(p(r("{{{a}}} và {{b}}} và {{ {{c}} }}")) + p(r("{{" + longName + "}}"))
                + p(r("Ký hiệu {{ trong văn bản, cả {{d}}")) + p(r("và }} đứng lẻ"))));

        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx);
        assertThat(inspection.malformed()).containsExactlyInAnyOrder("{{{a}}}", "{{b}}}", "{{ {{c}} }}", "{{" + longName + "}}");
        // {{ hay }} đứng lẻ trong văn bản không phải chỗ điền, không bị báo
        assertThat(inspection.placeholders()).contains("d").doesNotContain(longName);
        assertReason(() -> DocxTemplate.fill(docx, Map.of("a", "x", "b", "x", "c", "x", "d", "x")), Reason.UNFILLABLE_PLACEHOLDER);

        // chuỗi rất dài được rút gọn khi báo
        String veryLong = "x".repeat(5_000);
        Set<String> reported = DocxTemplate.inspect(docx(body(p(r("{{" + veryLong + "}}"))))).malformed();
        assertThat(reported).hasSize(1);
        assertThat(reported.iterator().next()).hasSizeLessThan(100).startsWith("{{xxx").endsWith("…");

        // lone {{ rồi chỗ điền thật, không có }} đóng ngoài: không phải lồng
        assertThat(DocxTemplate.inspect(docx(body(p(r("Mở {{ rồi {{e}} hết"))))).malformed()).isEmpty();
    }

    /**
     * Giới hạn thời gian của các phép từ chối sớm dưới đây. Đo trên máy phát triển: vài chục đến vài trăm mili giây (số
     * đo ghi ở nhật ký xây dựng, đợt sửa cuối kế hoạch 2e). 20 giây đủ rộng cho máy CI chậm, vẫn hỏng nếu ai làm phép
     * kiểm thành bậc hai (700.000 phần tử bậc hai là hàng giờ).
     */
    static final Duration EARLY_REJECTION_LIMIT = Duration.ofSeconds(20);

    @Test
    void searchedPartsTogetherAreCappedBySizeAndElements() {
        // 5,4 MB <w:p/> nén còn vài KB: từ chối trước khi dựng cây
        byte[] huge = docx(body("<w:p/>".repeat(900_000)));
        assertThat(huge.length).isLessThan(50_000);
        long started = System.nanoTime();
        assertTimeout(EARLY_REJECTION_LIMIT, () -> assertReason(() -> DocxTemplate.placeholders(huge), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "5 MB"));
        System.out.printf("sizeCapRejection: %d ms%n", (System.nanoTime() - started) / 1_000_000);

        // dưới 5 MB nhưng quá 100.000 phần tử (phán quyết R12)
        byte[] manyElements = docx(body("<w:p/>".repeat(700_000)));
        started = System.nanoTime();
        assertTimeout(EARLY_REJECTION_LIMIT, () -> assertReason(() -> DocxTemplate.placeholders(manyElements),
                Reason.TOO_LARGE, DocxTemplateException.DetailKind.LIMIT, "100000"));
        System.out.printf("elementCapRejection: %d ms%n", (System.nanoTime() - started) / 1_000_000);

        // sát giới hạn: thân có w:document, w:body, w:sectPr và N đoạn; đầu trang, chân trang mỗi phần 4 phần tử.
        // Tổng N + 11: đúng 100.000 thì nhận, 100.001 thì từ chối.
        assertThat(DocxTemplate.MAX_SEARCHED_ELEMENTS).isEqualTo(100_000);
        assertThat(DocxTemplate.placeholders(docx(body("<w:p/>".repeat(100_000 - 11))))).isEmpty();
        assertReason(() -> DocxTemplate.placeholders(docx(body("<w:p/>".repeat(100_000 - 10)))), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "100000");

        // tổng thân + đầu trang + chân trang quá 5 MB dù mỗi phần dưới 5 MB
        String pad = " ".repeat(2 * 1024 * 1024);
        byte[] total = docx(body(p(r("{{a}}")) + pad), hdr(pad), ftr(pad));
        assertReason(() -> DocxTemplate.placeholders(total), Reason.TOO_LARGE, DocxTemplateException.DetailKind.LIMIT, "5 MB");
    }

    /**
     * Heap của JVM con khi chạy các ca xấu nhất được nhận ({@link DocxTemplateHeapProbe}). Đo ngày 2026-12-03 trên máy
     * phát triển (JDK 25, bộ gom rác mặc định): cả bộ ca chạy xong ở 48 MB, hết bộ nhớ ở 40 MB; 96 MB chừa gấp đôi.
     */
    static final int PROBE_HEAP_MB = 96;

    /**
     * Ca xấu nhất được nhận (sát giới hạn phần tử, sát 5 MB chữ, đúng 2.000 chỗ điền với giá trị dài và giá trị toàn
     * xuống dòng sát giới hạn chữ điền vào) chạy soát rồi điền trong một JVM con chỉ có {@value #PROBE_HEAP_MB} MB heap:
     * phải xong, mã thoát 0. Hết bộ nhớ ở JVM con là mã thoát khác 0. Hai lượt điền cùng lúc ({@code FillPermits})
     * vì thế cần không quá 2 × {@value #PROBE_HEAP_MB} MB trong heap 384 MB của dịch vụ.
     */
    @Test
    void acceptedWorstCasesFitInASmallHeap() throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(javaBin, "-Xmx" + PROBE_HEAP_MB + "m", "-cp",
                System.getProperty("java.class.path"), DocxTemplateHeapProbe.class.getName())
                .redirectErrorStream(true).start();
        byte[] output;
        try (var in = process.getInputStream()) {
            output = in.readAllBytes();
        }
        assertThat(process.waitFor(5, java.util.concurrent.TimeUnit.MINUTES)).isTrue();
        String text = new String(output, UTF_8);
        System.out.print(text);
        assertThat(process.exitValue()).as(text).isZero();
        assertThat(text).contains(DocxTemplateHeapProbe.DONE);
    }

    @Test
    void strictNamespaceDocumentIsFilled() {
        String strict = "http://purl.oclc.org/ooxml/wordprocessingml/main";
        String document = DECL + "<w:document xmlns:w=\"" + strict + "\" w:conformance=\"strict\"><w:body>"
                + p(r("Bên thuê {{ten_") + r("khach}}")) + "</w:body></w:document>";
        List<Part> parts = new ArrayList<>(baseParts(document));
        parts.set(1, new Part("_rels/.rels", rels("<Relationship Id=\"rId1\" Type=\"http://purl.oclc.org/ooxml/officeDocument/"
                + "relationships/officeDocument\" Target=\"word/document.xml\"/>").getBytes(UTF_8), true));
        byte[] docx = zip(parts);

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("ten_khach");
        byte[] out = DocxTemplate.fill(docx, Map.of("ten_khach", "Ánh"));
        assertThat(new String(part(out, "word/document.xml"), UTF_8)).contains(">Bên thuê Ánh</w:t>").doesNotContain("{{");
        assertValidDocx(out);
    }

    @Test
    void depthBoundaryIs100Levels() {
        // phần không tìm chỗ điền: 99 và 100 tầng nhận, 101 tầng thì INVALID_XML
        for (int depth : List.of(99, 100)) {
            assertThat(DocxTemplate.placeholders(withPart("word/styles.xml", "<x>".repeat(depth) + "</x>".repeat(depth))))
                    .as("%d", depth).containsExactly("a");
        }
        assertReason(() -> DocxTemplate.placeholders(withPart("word/styles.xml", "<x>".repeat(101) + "</x>".repeat(101))),
                Reason.INVALID_XML);
        // thân: w:document, w:body, k cặp w:sdt/w:sdtContent, w:p, w:r, w:t = 5 + 2k tầng
        assertThat(DocxTemplate.placeholders(zip(baseParts(body(nest(47)))))).containsExactly("a"); // 99 tầng
        assertReason(() -> DocxTemplate.placeholders(zip(baseParts(body(nest(48))))), Reason.INVALID_XML); // 101 tầng
    }

    static String nest(int pairs) {
        return "<w:sdt><w:sdtContent>".repeat(pairs) + p(r("{{a}}")) + "</w:sdtContent></w:sdt>".repeat(pairs);
    }

    @Test
    void emptyTextInsidePlaceholderIsFilled() {
        byte[] docx = docx(body("<w:p>" + r("{{te") + "<w:r><w:t/></w:r>" + r("n}}") + "</w:p>"));

        byte[] out = DocxTemplate.fill(docx, Map.of("ten", "Ánh"));

        assertThat(paragraphs(part(out, "word/document.xml"))).containsExactly("Ánh");
        assertValidDocx(out);
    }

    @Test
    void unknownParserPropertyIsAnInternalError() throws Exception {
        var parser = javax.xml.parsers.SAXParserFactory.newDefaultInstance().newSAXParser();
        assertThatThrownBy(() -> DocxTemplate.setParserProperty(parser, "jdk.xml.noSuchLimit", "1"))
                .isInstanceOf(IllegalStateException.class)
                .isNotInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsZipBomb() {
        // 21 MB số 0 nén còn vài chục KB: chặn khi đếm byte giải nén, không tin kích thước khai báo
        List<Part> big = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        big.add(new Part("word/media/zero.bin", new byte[21 * 1024 * 1024], true));
        byte[] bomb = zip(big);
        assertThat(bomb.length).isLessThan(200_000);
        assertReason(() -> DocxTemplate.placeholders(bomb), Reason.TOO_LARGE);

        List<Part> many = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        for (int i = many.size(); i <= 2_000; i++) {
            many.add(new Part("word/media/f" + i + ".txt", new byte[] {1}, true));
        }
        assertThat(many).hasSize(2_001);
        assertReason(() -> DocxTemplate.placeholders(zip(many)), Reason.TOO_MANY_ENTRIES);
        // vừa đủ 2.000 mục thì nhận
        assertThat(DocxTemplate.placeholders(zip(many.subList(0, 2_000)))).containsExactly("a");
    }

    @Test
    void searchedPartOver5MbIsRejectedButOtherLargeXmlIsStreamed() {
        String padding = " ".repeat(5 * 1024 * 1024);
        List<Part> bigDocument = new ArrayList<>(baseParts(body(p(r("{{a}}")) + padding)));
        assertReason(() -> DocxTemplate.placeholders(zip(bigDocument)), Reason.TOO_LARGE);

        List<Part> bigHeader = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        bigHeader.set(3, new Part("word/header1.xml", hdr(padding).getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(bigHeader)), Reason.TOO_LARGE);

        // phần không tìm chỗ điền: 6 MB vẫn nhận (chỉ đọc luồng), và được chép nguyên
        String styles = DECL + "<w:styles " + NS + ">" + "<w:style w:styleId=\"s\"/>".repeat(300_000) + "</w:styles>";
        assertThat(styles.length()).isGreaterThan(6 * 1024 * 1024);
        byte[] docx = withPart("word/styles.xml", styles);
        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a");
        assertThat(part(DocxTemplate.fill(docx, Map.of("a", "x")), "word/styles.xml")).isEqualTo(styles.getBytes(UTF_8));
    }

    @Test
    void rejectsUnsafeEntryNames() {
        for (String name : List.of("../evil.xml", "word/../../evil.xml", "/etc/passwd", "\\evil.xml", "C:/evil.xml",
                "word\\..\\evil.xml", "word/a\u0000.png")) {
            List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
            parts.add(new Part(name, new byte[] {1}, true));
            assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.UNSAFE_ENTRY_NAME);
        }
    }

    @Test
    void rejectsDuplicateEntriesIgnoringCase() {
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.add(new Part("Word/Document.xml", body(p(r("{{b}}"))).getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.DUPLICATE_ENTRY);
    }

    @Test
    void rejectsNonUtf8SearchedPart() {
        Charset utf16 = Charset.forName("UTF-16");
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-16\" standalone=\"yes\"?>\r\n<w:document " + NS + "><w:body>"
                + p(r("{{a}}")) + "</w:body></w:document>";
        List<Part> parts = new ArrayList<>(baseParts(body("")));
        parts.set(2, new Part("word/document.xml", xml.getBytes(utf16), true));
        assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.UNSUPPORTED_ENCODING);
    }

    @Test
    void rejectsDoctype() {
        String doctype = "<?xml version=\"1.0\"?><!DOCTYPE w:document [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<w:document " + NS + "><w:body>" + p(r("&x; {{a}}")) + "</w:body></w:document>";
        assertReason(() -> DocxTemplate.fill(zip(baseParts(doctype)), Map.of("a", "x")), Reason.DOCTYPE);

        // DOCTYPE ở phần khác (không có chỗ điền) cũng bị từ chối
        assertReason(() -> DocxTemplate.placeholders(withPart("word/styles.xml", "<!DOCTYPE x [<!ENTITY a \"b\">]><x>&a;</x>")),
                Reason.DOCTYPE);
    }

    @Test
    void rejectsMalformedXml() {
        assertReason(() -> DocxTemplate.placeholders(zip(baseParts(DECL + "<w:document " + NS + "><w:body>"))), Reason.INVALID_XML);
        assertReason(() -> DocxTemplate.placeholders(withPart("word/styles.xml", "<x>")), Reason.INVALID_XML);
    }

    @Test
    void deeplyNestedXmlIsInvalidNotStackOverflow() {
        String deep = "<w:sdt><w:sdtContent>".repeat(2_500) + p(r("{{a}}")) + "</w:sdtContent></w:sdt>".repeat(2_500);
        assertReason(() -> DocxTemplate.placeholders(zip(baseParts(body(deep)))), Reason.INVALID_XML);

        String deepOther = "<x>".repeat(5_000) + "</x>".repeat(5_000);
        assertReason(() -> DocxTemplate.placeholders(withPart("word/styles.xml", deepOther)), Reason.INVALID_XML);
    }

    // ---------- dựng mẫu thử ----------

    // ---------- việc 6, vòng sửa 1: phần nhị phân, mục thư mục, HYPERLINK, mã đã xóa, chi tiết, lỗi gõ ----------

    /** Mẫu cơ bản (thân có {{a}}) với loại nội dung thêm {@code extraTypes} và các phần thêm, chèn ngay sau rels gốc. */
    static byte[] withParts(String extraTypes, List<Part> extra) {
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.set(0, new Part("[Content_Types].xml", contentTypes(extraTypes).getBytes(UTF_8), true));
        parts.addAll(2, extra);
        return zip(parts);
    }

    @Test
    void embeddedFontAndPrinterSettingsAreBinaryNotXml() {
        byte[] docx = withParts("<Override PartName=\"/word/fonts/font1.odttf\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.obfuscatedFont\"/>"
                + "<Default Extension=\"bin\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.wordprocessingml.printerSettings\"/>",
                List.of(new Part("word/fonts/font1.odttf", randomBytes(3_000, 7), true),
                        new Part("word/printerSettings/printerSettings1.bin", randomBytes(2_000, 8), true)));
        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a");
        byte[] out = DocxTemplate.fill(docx, Map.of("a", "Ánh"));
        assertValidDocx(out);
        assertThat(part(out, "word/fonts/font1.odttf")).isEqualTo(randomBytes(3_000, 7));
    }

    @Test
    void chartWithEmbeddedWorkbookIsActiveContentNotInvalidXml() {
        String chartType = "application/vnd.openxmlformats-officedocument.drawingml.chart+xml";
        byte[] docx = withParts("<Default Extension=\"xlsx\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet\"/>"
                + "<Override PartName=\"/word/charts/chart1.xml\" ContentType=\"" + chartType + "\"/>",
                List.of(new Part("word/embeddings/Microsoft_Excel_Worksheet.xlsx", randomBytes(4_000, 9), true),
                        new Part("word/charts/chart1.xml", (DECL + "<c:chartSpace xmlns:c=\"http://schemas."
                                + "openxmlformats.org/drawingml/2006/chart\"/>").getBytes(UTF_8), true),
                        new Part("word/charts/_rels/chart1.xml.rels", rels("<Relationship Id=\"rId1\" Type=\"" + REL
                                + "package\" Target=\"../embeddings/Microsoft_Excel_Worksheet.xlsx\"/>").getBytes(UTF_8),
                                true)));
        assertReason(() -> DocxTemplate.placeholders(docx), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.RELATIONSHIP, "package");
    }

    @Test
    void directoryEntryMayOnlyBeEmptyAndNotASearchedPart() {
        // thư mục rỗng: được
        assertThat(DocxTemplate.placeholders(withParts("", List.of(new Part("word/media/", new byte[0], true)))))
                .containsExactly("a");
        // "thư mục" mang dữ liệu: lọt lượt đọc luồng nên bị từ chối
        assertReason(() -> DocxTemplate.placeholders(withParts("", List.of(new Part("word/x/",
                ("<w:p xmlns:w=\"" + W + "\"/>").getBytes(UTF_8), true)))), Reason.UNSAFE_ENTRY_NAME);
        // "thư mục" khai loại đầu trang (phần được tìm chỗ điền): từ chối dù rỗng
        assertReason(() -> DocxTemplate.placeholders(withParts("<Override PartName=\"/word/hdr/\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/>",
                List.of(new Part("word/hdr/", new byte[0], true)))), Reason.UNSAFE_ENTRY_NAME);
    }

    @Test
    void hyperlinkFieldChecksEveryNonSwitchArgument() {
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("HYPERLINK \\o \"chú thích\" \"file:///C:/x.docx\"")),
                Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.FIELD, "HYPERLINK");
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("HYPERLINK \"\\\\\\\\srv\\\\x.docx\"")),
                Reason.EXTERNAL_RELATIONSHIP);
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("HYPERLINK \"https://a.vn\" \"file:///C:/x\"")),
                Reason.EXTERNAL_RELATIONSHIP);
        assertThat(DocxTemplate.placeholders(fieldDoc("HYPERLINK \\l \"dieu_1\" \\o \"Điều 1\""))).containsExactly("a");
        assertThat(DocxTemplate.placeholders(fieldDoc("HYPERLINK \"https://a.vn\" \\t \"_blank\" \\o \"tip\"")))
                .containsExactly("a");
        assertThat(DocxTemplate.hyperlinkTargets("HYPERLINK \\l \"x\" \"mailto:a@b.vn\" \\m \\n"))
                .containsExactly("mailto:a@b.vn");
    }

    @Test
    void instructionTextAfterSeparateIsRecheckedAtEnd() {
        String doc = "<w:p>" + field("HYPERLINK \"https://a.vn\"") + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                + "<w:r><w:instrText xml:space=\"preserve\"> \"file:///C:/x.docx\" </w:instrText></w:r>" + r("x") + END
                + "</w:p>" + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(doc))), Reason.EXTERNAL_RELATIONSHIP);
    }

    @Test
    void deletedInstructionTextCounts() {
        String doc = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:del w:id=\"1\" w:author=\"x\"><w:r>"
                + "<w:delInstrText xml:space=\"preserve\"> DDEAUTO c:\\\\x </w:delInstrText></w:r></w:del>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("x") + END + "</w:p>" + p(r("{{a}}"));
        assertReason(() -> DocxTemplate.placeholders(docx(body(doc))), Reason.ACTIVE_CONTENT,
                DocxTemplateException.DetailKind.FIELD, "DDEAUTO");
    }

    @Test
    void detailIsCleanedAndCappedAtTheSource() {
        String name = "Z\u202E" + "Q".repeat(200);
        assertThatThrownBy(() -> DocxTemplate.placeholders(docx(body("<w:p><w:fldSimple w:instr=\" " + name + " \">"
                + r("x") + "</w:fldSimple></w:p>" + p(r("{{a}}"))))))
                .isInstanceOfSatisfying(DocxTemplateException.class, e -> {
                    assertThat(e.reason()).isEqualTo(Reason.ACTIVE_CONTENT);
                    assertThat(e.detail()).hasSize(DocxTemplateException.MAX_DETAIL_LENGTH).startsWith("Z?QQ")
                            .endsWith("…").doesNotContain("\u202E");
                });
    }

    @Test
    void commonBraceTyposAreMalformed() {
        DocxTemplate.Inspection inspection = DocxTemplate.inspect(docx(body(p(r("Bên thuê {{ten_khach}, sinh "
                + "{ngay_sinh}} và {x}{{a}}{y}, mở {{ rồi")))));
        assertThat(inspection.malformed()).containsExactlyInAnyOrder("{{ten_khach}", "{ngay_sinh}}");
        assertThat(inspection.placeholders()).containsExactly("a");
        assertThat(DocxTemplate.inspect(docx(body(p(r("{{a}} và {b} và }} lẻ")))) ).malformed()).isEmpty();
    }

    // ---------- đợt sửa cuối kế hoạch 2e: giới hạn số chỗ điền (R13), chữ điền vào, chỗ điền ở nơi không điền được ----------

    @Test
    void placeholderOccurrencesAreCappedAt2000AcrossSearchedParts() {
        assertThat(DocxTemplate.MAX_PLACEHOLDERS).isEqualTo(2_000);
        // đúng 2.000 lần trong một w:t: nhận, điền được giá trị năm dòng
        byte[] atCap = docx(body(p(r("{{cac_khoan_phi}}".repeat(2_000)))));
        assertThat(DocxTemplate.placeholders(atCap)).containsExactly("cac_khoan_phi");
        byte[] out = DocxTemplate.fill(atCap, Map.of("cac_khoan_phi", "Điện: 3.500 đồng/kWh\nNước: 17.000 đồng/m³\n"
                + "Gửi xe: 100.000 đồng/tháng\nPhí dịch vụ: 300.000 đồng/tháng\nRác: 30.000 đồng/người/tháng"));
        Document filled = parse(part(out, "word/document.xml"));
        assertThat(elements(filled, "br")).hasSize(2_000 * 4);
        assertThat(new String(part(out, "word/document.xml"), UTF_8)).doesNotContain("{{");
        assertValidDocx(out);

        // 2.001: từ chối ngay khi soát (lúc tải mẫu lên), chi tiết là giới hạn
        assertReason(() -> DocxTemplate.inspect(docx(body(p(r("{{cac_khoan_phi}}".repeat(2_001)))))), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "2000");
        // đếm chung cho thân, đầu trang, chân trang
        assertThat(DocxTemplate.placeholders(docx(body(p(r("{{a}}".repeat(1_000)))), hdr(p(r("{{b}}".repeat(600)))),
                ftr(p(r("{{c}}".repeat(400))))))).containsExactly("a", "b", "c");
        assertReason(() -> DocxTemplate.inspect(docx(body(p(r("{{a}}".repeat(1_000)))), hdr(p(r("{{b}}".repeat(600)))),
                ftr(p(r("{{c}}".repeat(401)))))), Reason.TOO_LARGE, DocxTemplateException.DetailKind.LIMIT, "2000");
        // chỗ sai dạng và chỗ không điền được cũng tính
        assertReason(() -> DocxTemplate.inspect(docx(body(p(r("{{ x }}".repeat(2_001)))))), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "2000");
        String split = r("{{te") + "<w:r><w:tab/></w:r>" + r("n}}");
        assertReason(() -> DocxTemplate.inspect(docx(body(p(r("{{a}}".repeat(1_500)) + split.repeat(501))))),
                Reason.TOO_LARGE, DocxTemplateException.DetailKind.LIMIT, "2000");

        // mẫu của người rà soát: 13 KB nén, 290.000 lần {{cac_khoan_phi}} trong một w:t (4,93 MB chữ)
        byte[] probe = docx(body(p(r("{{cac_khoan_phi}}".repeat(290_000)))));
        long started = System.nanoTime();
        assertTimeout(EARLY_REJECTION_LIMIT, () -> assertReason(() -> DocxTemplate.inspect(probe), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "2000"));
        System.out.printf("occurrenceCapRejection (290.000 lần, %d KB nén): %d ms%n", probe.length / 1024,
                (System.nanoTime() - started) / 1_000_000);
    }

    @Test
    void filledTextIsCappedAtTwoMillionUnits() {
        assertThat(DocxTemplate.MAX_FILLED_CHARS).isEqualTo(2_000_000);
        byte[] docx = docx(body(p(r("{{a}}".repeat(2_000)))));
        // 2.000 × 1.000 ký tự = đúng 2.000.000: nhận; thêm một ký tự mỗi chỗ: từ chối
        assertThat(DocxTemplate.fill(docx, Map.of("a", "x".repeat(1_000)))).isNotEmpty();
        assertReason(() -> DocxTemplate.fill(docx, Map.of("a", "x".repeat(1_001))), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "2000000");
        // xuống dòng và tab tính 32: 2.000 × (31 × 32 + 8) = 2.000.000
        assertThat(DocxTemplate.fill(docx, Map.of("a", "\n".repeat(30) + "\t" + "x".repeat(8)))).isNotEmpty();
        assertReason(() -> DocxTemplate.fill(docx, Map.of("a", "\n".repeat(31) + "x".repeat(9))), Reason.TOO_LARGE,
                DocxTemplateException.DetailKind.LIMIT, "2000000");
        // \r\n tính như một xuống dòng
        assertThat(DocxTemplate.fill(docx, Map.of("a", "\r\n".repeat(31) + "x".repeat(8)))).isNotEmpty();
        // soát mẫu không đụng tới giới hạn này (chỉ tính lúc điền, theo giá trị)
        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a");
    }

    static String footnotes(String content) {
        return DECL + "<w:footnotes " + NS + "><w:footnote w:id=\"1\">" + content + "</w:footnote></w:footnotes>";
    }

    @Test
    void placeholderInPartThatIsNotFilledIsRejected() {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("word/footnotes.xml", footnotes(p(r("Ghi chú {{ten_khach}}"))));
        parts.put("word/endnotes.xml", DECL + "<w:endnotes " + NS + "><w:endnote w:id=\"1\">" + p(r("{{a}}"))
                + "</w:endnote></w:endnotes>");
        parts.put("word/comments.xml", DECL + "<w:comments " + NS + "><w:comment w:id=\"0\">" + p(r("{{ Ten_Khach }}"))
                + "</w:comment></w:comments>");
        parts.put("word/glossary/document.xml", DECL + "<w:glossaryDocument " + NS + "><w:docParts><w:docPart>"
                + "<w:docPartBody>" + p(r("{{a}}")) + "</w:docPartBody></w:docPart></w:docParts></w:glossaryDocument>");
        parts.put("docProps/core.xml", DECL + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/"
                + "2006/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Hợp đồng "
                + "{{ten_khach}}</dc:title></cp:coreProperties>");
        // tách qua hai đoạn chữ trong chú thích
        parts.put("word/footnotes.xml#split", footnotes(p(r("{{ten_") + r("khach}}"))));
        // tách qua tham chiếu ký tự: bộ đọc gọi characters() nhiều lần
        parts.put("word/footnotes.xml#ref", footnotes(p(r("{{ten&#95;kh&#x61;ch}}"))));
        // lỗi gõ cũng là dạng chỗ điền
        parts.put("word/footnotes.xml#typo", footnotes(p(r("{{ten_khach}"))));
        for (var entry : parts.entrySet()) {
            String name = entry.getKey().split("#")[0];
            byte[] docx = withPart(name, entry.getValue());
            assertReason(() -> DocxTemplate.inspect(docx), Reason.UNFILLABLE_PLACEHOLDER,
                    DocxTemplateException.DetailKind.ENTRY, name);
            assertReason(() -> DocxTemplate.fill(docx, Map.of("a", "A", "ten_khach", "B")), Reason.UNFILLABLE_PLACEHOLDER);
        }
        // chỗ điền nằm vắt qua ranh giới bộ đệm của bộ đọc (chữ dài, chỗ điền ở nhiều vị trí)
        for (int pad = 8_170; pad < 8_200; pad++) {
            byte[] docx = withPart("word/footnotes.xml", footnotes(p(r("x".repeat(pad) + "{{a}}"))));
            assertReason(() -> DocxTemplate.inspect(docx), Reason.UNFILLABLE_PLACEHOLDER);
        }
        for (int pad = 16_370; pad < 16_390; pad++) {
            byte[] docx = withPart("word/footnotes.xml", footnotes(p(r("x".repeat(pad) + "{{a}}"))));
            assertReason(() -> DocxTemplate.inspect(docx), Reason.UNFILLABLE_PLACEHOLDER);
        }
        // chú thích có chữ thường, ngoặc lẻ: nhận
        assertThat(DocxTemplate.placeholders(withPart("word/footnotes.xml", footnotes(p(r("Điều 1: ký hiệu {{ mở, "
                + "{x} và }} đóng đứng lẻ")))))).containsExactly("a");
        // chữ rất dài không có chỗ điền trong phần không tìm: không giữ hết trong bộ nhớ, vẫn nhận
        assertThat(DocxTemplate.placeholders(withPart("word/footnotes.xml", footnotes(p(r("{ x } ".repeat(500_000)))))))
                .containsExactly("a");
    }

    @Test
    void placeholderWhereTheWalkerCannotFillIsRejected() {
        String math = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\"";
        String separate = "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>";
        Map<String, String> cases = new LinkedHashMap<>();
        // công thức (Office Math): bộ duyệt đoạn không đi vào m:oMath
        cases.put("<w:p><m:oMath " + math + "><m:r><m:t>{{tien_thue}}</m:t></m:r></m:oMath></w:p>", "oMath");
        cases.put("<w:p><m:oMath " + math + "><m:r><m:t>{{tien_</m:t></m:r><m:r><m:t>thue}}</m:t></m:r></m:oMath></w:p>",
                "oMath");
        // mã trường: QUOTE "{{ten_khach}}" (kể cả tách qua hai w:instrText), w:fldSimple, mã đã xóa
        cases.put("<w:p>" + field("QUOTE \"{{ten_khach}}\"") + separate + r("x") + END + "</w:p>", "instrText");
        cases.put("<w:p>" + field("QUOTE \"{{ten_") + "<w:r><w:instrText>khach}}\"</w:instrText></w:r>" + separate + r("x")
                + END + "</w:p>", "instrText");
        cases.put("<w:p><w:fldSimple w:instr=\" QUOTE &quot;{{ten_khach}}&quot; \">" + r("x") + "</w:fldSimple></w:p>",
                "instrText");
        cases.put("<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:del w:id=\"1\" w:author=\"x\"><w:r>"
                + "<w:delInstrText xml:space=\"preserve\"> QUOTE \"{{a}}\" </w:delInstrText></w:r></w:del>" + separate + r("x")
                + END + "</w:p>", "instrText");
        // w:t nằm ngoài mọi w:p
        cases.put("<w:r><w:t>{{ten_khach}}</w:t></w:r>", "t");
        for (var c : cases.entrySet()) {
            byte[] inBody = docx(body(c.getKey() + p(r("{{a}}"))));
            assertReason(() -> DocxTemplate.inspect(inBody), Reason.UNFILLABLE_PLACEHOLDER,
                    DocxTemplateException.DetailKind.ELEMENT, c.getValue());
            assertReason(() -> DocxTemplate.fill(inBody, Map.of("a", "A", "ten_khach", "B", "tien_thue", "C")),
                    Reason.UNFILLABLE_PLACEHOLDER);
            byte[] inHeader = docx(body(p(r("{{a}}"))), hdr(c.getKey()), ftr(p(r("Chân trang"))));
            assertReason(() -> DocxTemplate.inspect(inHeader), Reason.UNFILLABLE_PLACEHOLDER,
                    DocxTemplateException.DetailKind.ELEMENT, c.getValue());
        }
        // công thức và mã trường không có chỗ điền: nhận
        assertThat(DocxTemplate.placeholders(docx(body("<w:p><m:oMath " + math + "><m:r><m:t>x{y}</m:t></m:r></m:oMath>"
                + "</w:p>" + p(r("{{a}}")))))).containsExactly("a");
        assertThat(DocxTemplate.placeholders(fieldDoc("QUOTE \"x\""))).containsExactly("a");
    }

    @Test
    void headerWithParameterisedContentTypeIsSearchedAndFilled() {
        for (String type : List.of("application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml; charset=utf-8",
                " Application/VND.openxmlformats-officedocument.wordprocessingml.Footer+XML ;x=y")) {
            byte[] docx = withParts("<Override PartName=\"/word/top.xml\" ContentType=\"" + type + "\"/>",
                    List.of(new Part("word/top.xml", hdr(p(r("Số {{so}}"))).getBytes(UTF_8), true)));
            assertThat(DocxTemplate.placeholders(docx)).as(type).containsExactly("a", "so");
            byte[] out = DocxTemplate.fill(docx, Map.of("a", "A", "so", "HĐ-1"));
            assertThat(paragraphs(part(out, "word/top.xml"))).containsExactly("Số HĐ-1");
        }
    }

    @Test
    void textPartRelationshipMustPointToAnXmlPart() {
        String rid = "<Relationship Id=\"rId9\" Type=\"" + REL;
        for (String type : List.of("header", "footer", "footnotes", "endnotes", "comments")) {
            assertReason(() -> DocxTemplate.inspect(withPart("word/_rels/document.xml.rels",
                    rels(rid + type + "\" Target=\"media/image1.png\"/>"))), Reason.NOT_DOCUMENT,
                    DocxTemplateException.DetailKind.ENTRY, "media/image1.png");
        }
        // trỏ tới phần không có trong tệp
        assertReason(() -> DocxTemplate.inspect(withPart("word/_rels/document.xml.rels",
                rels(rid + "header\" Target=\"header9.xml\"/>"))), Reason.NOT_DOCUMENT,
                DocxTemplateException.DetailKind.ENTRY, "header9.xml");
        // phần tên .bin không khai loại XML
        assertReason(() -> DocxTemplate.inspect(withParts("", List.of(new Part("word/f1.bin", hdr(p(r("{{so}}")))
                .getBytes(UTF_8), true), new Part("word/_rels/document.xml.rels", rels(rid + "header\" Target=\"f1.bin\"/>")
                .getBytes(UTF_8), true)))), Reason.NOT_DOCUMENT, DocxTemplateException.DetailKind.ENTRY, "f1.bin");
        // đích tuyệt đối, đích có "../", hoa thường khác: chuẩn hóa rồi tìm; nhận
        for (String target : List.of("/word/header1.xml", "../word/footer1.xml", "Header1.xml", "./footer1.xml")) {
            assertThat(DocxTemplate.placeholders(withPart("word/_rels/document.xml.rels",
                    rels(rid + "header\" Target=\"" + target + "\"/>")))).as(target).containsExactly("a");
        }
        // phần tên .bin khai loại đầu trang: XML theo loại nội dung, nhận
        assertThat(DocxTemplate.placeholders(withParts("<Override PartName=\"/word/f1.bin\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/>",
                List.of(new Part("word/f1.bin", hdr(p(r("{{so}}"))).getBytes(UTF_8), true),
                        new Part("word/_rels/document.xml.rels", rels(rid + "header\" Target=\"f1.bin\"/>").getBytes(UTF_8),
                                true))))).containsExactly("a", "so");
    }

    @Test
    void hyperlinkSwitchMTakesNoArgumentAndUncPathIsATarget() {
        assertThat(DocxTemplate.placeholders(fieldDoc("HYPERLINK \"http://a.vn\" \\m \\o \"tip\""))).containsExactly("a");
        assertThat(DocxTemplate.hyperlinkTargets("HYPERLINK \\m \"file:///C:/x.docx\"")).containsExactly("file:///C:/x.docx");
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("HYPERLINK \\m \"file:///C:/x.docx\"")),
                Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.FIELD, "HYPERLINK");
        assertThat(DocxTemplate.hyperlinkTargets("HYPERLINK \\\\srv\\share\\x.docx")).containsExactly("\\\\srv\\share\\x.docx");
        assertReason(() -> DocxTemplate.placeholders(fieldDoc("HYPERLINK \\\\srv\\share\\x.docx")),
                Reason.EXTERNAL_RELATIONSHIP, DocxTemplateException.DetailKind.FIELD, "HYPERLINK");
    }

    /** Dạng chỗ điền: hai ngoặc, tên, hai ngoặc. */
    static final java.util.regex.Pattern PLACEHOLDER_SHAPE = java.util.regex.Pattern.compile("\\{\\{[a-z0-9_]{1,64}\\}\\}");

    @Test
    void afterFillNoPartContainsAPlaceholder() {
        String v = "xmlns:v=\"urn:schemas-microsoft-com:vml\"";
        String document = body(p(r("Bên thuê: {{ten_khach}}"))
                + p(r("Tách {{ten_") + "<w:proofErr w:type=\"spellStart\"/>" + r("khach}} qua đoạn chữ"))
                + "<w:tbl><w:tr><w:tc>" + p(r("Ô bảng {{o_bang}}")) + "</w:tc></w:tr></w:tbl>"
                + "<w:p><w:r><w:pict><v:shape " + v + "><v:textbox><w:txbxContent>" + p(r("Hộp chữ {{hop_chu}}"))
                + "</w:txbxContent></v:textbox></v:shape></w:pict></w:r></w:p>"
                + "<w:p><w:hyperlink w:anchor=\"x\">" + r("Liên kết {{lien_ket}}") + "</w:hyperlink></w:p>");
        List<Part> parts = new ArrayList<>(List.of(
                new Part("[Content_Types].xml", contentTypes("<Override PartName=\"/word/top.xml\" ContentType=\""
                        + "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml; charset=utf-8\"/>")
                        .getBytes(UTF_8), true),
                new Part("_rels/.rels", rootRels("word/document.xml").getBytes(UTF_8), true),
                new Part("word/document.xml", document.getBytes(UTF_8), true),
                new Part("word/_rels/document.xml.rels", rels("<Relationship Id=\"rId1\" Type=\"" + REL + "header\" "
                        + "Target=\"header1.xml\"/><Relationship Id=\"rId2\" Type=\"" + REL + "footer\" Target=\"footer1.xml\"/>"
                        + "<Relationship Id=\"rId3\" Type=\"" + REL + "header\" Target=\"top.xml\"/>"
                        + "<Relationship Id=\"rId4\" Type=\"" + REL + "footnotes\" Target=\"footnotes.xml\"/>").getBytes(UTF_8),
                        true),
                new Part("word/header1.xml", hdr(p(r("Đầu trang {{dau_trang}}"))).getBytes(UTF_8), true),
                new Part("word/footer1.xml", ftr(p(r("Trang {{chan_trang}}"))).getBytes(UTF_8), true),
                new Part("word/top.xml", hdr(p(r("Đầu trang có tham số {{so}}"))).getBytes(UTF_8), true),
                new Part("word/footnotes.xml", footnotes(p(r("Chú thích không có chỗ điền"))).getBytes(UTF_8), true)));
        byte[] docx = zip(parts);
        Map<String, String> values = new java.util.HashMap<>();
        for (String name : DocxTemplate.placeholders(docx)) {
            values.put(name, "giá trị " + name);
        }
        assertThat(values).containsOnlyKeys("ten_khach", "o_bang", "hop_chu", "lien_ket", "dau_trang", "chan_trang", "so");

        byte[] out = DocxTemplate.fill(docx, values);

        assertValidDocx(out);
        for (var entry : unzip(out).entrySet()) {
            String raw = new String(entry.getValue(), UTF_8);
            assertThat(PLACEHOLDER_SHAPE.matcher(raw).find()).as(entry.getKey()).isFalse();
            assertThat(PLACEHOLDER_SHAPE.matcher(raw.replaceAll("<[^>]*>", "")).find()).as(entry.getKey() + " (chữ)")
                    .isFalse();
        }
        assertThat(paragraphs(part(out, "word/document.xml"))).contains("Tách giá trị ten_khach qua đoạn chữ",
                "Hộp chữ giá trị hop_chu");
    }

    record Part(String name, byte[] data, boolean deflated) {
    }

    static String r(String text) {
        return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
    }

    static String p(String runs) {
        return "<w:p>" + runs + "</w:p>";
    }

    static String body(String content) {
        return DECL + "<w:document " + NS + "><w:body>" + content + "<w:sectPr/></w:body></w:document>";
    }

    static String hdr(String content) {
        return DECL + "<w:hdr " + NS + ">" + content + "</w:hdr>";
    }

    static String ftr(String content) {
        return DECL + "<w:ftr " + NS + ">" + content + "</w:ftr>";
    }

    static String contentTypes(String extra) {
        return DECL + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"png\" ContentType=\"image/png\"/>"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"" + MAIN_TYPE + "\"/>"
                + extra + "</Types>";
    }

    static String rels(String relationships) {
        return DECL + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationships + "</Relationships>";
    }

    static String rootRels(String target) {
        return rels("<Relationship Id=\"rId1\" Type=\"" + REL + "officeDocument\" Target=\"" + target + "\"/>");
    }

    static List<Part> baseParts(String documentXml) {
        return List.of(
                new Part("[Content_Types].xml", contentTypes("").getBytes(UTF_8), true),
                new Part("_rels/.rels", rootRels("word/document.xml").getBytes(UTF_8), true),
                new Part("word/document.xml", documentXml.getBytes(UTF_8), true),
                new Part("word/header1.xml", hdr(p(r("Đầu trang"))).getBytes(UTF_8), true),
                new Part("word/footer1.xml", ftr(p(r("Chân trang"))).getBytes(UTF_8), true),
                new Part("word/media/image1.png", IMAGE, false));
    }

    static byte[] docx(String documentXml) {
        return zip(baseParts(documentXml));
    }

    static byte[] docx(String documentXml, String headerXml, String footerXml) {
        List<Part> parts = new ArrayList<>(baseParts(documentXml));
        parts.set(3, new Part("word/header1.xml", headerXml.getBytes(UTF_8), true));
        parts.set(4, new Part("word/footer1.xml", footerXml.getBytes(UTF_8), true));
        return zip(parts);
    }

    /** Mẫu cơ bản (thân có {{a}}) thêm một phần. */
    static byte[] withPart(String name, String xml) {
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.add(new Part(name, xml.getBytes(UTF_8), true));
        return zip(parts);
    }

    static byte[] zip(List<Part> parts) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, UTF_8)) {
            for (Part part : parts) {
                var entry = new ZipEntry(part.name());
                if (!part.deflated()) {
                    var crc = new CRC32();
                    crc.update(part.data());
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(part.data().length);
                    entry.setCompressedSize(part.data().length);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                zip.write(part.data());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static byte[] randomBytes(int size, long seed) {
        byte[] bytes = new byte[size];
        new Random(seed).nextBytes(bytes);
        return bytes;
    }

    static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    // ---------- đọc tệp ra ----------

    static Map<String, byte[]> unzip(byte[] docx) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx), UTF_8)) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                entries.put(e.getName(), zip.readAllBytes());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return entries;
    }

    static Map<String, Integer> methods(byte[] docx) {
        Map<String, Integer> methods = new LinkedHashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx), UTF_8)) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                methods.put(e.getName(), e.getMethod());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return methods;
    }

    static byte[] part(byte[] docx, String name) {
        byte[] data = unzip(docx).get(name);
        assertThat(data).as(name).isNotNull();
        return data;
    }

    static Document parse(byte[] xml) {
        try {
            var factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new AssertionError("XML không phân tích được: " + e.getMessage(), e);
        }
    }

    static List<Element> elements(Node root, String localName) {
        NodeList list = root instanceof Document d ? d.getElementsByTagNameNS(W, localName)
                : ((Element) root).getElementsByTagNameNS(W, localName);
        List<Element> out = new ArrayList<>();
        for (int i = 0; i < list.getLength(); i++) {
            out.add((Element) list.item(i));
        }
        return out;
    }

    static String text(Element run) {
        var sb = new StringBuilder();
        for (Element t : elements(run, "t")) {
            sb.append(t.getTextContent());
        }
        return sb.toString();
    }

    static List<String> paragraphs(byte[] xml) {
        return paragraphs(parse(xml));
    }

    /** Chữ hiển thị của từng đoạn (w:br thành xuống dòng, w:tab thành tab), theo thứ tự tài liệu. */
    static List<String> paragraphs(Document doc) {
        List<String> out = new ArrayList<>();
        for (Element p : elements(doc, "p")) {
            var sb = new StringBuilder();
            collect(p, sb);
            out.add(sb.toString());
        }
        return out;
    }

    static void collect(Node node, StringBuilder sb) {
        for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (!(c instanceof Element e)) {
                continue;
            }
            if (W.equals(e.getNamespaceURI())) {
                switch (e.getLocalName()) {
                    case "t" -> sb.append(e.getTextContent());
                    case "br" -> sb.append('\n');
                    case "tab" -> sb.append('\t');
                    case "p", "instrText", "del", "moveFrom", "drawing", "pict" -> { }
                    default -> collect(e, sb);
                }
            } else if (!"AlternateContent".equals(e.getLocalName())) {
                collect(e, sb);
            }
        }
    }

    /**
     * Kiểm cấu trúc: zip đọc lại được theo tiêu đề cục bộ và theo thư mục trung tâm ({@link ZipFile} kiểm kích thước
     * và CRC), hai cách đọc ra cùng nội dung; mọi phần XML phân tích lại được; không mục nào dùng data descriptor (cờ
     * bit 3) hay zip64; tiêu đề cục bộ nối tiếp nhau tới thư mục trung tâm.
     */
    static void assertValidDocx(byte[] docx) {
        Map<String, byte[]> entries = unzip(docx);
        assertThat(entries.keySet().iterator().next()).isEqualTo("[Content_Types].xml");
        for (var e : entries.entrySet()) {
            if (e.getKey().endsWith(".xml") || e.getKey().endsWith(".rels")) {
                parse(e.getValue());
            }
        }
        try {
            Path file = Files.createTempFile("docx-template-test", ".docx");
            try {
                Files.write(file, docx);
                try (var zipFile = new ZipFile(file.toFile(), UTF_8)) {
                    List<String> names = new ArrayList<>();
                    for (ZipEntry e : Collections.list(zipFile.entries())) {
                        names.add(e.getName());
                        try (var in = zipFile.getInputStream(e)) {
                            assertThat(in.readAllBytes()).as(e.getName()).isEqualTo(entries.get(e.getName()));
                        }
                    }
                    assertThat(names).containsExactlyElementsOf(entries.keySet());
                }
            } finally {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int offset = 0;
        int count = 0;
        while (u32(docx, offset) == 0x04034b50L) {
            int flags = u16(docx, offset + 6);
            assertThat(flags & 0x8).as("data descriptor at entry %d", count).isZero();
            long compressed = u32(docx, offset + 18);
            assertThat(compressed).isNotEqualTo(0xFFFFFFFFL);
            int nameLength = u16(docx, offset + 26);
            int extraLength = u16(docx, offset + 28);
            offset += 30 + nameLength + extraLength + (int) compressed;
            count++;
        }
        assertThat(u32(docx, offset)).as("central directory").isEqualTo(0x02014b50L);
        assertThat(count).isEqualTo(entries.size());
    }

    static int u16(byte[] b, int i) {
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8;
    }

    static long u32(byte[] b, int i) {
        return (u16(b, i) | (long) u16(b, i + 2) << 16) & 0xFFFFFFFFL;
    }

    static void assertReason(ThrowingCallable call, Reason reason, DocxTemplateException.DetailKind kind, String detail) {
        assertReason(call, reason);
        assertThatThrownBy(call).satisfies(e -> {
            assertThat(((DocxTemplateException) e).detailKind()).isEqualTo(kind);
            assertThat(((DocxTemplateException) e).detail()).isEqualTo(detail);
        });
    }

    static void assertReason(ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOf(DocxTemplateException.class)
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(e -> assertThat(((DocxTemplateException) e).reason()).isEqualTo(reason))
                .hasMessageContaining(reason.name());
    }
}
