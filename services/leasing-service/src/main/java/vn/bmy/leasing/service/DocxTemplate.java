package vn.bmy.leasing.service;

import static java.nio.charset.StandardCharsets.UTF_16BE;
import static java.nio.charset.StandardCharsets.UTF_16LE;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.DocxTemplateException.Reason;

/**
 * Tìm và điền chỗ điền {@code {{ten_truong}}} trong tệp DOCX, chỉ dùng {@code java.util.zip} và bộ đọc XML của JDK
 * (kế hoạch 2e, việc 5; Q-49). Lớp thuần, không trạng thái; mọi phương thức an toàn khi gọi song song. Với đầu vào
 * hỏng hay nguy hiểm, chỉ {@link DocxTemplateException} thoát ra.
 *
 * <p><b>Kiểm khi nạp:</b> zip (số mục, tổng dung lượng, tên mục, trùng tên không phân biệt hoa thường), macro, phần
 * chính đúng là tài liệu Word, mọi phần {@code .xml}/{@code .rels} đọc luồng (SAX) một lượt để kiểm cú pháp,
 * {@code DOCTYPE}, quan hệ ra ngoài, nội dung chủ động và mã trường nguy hiểm. Chỉ các phần được tìm chỗ điền
 * ({@code word/document.xml}, {@code word/header*.xml}, {@code word/footer*.xml}; tối đa 5 MB mỗi phần) được đọc
 * thành cây DOM.
 *
 * <p><b>Điền được:</b> chữ của các {@code w:t} liền nhau trong đoạn được nối lại; giữa hai {@code w:t} chỉ được có
 * ranh giới đoạn chữ ({@code w:r}, {@code w:rPr}), dấu lỗi chính tả ({@code w:proofErr}), dấu trang, dấu quyền, dấu
 * vùng chú thích, {@code w:lastRenderedPageBreak}, chữ đã xóa khi theo dõi thay đổi (bỏ qua), vỏ {@code w:hyperlink},
 * {@code w:smartTag}, {@code w:sdt}, {@code w:ins}, {@code w:customXml}... Giá trị ghi vào {@code w:t} chứa "{{",
 * phần còn lại của chỗ điền bị xóa khỏi các {@code w:t} sau; chữ ngoài chỗ điền giữ nguyên đoạn chữ và định dạng.
 *
 * <p><b>Báo, không điền:</b> chỗ điền vắt qua phần tử khác ({@code w:tab}, {@code w:br}, {@code w:cr},
 * {@code w:sym}, mã trường, ranh giới {@code w:fldSimple}, hình vẽ, phần tử ngoài không gian tên WordprocessingML...)
 * hoặc nằm trong phần tử không được duyệt ({@code mc:AlternateContent} ở mức đoạn, {@code w:ruby}...): nằm trong
 * {@link Inspection#unfillable()}. Chữ dạng {@code {{...}}} không phải tên hợp lệ: {@link Inspection#malformed()}.
 * {@link #fill} từ chối mẫu có một trong hai loại này.
 */
public final class DocxTemplate {

    /** Số mục tối đa của zip. */
    public static final int MAX_ENTRIES = 2_000;
    /** Tổng byte tối đa sau giải nén (đếm khi đọc, không tin kích thước khai báo). */
    public static final long MAX_UNCOMPRESSED_BYTES = 20L * 1024 * 1024;
    /** Byte tối đa của một phần được đọc thành cây DOM. */
    public static final int MAX_SEARCHED_PART_BYTES = 5 * 1024 * 1024;
    /** Số tầng phần tử tối đa của một phần XML. */
    public static final int MAX_ELEMENT_DEPTH = 100;

