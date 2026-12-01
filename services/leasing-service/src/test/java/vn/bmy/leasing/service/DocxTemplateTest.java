package vn.bmy.leasing.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.DocxTemplateException.Reason;

/**
 * Mẫu thử dựng bằng mã (không có tệp nhị phân trong kho). Tệp ra được kiểm về cấu trúc: đọc lại zip, phân tích lại
 * mọi phần XML, duyệt tiêu đề cục bộ của zip; không mở bằng Word.
 */
class DocxTemplateTest {

    static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\r\n";
    static final String NS = "xmlns:w=\"" + W + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
            + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
            + " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\" mc:Ignorable=\"w14\"";
    static final String CONTENT_TYPES = DECL
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"png\" ContentType=\"image/png\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/word/document.xml\""
            + " ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
            + "</Types>";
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
    void fillsHeaderFooterAndTableCell() {
        String table = "<w:tbl><w:tblPr/><w:tr><w:tc><w:tcPr/>" + p(r("Phòng {{ma_phong}}")) + "</w:tc>"
                + "<w:tc>" + p(r("Giá: {{gia_thue}}")) + "</w:tc></w:tr></w:tbl>";
        // ô chữ (text box) trong hình vẽ: đoạn lồng trong đoạn
        String textBox = "<w:p>" + r("Trước ") + "<w:r><w:drawing><wp:inline xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\">"
                + "<w:txbxContent>" + p(r("Hộp {{ma_phong}}")) + "</w:txbxContent></wp:inline></w:drawing></w:r>"
                + r(" sau") + "</w:p>";
        byte[] docx = docx(body(table + textBox),
                hdr(p(r("Hợp đồng số {{so_hop_dong}}"))),
                ftr(p(r("Trang chân {{so_hop_dong}}"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("gia_thue", "ma_phong", "so_hop_dong");
        byte[] out = DocxTemplate.fill(docx, Map.of("ma_phong", "P.401", "gia_thue", "6.000.000", "so_hop_dong", "HD-2026-007"));

        assertThat(paragraphs(part(out, "word/document.xml")))
                .containsExactly("Phòng P.401", "Giá: 6.000.000", "Trước  sau", "Hộp P.401");
        assertThat(paragraphs(part(out, "word/header1.xml"))).containsExactly("Hợp đồng số HD-2026-007");
        assertThat(paragraphs(part(out, "word/footer1.xml"))).containsExactly("Trang chân HD-2026-007");
        assertValidDocx(out);
    }

    @Test
    void valuesAreXmlEscapedAndKeepDiacritics() {
        String composed = Normalizer.normalize("Nguyễn Thị Ánh & con <1> \"x\" 'y' 😀", Normalizer.Form.NFC);
        String decomposed = Normalizer.normalize("Lê Văn Đức Ưng", Normalizer.Form.NFD);
        assertThat(decomposed).isNotEqualTo(Normalizer.normalize(decomposed, Normalizer.Form.NFC));
        byte[] docx = docx(body(p(r("A: {{a}}")) + p(r("B: {{b}}")) + p(r("Giữ nguyên: Điều 5 & <khoản>".replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")))));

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
                new Part("[Content_Types].xml", CONTENT_TYPES.getBytes(UTF_8), true),
                new Part("_rels/.rels", rels().getBytes(UTF_8), true),
                new Part("word/document.xml", body(p(r("{{a}}"))).getBytes(UTF_8), true),
                new Part("word/header1.xml", header, true),
                new Part("word/media/image1.png", IMAGE, false),
                new Part("docProps/core.xml", (DECL + "<cp:coreProperties xmlns:cp=\"urn:x\">{{khong_phai_cho_dien}}</cp:coreProperties>").getBytes(UTF_8), true)));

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
    void placeholdersListsDistinctNames() {
        byte[] docx = docx(body(p(r("{{b_1}} {{a}} {{b_1}}")) + p(r("{{Hoa}} {{ co_cach }} {mot} {{gach-ngang}} {{}} {{{a}}}"))),
                hdr(p(r("{{c}}"))), ftr(p(r("{{a}}{{d}}"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("a", "b_1", "c", "d");
    }

    // ---------- trường hợp không điền được: báo, không đụng ----------

    @Test
    void placeholderAcrossTabBreakOrFieldIsReportedAndLeftUntouched() {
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
        byte[] out = DocxTemplate.fill(docx, values);
        assertThat(paragraphs(part(out, "word/document.xml")))
                .containsExactly("{{qua_\ttab}}", "{{qua_\nbr}}", "{{qua_1field}}", "Tốt");
        assertValidDocx(out);
    }

    @Test
    void placeholderInsideUnsupportedElementIsReported() {
        String alternate = "<w:p><mc:AlternateContent><mc:Choice Requires=\"w14\">" + r("{{trong_mc}}")
                + "</mc:Choice><mc:Fallback>" + r("{{trong_mc}}") + "</mc:Fallback></mc:AlternateContent></w:p>";
        byte[] docx = docx(body(alternate + p(r("{{ngoai}}"))));

        assertThat(DocxTemplate.placeholders(docx)).containsExactly("ngoai", "trong_mc");
        assertThat(DocxTemplate.unfillablePlaceholders(docx)).containsExactly("trong_mc");
        byte[] out = DocxTemplate.fill(docx, Map.of("ngoai", "N", "trong_mc", "X"));
        assertThat(new String(part(out, "word/document.xml"), UTF_8)).contains("{{trong_mc}}");
    }

    // ---------- an toàn ----------

    @Test
    void rejectsNonZip() {
        assertReason(() -> DocxTemplate.placeholders(randomBytes(300, 7)), Reason.NOT_ZIP);
        assertReason(() -> DocxTemplate.placeholders(new byte[0]), Reason.NOT_ZIP);
        assertReason(() -> DocxTemplate.placeholders(null), Reason.NOT_ZIP);
        byte[] truncated = docx(body(p(r("{{a}}"))));
        assertReason(() -> DocxTemplate.placeholders(java.util.Arrays.copyOf(truncated, 120)), Reason.NOT_ZIP);
        byte[] noDocument = zip(List.of(new Part("[Content_Types].xml", CONTENT_TYPES.getBytes(UTF_8), true)));
        assertReason(() -> DocxTemplate.placeholders(noDocument), Reason.MISSING_DOCUMENT);
    }

    @Test
    void rejectsMacroFile() {
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.add(new Part("word/vbaProject.bin", randomBytes(100, 3), true));
        assertReason(() -> DocxTemplate.fill(zip(parts), Map.of("a", "x")), Reason.MACRO_ENABLED);

        List<Part> macroType = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        macroType.set(0, new Part("[Content_Types].xml", CONTENT_TYPES
                .replace("application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
                        "application/vnd.ms-word.document.macroEnabled.main+xml").getBytes(UTF_8), true));
        assertThat(new String(macroType.get(0).data(), UTF_8)).contains("macroEnabled");
        assertReason(() -> DocxTemplate.placeholders(zip(macroType)), Reason.MACRO_ENABLED);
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
    void rejectsUnsafeEntryNames() {
        for (String name : List.of("../evil.xml", "word/../../evil.xml", "/etc/passwd", "\\evil.xml", "C:/evil.xml", "word\\..\\evil.xml")) {
            List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
            parts.add(new Part(name, new byte[] {1}, true));
            assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.UNSAFE_ENTRY_NAME);
        }
    }

    @Test
    void rejectsDoctype() {
        String doctype = "<?xml version=\"1.0\"?><!DOCTYPE w:document [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<w:document " + NS + "><w:body>" + p(r("&x; {{a}}")) + "</w:body></w:document>";
        assertReason(() -> DocxTemplate.fill(zip(baseParts(doctype)), Map.of("a", "x")), Reason.DOCTYPE);

        // DOCTYPE ở phần khác (không có chỗ điền) cũng bị từ chối
        List<Part> parts = new ArrayList<>(baseParts(body(p(r("{{a}}")))));
        parts.add(new Part("word/styles.xml", "<!DOCTYPE x [<!ENTITY a \"b\">]><x>&a;</x>".getBytes(UTF_8), true));
        assertReason(() -> DocxTemplate.placeholders(zip(parts)), Reason.DOCTYPE);
    }

    @Test
    void rejectsMalformedXml() {
        assertReason(() -> DocxTemplate.placeholders(zip(baseParts(DECL + "<w:document " + NS + "><w:body>"))), Reason.INVALID_XML);
    }

    // ---------- dựng mẫu thử ----------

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

    static String rels() {
        return DECL + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\""
                + " Target=\"word/document.xml\"/></Relationships>";
    }

    static List<Part> baseParts(String documentXml) {
        return List.of(
                new Part("[Content_Types].xml", CONTENT_TYPES.getBytes(UTF_8), true),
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
        parts.set(2, new Part("word/header1.xml", headerXml.getBytes(UTF_8), true));
        parts.set(3, new Part("word/footer1.xml", footerXml.getBytes(UTF_8), true));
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
                    case "p", "instrText" -> { }
                    default -> collect(e, sb);
                }
            } else {
                collect(e, sb);
            }
        }
    }

    /**
     * Kiểm cấu trúc: zip đọc lại được, mọi phần XML phân tích lại được, không có mục dùng data descriptor (cờ bit 3)
     * hay zip64, và tiêu đề cục bộ nối tiếp nhau tới thư mục trung tâm.
     */
    static void assertValidDocx(byte[] docx) {
        Map<String, byte[]> entries = unzip(docx);
        assertThat(entries.keySet().iterator().next()).isEqualTo("[Content_Types].xml");
        for (var e : entries.entrySet()) {
            if (e.getKey().endsWith(".xml") || e.getKey().endsWith(".rels")) {
                parse(e.getValue());
            }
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

    static void assertReason(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, Reason reason) {
        assertThatThrownBy(call)
                .isInstanceOf(DocxTemplateException.class)
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(e -> assertThat(((DocxTemplateException) e).reason()).isEqualTo(reason))
                .hasMessageContaining(reason.name());
    }
}