    private static final String MAIN_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z0-9_]+)\\}\\}");
    private static final Pattern BRACED = Pattern.compile("\\{\\{([^{}]{1,64})\\}\\}");
    private static final Pattern VALID_NAME = Pattern.compile("[a-z0-9_]+");
    private static final Pattern TEXT_PART = Pattern.compile("word/(document|header[^/]*|footer[^/]*)\\.xml");
    private static final String W_TRANSITIONAL = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String W_STRICT = "http://purl.oclc.org/ooxml/wordprocessingml/main";
    private static final Set<String> ACTIVE_RELATIONSHIPS = Set.of("oleobject", "package", "control", "afchunk");
    private static final Set<String> DANGEROUS_FIELDS = Set.of("DDE", "DDEAUTO", "INCLUDEPICTURE", "INCLUDETEXT", "IMPORT");

    /** Bỏ qua cả cây con: định dạng, dấu mốc không hiện chữ, chữ đã xóa. */
    private static final Set<String> IGNORED = Set.of(
            "rPr", "pPr", "sdtPr", "sdtEndPr", "proofErr", "bookmarkStart", "bookmarkEnd", "lastRenderedPageBreak",
            "permStart", "permEnd", "commentRangeStart", "commentRangeEnd", "moveFromRangeStart", "moveFromRangeEnd",
            "moveToRangeStart", "moveToRangeEnd", "del", "moveFrom");
    /** Vỏ trong suốt: đi vào trong, không tạo ranh giới. */
    private static final Set<String> CONTAINERS = Set.of(
            "r", "hyperlink", "smartTag", "sdt", "sdtContent", "ins", "moveTo", "customXml", "dir", "bdo");

    private DocxTemplate() {
    }

    /**
     * Kết quả soát mẫu, mỗi tập xếp theo thứ tự chữ: mọi tên chỗ điền; tên có ít nhất một chỗ không điền được; và chữ
     * nguyên văn dạng {@code {{...}}} không phải tên hợp lệ (ví dụ {@code {{ ten_khach }}}, {@code {{Ten}}}).
     */
    public record Inspection(Set<String> placeholders, Set<String> unfillable, Set<String> malformed) {
    }

    /** Tên mọi chỗ điền (không trùng, xếp theo tên). Ném {@link DocxTemplateException} nếu tệp bị từ chối. */
    public static Set<String> placeholders(byte[] docx) {
        return inspect(docx).placeholders();
    }

    /** Tên các chỗ điền nằm ở chỗ bộ điền không xử lý được (xem mô tả lớp); mẫu tốt thì rỗng. */
    public static Set<String> unfillablePlaceholders(byte[] docx) {
        return inspect(docx).unfillable();
    }

    /** Kiểm an toàn và soát chỗ điền trong một lần đọc. */
    public static Inspection inspect(byte[] docx) {
        return load(docx).inspection();
    }

    /**
     * Điền mọi chỗ điền. Mẫu có chỗ điền không điền được hoặc sai dạng: {@link DocxTemplateException}
     * {@code UNFILLABLE_PLACEHOLDER} nêu tên (không bao giờ ra hợp đồng điền dở). Thiếu giá trị (hoặc {@code null}):
     * {@link IllegalArgumentException} nêu tên; giá trị thừa bị bỏ qua. {@code \n} (và {@code \r\n}) thành
     * {@code w:br}, {@code \t} thành {@code w:tab}; ký tự XML không cho phép thì {@link IllegalArgumentException}.
     * Mục zip khác và phần XML không có chỗ điền được chép nguyên nội dung, giữ thứ tự, tên và cách nén.
     */
    public static byte[] fill(byte[] docx, Map<String, String> values) {
        Template template = load(docx);
        Inspection inspection = template.inspection();
        if (!inspection.unfillable().isEmpty() || !inspection.malformed().isEmpty()) {
            List<String> problems = new ArrayList<>();
            if (!inspection.unfillable().isEmpty()) {
                problems.add("chỗ điền không điền được (gõ lại liền một mạch, không chen tab, xuống dòng hay trường): "
                        + String.join(", ", inspection.unfillable().stream().map(n -> "{{" + n + "}}").toList()));
            }
            if (!inspection.malformed().isEmpty()) {
                problems.add("chỗ điền sai dạng (chỉ chữ thường, số, gạch dưới): " + String.join(", ", inspection.malformed()));
            }
            throw new DocxTemplateException(Reason.UNFILLABLE_PLACEHOLDER, String.join("; ", problems));
        }
        Set<String> missing = new TreeSet<>();
        for (String name : inspection.placeholders()) {
            if (values.get(name) == null) {
                missing.add(name);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Thiếu giá trị cho chỗ điền: "
                    + String.join(", ", missing.stream().map(n -> "{{" + n + "}}").toList()));
        }
        Map<String, List<Object>> pieces = new HashMap<>();
        for (String name : inspection.placeholders()) {
            pieces.put(name, pieces(name, values.get(name)));
        }
        Map<String, TextPart> partsByName = new HashMap<>();
        for (TextPart part : template.textParts()) {
            partsByName.put(part.name(), part);
        }
        List<RawEntry> out = new ArrayList<>(template.entries().size());
        for (RawEntry entry : template.entries()) {
            TextPart part = partsByName.get(entry.name());
            boolean changed = false;
            if (part != null) {
                for (Paragraph paragraph : part.paragraphs()) {
                    changed |= paragraph.fill(pieces);
                }
            }
            out.add(changed ? new RawEntry(entry.name(), entry.method(), entry.time(), serialize(part.document(), entry.data()))
                    : entry);
        }
        return writeZip(out);
    }

    // ---------- nạp ----------

    private record RawEntry(String name, int method, long time, byte[] data) {

        String lower() {
            return name.toLowerCase(Locale.ROOT);
        }
    }

    private record TextPart(String name, Document document, List<Paragraph> paragraphs) {
    }

    private record Template(List<RawEntry> entries, List<TextPart> textParts) {

        Inspection inspection() {
            Set<String> names = new TreeSet<>();
            Set<String> unfillable = new TreeSet<>();
            Set<String> malformed = new TreeSet<>();
            for (TextPart part : textParts) {
                for (Paragraph paragraph : part.paragraphs()) {
                    for (Occurrence o : paragraph.occurrences()) {
                        names.add(o.name());
                        if (!o.fillable()) {
                            unfillable.add(o.name());
                        }
                    }
                    malformed.addAll(paragraph.malformed());
                }
            }
            return new Inspection(Collections.unmodifiableSet(names), Collections.unmodifiableSet(unfillable),
                    Collections.unmodifiableSet(malformed));
        }
    }

    private static Template load(byte[] docx) {
        List<RawEntry> entries = readZip(docx);
        Map<String, RawEntry> byLower = new LinkedHashMap<>();
        for (RawEntry e : entries) {
            byLower.put(e.lower(), e);
        }
        for (RawEntry e : entries) {
            if (e.lower().endsWith("vbaproject.bin") || e.lower().endsWith("vbadata.xml")) {
                throw new DocxTemplateException(Reason.MACRO_ENABLED, "tệp có macro (" + e.name() + ")");
            }
        }
        RawEntry typesEntry = byLower.get("[content_types].xml");
        if (typesEntry != null) {
            String types = new String(typesEntry.data(), UTF_8).toLowerCase(Locale.ROOT);
            if (types.contains("macroenabled") || types.contains("vbaproject")) {
                throw new DocxTemplateException(Reason.MACRO_ENABLED, "loại nội dung có macro");
            }
        }
        if (!byLower.containsKey("word/document.xml")) {
            throw new DocxTemplateException(Reason.MISSING_DOCUMENT, "không có word/document.xml");
        }

        // một lượt đọc luồng mọi phần XML: cú pháp, DOCTYPE, quan hệ, loại nội dung, mã trường
        SAXParserFactory saxFactory = newSaxFactory();
        ContentTypes contentTypes = null;
        List<Relationship> rootRelationships = null;
        for (RawEntry e : entries) {
            String lower = e.lower();
            if (!lower.endsWith(".xml") && !lower.endsWith(".rels")) {
                continue;
            }
            if (TEXT_PART.matcher(lower).matches() && e.data().length > MAX_SEARCHED_PART_BYTES) {
                throw new DocxTemplateException(Reason.TOO_LARGE, e.name() + " quá 5 MB");
            }
            PartScanner scanner = new PartScanner(lower.endsWith(".rels"), lower.equals("[content_types].xml"));
            scan(saxFactory, e, scanner);
            for (String field : scanner.fields) {
                String name = fieldName(field);
                if (DANGEROUS_FIELDS.contains(name)) {
                    throw new DocxTemplateException(Reason.ACTIVE_CONTENT, e.name() + " có trường " + name);
                }
            }
            for (Relationship rel : scanner.relationships) {
                checkRelationship(e.name(), rel);
            }
            if (scanner.contentTypes != null) {
                for (String type : scanner.contentTypes.all()) {
                    String t = type.toLowerCase(Locale.ROOT);
                    if (t.contains("oleobject") || t.contains("activex")) {
                        throw new DocxTemplateException(Reason.ACTIVE_CONTENT, "loại nội dung " + type);
                    }
                }
                contentTypes = scanner.contentTypes;
            }
            if (lower.equals("_rels/.rels")) {
                rootRelationships = scanner.relationships;
            }
        }
        checkMainDocument(rootRelationships, contentTypes);

        DocumentBuilderFactory domFactory = newDomFactory();
        List<TextPart> textParts = new ArrayList<>();
        for (RawEntry e : entries) {
            if (!TEXT_PART.matcher(e.lower()).matches()) {
                continue;
            }
            Document document = parse(domFactory, e);
            String encoding = document.getInputEncoding();
            if (encoding != null && !encoding.equalsIgnoreCase("UTF-8")) {
                throw new DocxTemplateException(Reason.UNSUPPORTED_ENCODING, e.name() + " mã hóa " + encoding);
            }
            textParts.add(new TextPart(e.name(), document, paragraphs(document)));
        }
        return new Template(entries, textParts);
    }

    private static List<RawEntry> readZip(byte[] docx) {
        if (docx == null || docx.length == 0) {
            throw new DocxTemplateException(Reason.NOT_ZIP, "tệp rỗng");
        }
        List<RawEntry> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        byte[] buffer = new byte[16 * 1024];
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx), UTF_8)) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                if (entries.size() >= MAX_ENTRIES) {
                    throw new DocxTemplateException(Reason.TOO_MANY_ENTRIES, "quá " + MAX_ENTRIES + " mục");
                }
                checkName(e.getName());
                if (!names.add(e.getName().toLowerCase(Locale.ROOT))) {
                    throw new DocxTemplateException(Reason.DUPLICATE_ENTRY, "mục trùng tên " + e.getName());
                }
                var data = new ByteArrayOutputStream();
                for (int n; (n = zip.read(buffer)) > 0;) {
                    total += n;
                    if (total > MAX_UNCOMPRESSED_BYTES) {
                        throw new DocxTemplateException(Reason.TOO_LARGE, "quá 20 MB sau giải nén");
                    }
                    data.write(buffer, 0, n);
                }
                entries.add(new RawEntry(e.getName(), e.getMethod(), e.getTime(), data.toByteArray()));
            }
        } catch (DocxTemplateException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new DocxTemplateException(Reason.NOT_ZIP, "không đọc được tệp zip", e);
        }
        if (entries.isEmpty()) {
            throw new DocxTemplateException(Reason.NOT_ZIP, "không phải tệp zip");
        }
        return entries;
    }

    private static void checkName(String name) {
        boolean unsafe = name.isEmpty() || name.startsWith("/") || name.startsWith("\\")
                || (name.length() >= 2 && name.charAt(1) == ':')
                || name.chars().anyMatch(c -> c < 0x20);
        for (String segment : name.split("[/\\\\]", -1)) {
            unsafe |= segment.equals("..");
        }
        if (unsafe) {
            throw new DocxTemplateException(Reason.UNSAFE_ENTRY_NAME, "tên mục không an toàn: " + name);
        }
    }

    private static void checkRelationship(String part, Relationship rel) {
        String type = rel.type() == null ? "" : rel.type();
        String last = type.substring(type.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if ("External".equalsIgnoreCase(rel.targetMode()) && !last.equals("hyperlink")) {
            throw new DocxTemplateException(Reason.EXTERNAL_RELATIONSHIP,
                    part + " có quan hệ ra ngoài loại " + type.substring(type.lastIndexOf('/') + 1));
        }
        if (ACTIVE_RELATIONSHIPS.contains(last)) {
            throw new DocxTemplateException(Reason.ACTIVE_CONTENT,
                    part + " có quan hệ " + type.substring(type.lastIndexOf('/') + 1));
        }
    }

    /** Phần chính phải là {@code word/document.xml} với loại nội dung của tài liệu Word (không phải mẫu .dotx). */
    private static void checkMainDocument(List<Relationship> rootRelationships, ContentTypes contentTypes) {
        boolean pointsToDocument = rootRelationships != null && rootRelationships.stream().anyMatch(rel -> {
            String type = rel.type() == null ? "" : rel.type();
            String target = rel.target() == null ? "" : rel.target();
            while (target.startsWith("/")) {
                target = target.substring(1);
            }
            return type.endsWith("/officeDocument") && !"External".equalsIgnoreCase(rel.targetMode())
                    && target.equalsIgnoreCase("word/document.xml");
        });
        if (!pointsToDocument) {
            throw new DocxTemplateException(Reason.NOT_DOCUMENT, "_rels/.rels không trỏ phần chính tới word/document.xml");
        }
        String type = contentTypes == null ? null : contentTypes.resolve("/word/document.xml");
        if (type == null || !type.trim().equalsIgnoreCase(MAIN_CONTENT_TYPE)) {
            throw new DocxTemplateException(Reason.NOT_DOCUMENT, "word/document.xml có loại nội dung " + type);
        }
    }

    // ---------- đọc luồng (SAX) ----------

    private record Relationship(String type, String target, String targetMode) {
    }

    private static final class ContentTypes {

        private final Map<String, String> defaults = new HashMap<>();
        private final Map<String, String> overrides = new HashMap<>();

        String resolve(String partName) {
            String override = overrides.get(partName.toLowerCase(Locale.ROOT));
            if (override != null) {
                return override;
            }
            int dot = partName.lastIndexOf('.');
            return dot < 0 ? null : defaults.get(partName.substring(dot + 1).toLowerCase(Locale.ROOT));
        }

        List<String> all() {
            List<String> all = new ArrayList<>(defaults.values());
            all.addAll(overrides.values());
            return all;
        }
    }

    /** Gom quan hệ, loại nội dung và mã trường của một phần XML trong một lượt đọc luồng. */
    private static final class PartScanner extends DefaultHandler {

        final List<Relationship> relationships = new ArrayList<>();
        final ContentTypes contentTypes;
        final List<String> fields = new ArrayList<>();
        private final boolean rels;
        /** Trường đang mở (lồng được): mã trường gom từ các {@code w:instrText}; phần tử thứ hai đánh dấu đã xét. */
        private final Deque<StringBuilder> openFields = new ArrayDeque<>();
        private final Deque<Boolean> evaluated = new ArrayDeque<>();
        private StringBuilder instrText;

        PartScanner(boolean rels, boolean contentTypes) {
            this.rels = rels;
            this.contentTypes = contentTypes ? new ContentTypes() : null;
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) {
            if (rels && localName.equals("Relationship")) {
                relationships.add(new Relationship(attributes.getValue("Type"), attributes.getValue("Target"),
                        attributes.getValue("TargetMode")));
            } else if (contentTypes != null && localName.equals("Default")) {
                put(contentTypes.defaults, attributes.getValue("Extension"), attributes.getValue("ContentType"));
            } else if (contentTypes != null && localName.equals("Override")) {
                put(contentTypes.overrides, attributes.getValue("PartName"), attributes.getValue("ContentType"));
            } else if (W_TRANSITIONAL.equals(uri) || W_STRICT.equals(uri)) {
                switch (localName) {
                    case "fldSimple" -> {
                        String instr = attributes.getValue(uri, "instr");
                        if (instr != null) {
                            fields.add(instr);
                        }
                    }
                    case "fldChar" -> {
                        String kind = attributes.getValue(uri, "fldCharType");
                        if ("begin".equals(kind)) {
                            openFields.push(new StringBuilder());
                            evaluated.push(false);
                        } else if ("separate".equals(kind) && !openFields.isEmpty()) {
                            evaluateTop();
                        } else if ("end".equals(kind) && !openFields.isEmpty()) {
                            evaluateTop();
                            openFields.pop();
                            evaluated.pop();
                        }
                    }
                    case "instrText" -> instrText = new StringBuilder();
                    default -> {
                    }
                }
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (instrText != null) {
                instrText.append(ch, start, length);
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            if (instrText != null && localName.equals("instrText") && (W_TRANSITIONAL.equals(uri) || W_STRICT.equals(uri))) {
                if (openFields.isEmpty()) {
                    fields.add(instrText.toString());
                } else {
                    openFields.peek().append(instrText);
                }
                instrText = null;
            }
        }

        @Override
        public void endDocument() {
            while (!openFields.isEmpty()) {
                evaluateTop();
                openFields.pop();
                evaluated.pop();
            }
        }

        private void evaluateTop() {
            if (!evaluated.peek()) {
                fields.add(openFields.peek().toString());
                evaluated.pop();
                evaluated.push(true);
            }
        }

        private static void put(Map<String, String> map, String key, String value) {
            if (key != null && value != null) {
                map.put(key.toLowerCase(Locale.ROOT), value);
            }
        }
    }

    /** Tên trường: chữ đầu tiên sau khoảng trắng, viết hoa ({@code " ddeauto c:\x"} → {@code DDEAUTO}). */
    private static String fieldName(String code) {
        String s = code.strip();
        int end = 0;
        while (end < s.length() && !Character.isWhitespace(s.charAt(end)) && s.charAt(end) != '\\' && s.charAt(end) != '"') {
            end++;
        }
        return s.substring(0, end).toUpperCase(Locale.ROOT);
    }

    private static SAXParserFactory newSaxFactory() {
        try {
            SAXParserFactory factory = SAXParserFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setValidating(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            return factory;
        } catch (ParserConfigurationException | SAXException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void scan(SAXParserFactory factory, RawEntry entry, PartScanner scanner) {
        try {
            SAXParser parser = factory.newSAXParser();
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            parser.setProperty("jdk.xml.maxElementDepth", String.valueOf(MAX_ELEMENT_DEPTH));
            parser.setProperty("jdk.xml.elementAttributeLimit", "10000");
            var reader = parser.getXMLReader();
            reader.setContentHandler(scanner);
            reader.setErrorHandler(STRICT_ERRORS);
            reader.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("không tải thực thể ngoài");
            });
            reader.parse(new InputSource(new ByteArrayInputStream(entry.data())));
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        } catch (SAXException e) {
            throw xmlError(entry, e);
        } catch (IOException | RuntimeException e) {
            throw new DocxTemplateException(Reason.INVALID_XML, entry.name() + " không đọc được", e);
        }
    }

    // ---------- cây DOM ----------

    private static final ErrorHandler STRICT_ERRORS = new ErrorHandler() {
        @Override
        public void warning(SAXParseException e) {
        }

        @Override
        public void error(SAXParseException e) throws SAXException {
            throw e;
        }

        @Override
        public void fatalError(SAXParseException e) throws SAXException {
            throw e;
        }
    };

    private static DocumentBuilderFactory newDomFactory() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setAttribute("jdk.xml.maxElementDepth", String.valueOf(MAX_ELEMENT_DEPTH));
            factory.setAttribute("jdk.xml.elementAttributeLimit", "10000");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mỗi phần một bộ đọc mới, nên bộ báo lỗi và bộ giải thực thể luôn là của mình (không {@code reset()}). */
    private static Document parse(DocumentBuilderFactory factory, RawEntry entry) {
        try {
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(STRICT_ERRORS);
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("không tải thực thể ngoài");
            });
            return builder.parse(new ByteArrayInputStream(entry.data()));
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        } catch (SAXException e) {
            throw xmlError(entry, e);
        } catch (IOException | RuntimeException e) {
            throw new DocxTemplateException(Reason.INVALID_XML, entry.name() + " không đọc được", e);
        }
    }

    private static DocxTemplateException xmlError(RawEntry entry, SAXException e) {
        byte[] d = entry.data();
        boolean doctype = new String(d, UTF_8).contains("<!DOCTYPE") || new String(d, UTF_16LE).contains("<!DOCTYPE")
                || new String(d, UTF_16BE).contains("<!DOCTYPE");
        return doctype
                ? new DocxTemplateException(Reason.DOCTYPE, entry.name() + " có DOCTYPE", e)
                : new DocxTemplateException(Reason.INVALID_XML, entry.name() + " hỏng: " + e.getMessage(), e);
    }

    /**
     * Ghi lại phần XML: giữ nguyên byte khai báo {@code <?xml ...?>} (kể cả {@code standalone}), BOM và khoảng trắng
     * sau nó; thân do bộ biến đổi của JDK ghi ra (UTF-8, không thụt dòng), khai báo không gian tên giữ như cũ.
     */
    private static byte[] serialize(Document document, byte[] original) {
        int prefixEnd = 0;
        if (original.length >= 3 && (original[0] & 0xff) == 0xEF && (original[1] & 0xff) == 0xBB
                && (original[2] & 0xff) == 0xBF) {
            prefixEnd = 3;
        }
        if (startsWith(original, prefixEnd, "<?xml")) {
            int end = indexOf(original, prefixEnd, "?>");
            if (end >= 0) {
                prefixEnd = end + 2;
                while (prefixEnd < original.length && (original[prefixEnd] == ' ' || original[prefixEnd] == '\t'
                        || original[prefixEnd] == '\r' || original[prefixEnd] == '\n')) {
                    prefixEnd++;
                }
            }
        }
        try {
            TransformerFactory factory = TransformerFactory.newDefaultInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.METHOD, "xml");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            var out = new ByteArrayOutputStream(original.length + 1024);
            out.write(original, 0, prefixEnd);
            transformer.transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException e) {
            throw new IllegalStateException("Không ghi lại được XML của mẫu", e);
        }
    }

    private static boolean startsWith(byte[] data, int from, String ascii) {
        if (data.length - from < ascii.length()) {
            return false;
        }
        for (int i = 0; i < ascii.length(); i++) {
            if (data[from + i] != ascii.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int indexOf(byte[] data, int from, String ascii) {
        for (int i = from; i <= data.length - ascii.length(); i++) {
            if (startsWith(data, i, ascii)) {
                return i;
            }
        }
        return -1;
    }

    // ---------- đoạn và chỗ điền ----------

    private record Occurrence(String name, int start, int end, boolean fillable) {
    }

    private static boolean isWord(Node node) {
        String ns = node.getNamespaceURI();
        return W_TRANSITIONAL.equals(ns) || W_STRICT.equals(ns);
    }

    private static List<Paragraph> paragraphs(Document document) {
        List<Paragraph> paragraphs = new ArrayList<>();
        for (String ns : List.of(W_TRANSITIONAL, W_STRICT)) {
            NodeList list = document.getElementsByTagNameNS(ns, "p");
            for (int i = 0; i < list.getLength(); i++) {
                paragraphs.add(new Paragraph((Element) list.item(i)));
            }
        }
        return paragraphs;
    }

    /**
     * Một đoạn {@code w:p}: các {@code w:t} đi tới được theo thứ tự (vị trí đầu tăng dần), vị trí ranh giới (tăng dần),
     * chỗ điền tìm thấy (theo vị trí đầu) và chữ sai dạng. Mọi bước tuyến tính theo kích thước đoạn.
     */
    private static final class Paragraph {

        private final List<Element> texts = new ArrayList<>();
        private int[] starts = new int[16];
        private int[] barriers = new int[16];
        private int barrierCount;
        private final StringBuilder joined = new StringBuilder();
        private final List<Occurrence> occurrences = new ArrayList<>();
        private final List<String> malformed = new ArrayList<>();

        Paragraph(Element element) {
            walk(element);
            Matcher m = PLACEHOLDER.matcher(joined);
            while (m.find()) {
                occurrences.add(new Occurrence(m.group(1), m.start(), m.end(), !crossesBarrier(m.start(), m.end())));
            }
            collectMalformed(joined);
            // lưới an toàn: w:t của đoạn này (không nằm trong chữ đã xóa) mà lối duyệt không đi tới
            Set<Node> reached = Collections.newSetFromMap(new IdentityHashMap<>());
            reached.addAll(texts);
            StringBuilder unreached = new StringBuilder();
            NodeList all = element.getElementsByTagNameNS(element.getNamespaceURI(), "t");
            for (int i = 0; i < all.getLength(); i++) {
                Node t = all.item(i);
                if (!reached.contains(t) && belongsToVisibleText(t, element)) {
                    unreached.append(t.getTextContent());
                }
            }
            Matcher u = PLACEHOLDER.matcher(unreached);
            while (u.find()) {
                occurrences.add(new Occurrence(u.group(1), -1, -1, false));
            }
            collectMalformed(unreached);
        }

        List<Occurrence> occurrences() {
            return occurrences;
        }

        List<String> malformed() {
            return malformed;
        }

        private void collectMalformed(CharSequence text) {
            Matcher b = BRACED.matcher(text);
            while (b.find()) {
                if (!VALID_NAME.matcher(b.group(1)).matches()) {
                    malformed.add(b.group());
                }
            }
        }

        /** Có ranh giới nào nằm hẳn bên trong (start, end) không: tìm nhị phân ranh giới đầu tiên lớn hơn start. */
        private boolean crossesBarrier(int start, int end) {
            int lo = 0;
            int hi = barrierCount;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (barriers[mid] <= start) {
                    lo = mid + 1;
                } else {
                    hi = mid;
                }
            }
            return lo < barrierCount && barriers[lo] < end;
        }

        /** {@code t} thuộc đúng đoạn này (đoạn gần nhất) và không nằm trong {@code w:del}/{@code w:moveFrom}. */
        private static boolean belongsToVisibleText(Node t, Element paragraph) {
            for (Node n = t.getParentNode(); n != null; n = n.getParentNode()) {
                if (n.getNodeType() != Node.ELEMENT_NODE || !isWord(n)) {
                    continue;
                }
                String name = n.getLocalName();
                if (name.equals("del") || name.equals("moveFrom")) {
                    return false;
                }
                if (name.equals("p")) {
                    return n == paragraph;
                }
            }
            return false;
        }

        private void addBarrier() {
            if (barrierCount == barriers.length) {
                barriers = Arrays.copyOf(barriers, barrierCount * 2);
            }
            barriers[barrierCount++] = joined.length();
        }

        private void walk(Node parent) {
            for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (c.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                if (!isWord(c)) {
                    addBarrier();
                    continue;
                }
                String name = c.getLocalName();
                if (name.equals("t")) {
                    if (texts.size() == starts.length) {
                        starts = Arrays.copyOf(starts, starts.length * 2);
                    }
                    starts[texts.size()] = joined.length();
                    texts.add((Element) c);
                    joined.append(c.getTextContent());
                } else if (IGNORED.contains(name)) {
                    continue;
                } else if (CONTAINERS.contains(name)) {
                    walk(c);
                } else if (name.equals("fldSimple")) {
                    addBarrier();
                    walk(c);
                    addBarrier();
                } else {
                    addBarrier();
                }
            }
        }

        /**
         * Điền các chỗ điền của đoạn (gọi khi mọi chỗ điền đều điền được); trả {@code true} nếu đã sửa cây DOM. Hai con
         * trỏ trên hai danh sách đã xếp (w:t theo vị trí đầu, chỗ điền theo vị trí đầu, không chồng nhau).
         */
        boolean fill(Map<String, List<Object>> values) {
            if (occurrences.isEmpty()) {
                return false;
            }
            boolean changed = false;
            int first = 0;
            for (int i = 0; i < texts.size(); i++) {
                int ns = starts[i];
                String original = texts.get(i).getTextContent();
                int ne = ns + original.length();
                while (first < occurrences.size() && occurrences.get(first).end() <= ns) {
                    first++;
                }
                List<Object> pieces = null;
                int cursor = ns;
                for (int k = first; k < occurrences.size() && occurrences.get(k).start() < ne; k++) {
                    Occurrence o = occurrences.get(k);
                    if (pieces == null) {
                        pieces = new ArrayList<>();
                    }
                    if (o.start() >= ns) {
                        pieces.add(original.substring(cursor - ns, o.start() - ns));
                        pieces.addAll(values.get(o.name()));
                    }
                    cursor = Math.min(o.end(), ne);
                }
                if (pieces == null) {
                    continue;
                }
                pieces.add(original.substring(cursor - ns));
                apply(texts.get(i), pieces);
                changed = true;
            }
            return changed;
        }

        /** Ghi các mảnh vào {@code w:t}: chữ đầu vào chính nó, mỗi dấu ngắt thành phần tử anh em đi sau, kèm w:t mới. */
        private static void apply(Element t, List<Object> pieces) {
            List<String> segments = new ArrayList<>();
            List<String> markers = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (Object piece : pieces) {
                if (piece instanceof Marker marker) {
                    segments.add(current.toString());
                    markers.add(marker.localName());
                    current.setLength(0);
                } else {
                    current.append((String) piece);
                }
            }
            segments.add(current.toString());
            t.setTextContent(segments.get(0));
            preserveSpace(t);
            Node after = t;
            String prefix = t.getPrefix();
            for (int k = 0; k < markers.size(); k++) {
                Element marker = t.getOwnerDocument().createElementNS(t.getNamespaceURI(), qualified(prefix, markers.get(k)));
                after = insertAfter(after, marker);
                String segment = segments.get(k + 1);
                if (!segment.isEmpty()) {
                    Element text = t.getOwnerDocument().createElementNS(t.getNamespaceURI(), qualified(prefix, "t"));
                    text.setTextContent(segment);
                    preserveSpace(text);
                    after = insertAfter(after, text);
                }
            }
        }

        private static String qualified(String prefix, String localName) {
            return prefix == null || prefix.isEmpty() ? localName : prefix + ":" + localName;
        }

        private static Node insertAfter(Node after, Node node) {
            after.getParentNode().insertBefore(node, after.getNextSibling());
            return node;
        }

        private static void preserveSpace(Element t) {
            t.setAttributeNS(XMLConstants.XML_NS_URI, "xml:space", "preserve");
        }
    }

    /** Dấu ngắt trong giá trị: {@code w:br} cho xuống dòng, {@code w:tab} cho tab. */
    private record Marker(String localName) {
    }

    private static final Marker BREAK = new Marker("br");
    private static final Marker TAB = new Marker("tab");

    /** Tách giá trị thành chữ và dấu ngắt; ký tự XML 1.0 không cho phép thì ném lỗi nêu tên trường. */
    private static List<Object> pieces(String name, String value) {
        String normalized = value.replace("\r\n", "\n").replace('\r', '\n');
        List<Object> pieces = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '\n' || c == '\t') {
                pieces.add(current.toString());
                current.setLength(0);
                pieces.add(c == '\n' ? BREAK : TAB);
                continue;
            }
            boolean valid;
            if (Character.isHighSurrogate(c)) {
                valid = i + 1 < normalized.length() && Character.isLowSurrogate(normalized.charAt(i + 1));
                if (valid) {
                    current.append(c);
                    c = normalized.charAt(++i);
                }
            } else {
                valid = !Character.isLowSurrogate(c) && c >= 0x20 && c != 0xFFFE && c != 0xFFFF;
            }
            if (!valid) {
                throw new IllegalArgumentException("Giá trị của chỗ điền {{" + name + "}} có ký tự không hợp lệ (mã "
                        + (int) c + ")");
            }
            current.append(c);
        }
        pieces.add(current.toString());
        return pieces;
    }

    // ---------- ghi zip ----------

    /**
     * Ghi zip theo đúng thứ tự, tên và cách nén cũ. Kích thước và CRC đặt trước khi ghi (kích thước nén tính trước
     * bằng cùng bộ nén mà {@link ZipOutputStream} dùng), nên không mục nào có data descriptor; dưới 4 GB và 65.535 mục
     * nên không có zip64.
     */
    private static byte[] writeZip(List<RawEntry> entries) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, UTF_8)) {
            for (RawEntry e : entries) {
                var entry = new ZipEntry(e.name());
                if (e.time() != -1) {
                    entry.setTime(e.time());
                }
                var crc = new CRC32();
                crc.update(e.data());
                entry.setSize(e.data().length);
                entry.setCrc(crc.getValue());
                if (e.method() == ZipEntry.STORED) {
                    entry.setMethod(ZipEntry.STORED);
                    entry.setCompressedSize(e.data().length);
                } else {
                    entry.setMethod(ZipEntry.DEFLATED);
                    entry.setCompressedSize(deflatedLength(e.data()));
                }
                zip.putNextEntry(entry);
                zip.write(e.data());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** Độ dài sau nén, theo đúng trình tự gọi của {@link ZipOutputStream} (mức mặc định, không tiêu đề zlib). */
    private static long deflatedLength(byte[] data) {
        var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            byte[] buffer = new byte[8192];
            long length = 0;
            if (data.length > 0) {
                deflater.setInput(data);
                while (!deflater.needsInput()) {
                    length += deflater.deflate(buffer);
                }
            }
            deflater.finish();
            while (!deflater.finished()) {
                length += deflater.deflate(buffer);
            }
            return length;
        } finally {
            deflater.end();
        }
    }
}
