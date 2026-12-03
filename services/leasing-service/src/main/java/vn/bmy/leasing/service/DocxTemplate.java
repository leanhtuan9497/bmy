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
import vn.bmy.leasing.exception.DocxTemplateException.DetailKind;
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
 *
 * <p><b>Từ chối ngay khi nạp</b> ({@code UNFILLABLE_PLACEHOLDER}, đợt sửa cuối kế hoạch 2e): dạng chỗ điền (hợp lệ hay
 * sai dạng) nằm ở chỗ bộ điền không bao giờ điền: trong phần XML không được tìm chỗ điền (chú thích cuối trang, cuối
 * tài liệu, nhận xét, khối dựng sẵn, thuộc tính tài liệu...; chi tiết là tên phần), trong công thức {@code m:t}
 * (chi tiết {@code oMath}), trong mã trường {@code w:instrText}/{@code w:delInstrText}/{@code w:fldSimple@w:instr}
 * (chi tiết {@code instrText}), hay trong {@code w:t} nằm ngoài mọi {@code w:p} (chi tiết {@code t}). Quá
 * {@value #MAX_PLACEHOLDERS} chỗ điền: {@code TOO_LARGE}.
 */
public final class DocxTemplate {

    /** Số mục tối đa của zip. */
    public static final int MAX_ENTRIES = 2_000;
    /** Tổng byte tối đa sau giải nén (đếm khi đọc, không tin kích thước khai báo). */
    public static final long MAX_UNCOMPRESSED_BYTES = 20L * 1024 * 1024;
    /** Số tầng phần tử tối đa của một phần XML. */
    public static final int MAX_ELEMENT_DEPTH = 100;

    private static final String MAIN_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z0-9_]{1,64})\\}\\}");
    /** Một cặp ngoặc: dãy dấu mở (từ đầu dãy), chữ không ngoặc, dãy dấu đóng; mọi lượng từ chiếm hữu, tuyến tính. */
    private static final Pattern BRACE_PAIR = Pattern.compile("(?<!\\{)(\\{{2,}+)([^{}]*+)(\\}{2,}+)");
    /** Cặp lồng trong cặp: {@code {{ x {{y}} z }}}. */
    private static final Pattern NESTED_PAIR =
            Pattern.compile("(?<!\\{)\\{\\{[^{}]*+\\{\\{[^{}]*+\\}\\}[^{}]*+\\}\\}(?!\\})");
    private static final Pattern VALID_NAME = Pattern.compile("[a-z0-9_]{1,64}");
    // Lỗi gõ: hai ngoặc mở, tên, một ngoặc đóng ("{{ten_khach}").
    private static final Pattern ONE_CLOSING = Pattern.compile("(?<!\\{)\\{\\{[a-z0-9_]{1,64}\\}(?!\\})");
    // Lỗi gõ: một ngoặc mở, tên, hai ngoặc đóng ("{ten_khach}}").
    private static final Pattern ONE_OPENING = Pattern.compile("(?<!\\{)\\{[a-z0-9_]{1,64}\\}\\}(?!\\})");
    private static final Pattern URI_SCHEME = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]*):");
    private static final Pattern TEXT_PART = Pattern.compile("word/(document|header[^/]*|footer[^/]*)\\.xml");
    private static final String W_TRANSITIONAL = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String W_STRICT = "http://purl.oclc.org/ooxml/wordprocessingml/main";
    private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
    private static final String MATH = "http://schemas.openxmlformats.org/officeDocument/2006/math";
    private static final String MATH_STRICT = "http://purl.oclc.org/ooxml/officeDocument/math";
    /** Quan hệ tới phần chứa chữ của tài liệu: đích phải là một phần XML có trong tệp (được quét). */
    private static final Set<String> TEXT_PART_RELATIONSHIPS = Set.of("header", "footer", "footnotes", "endnotes", "comments");
    private static final Set<String> SEARCHED_CONTENT_TYPES = Set.of(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml");
    private static final Set<String> ACTIVE_RELATIONSHIPS = Set.of("oleobject", "package", "control", "afchunk");
    /** Trường được phép (từ đầu tiên của mã trường, viết hoa); công thức bắt đầu bằng {@code =} cũng được. */
    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "PAGE", "NUMPAGES", "SECTIONPAGES", "SECTION", "DATE", "TIME", "CREATEDATE", "SAVEDATE", "PRINTDATE", "TOC",
            "TC", "REF", "PAGEREF", "NOTEREF", "SEQ", "STYLEREF", "HYPERLINK", "FORMTEXT", "FORMCHECKBOX",
            "FORMDROPDOWN", "SYMBOL", "EQ", "QUOTE");
    /** Lược đồ được phép cho liên kết ra ngoài. */
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https", "mailto", "tel");
    /**
     * Phần tử của các phần được tìm chỗ điền, cộng lại. 100.000 (phán quyết R12): ở 200.000 một lượt điền xấu nhất cần
     * khoảng 128 MB; hai lượt cùng lúc ({@code FillPermits}) phải vừa heap 384 MB còn dư.
     */
    public static final int MAX_SEARCHED_ELEMENTS = 100_000;
    /** Byte của các phần được tìm chỗ điền, cộng lại. */
    public static final long MAX_SEARCHED_BYTES = 5L * 1024 * 1024;
    /**
     * Số chỗ điền tối đa (mọi lần xuất hiện, kể cả chỗ không điền được và chỗ sai dạng) của các phần được tìm chỗ điền,
     * cộng lại (phán quyết R13). Đếm khi soát, nên mẫu quá giới hạn bị từ chối ngay lúc tải lên: một mẫu 13 KB với
     * 290.000 lần {@code {{cac_khoan_phi}}} trong một {@code w:t} từng qua được bước soát và làm lượt điền hết bộ nhớ.
     */
    public static final int MAX_PLACEHOLDERS = 2_000;
    /**
     * Chữ điền vào tối đa của một lượt điền: tổng theo mọi chỗ điền của độ dài giá trị (sau khi đổi {@code \r\n} thành
     * {@code \n}), mỗi xuống dòng hay tab tính {@value #BREAK_WEIGHT} (mỗi cái thành một phần tử mới trong cây). Quá thì
     * {@link #fill} từ chối ({@code TOO_LARGE}), trước khi sửa cây.
     */
    public static final long MAX_FILLED_CHARS = 2_000_000;
    /** Đơn vị tính cho mỗi xuống dòng hay tab trong giá trị (xem {@link #MAX_FILLED_CHARS}). */
    public static final int BREAK_WEIGHT = 32;
    /** Số ký tự cuối giữ lại khi quét chữ theo từng khúc (chỗ điền vắt qua hai lần gọi {@code characters()}). */
    static final int TEXT_WINDOW = 256;

    static {
        // bộ đọc của JDK đang chạy phải nhận mọi thuộc tính giới hạn; không thì hỏng ngay khi nạp lớp (lỗi nội bộ),
        // không biến mọi lần tải lên thành INVALID_XML
        newSaxParser(newSaxFactory());
        newDomFactory();
    }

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
     * Chữ điền vào quá {@link #MAX_FILLED_CHARS}: {@link DocxTemplateException} {@code TOO_LARGE}, chi tiết
     * {@code 2000000}. Mục zip khác và phần XML không có chỗ điền được chép nguyên nội dung, giữ thứ tự, tên và cách nén.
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
        // Giới hạn chữ điền vào, tính trước khi sửa cây: mỗi lần xuất hiện cộng độ dài giá trị của nó.
        Map<String, Long> costs = new HashMap<>();
        for (String name : inspection.placeholders()) {
            costs.put(name, cost(values.get(name)));
        }
        long filled = 0;
        for (TextPart part : template.textParts()) {
            for (Paragraph paragraph : part.paragraphs()) {
                for (Occurrence o : paragraph.occurrences()) {
                    filled += costs.get(o.name());
                }
            }
        }
        if (filled > MAX_FILLED_CHARS) {
            throw new DocxTemplateException(Reason.TOO_LARGE, DetailKind.LIMIT, String.valueOf(MAX_FILLED_CHARS),
                    "chữ điền vào quá " + MAX_FILLED_CHARS + " đơn vị (" + filled + ")");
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
                throw new DocxTemplateException(Reason.MACRO_ENABLED, DetailKind.ENTRY, e.name(), "tệp có macro (" + e.name() + ")");
            }
        }
        RawEntry typesEntry = byLower.get("[content_types].xml");
        if (typesEntry != null) {
            String types = new String(typesEntry.data(), UTF_8).toLowerCase(Locale.ROOT);
            if (types.contains("macroenabled") || types.contains("vbaproject")) {
                throw new DocxTemplateException(Reason.MACRO_ENABLED, DetailKind.ENTRY, typesEntry.name(),
                        "loại nội dung có macro");
            }
        }
        if (!byLower.containsKey("word/document.xml")) {
            throw new DocxTemplateException(Reason.MISSING_DOCUMENT, DetailKind.ENTRY, "word/document.xml",
                    "không có word/document.xml");
        }

        // loại nội dung trước: quyết định phần nào là XML (để quét) và phần nào được tìm chỗ điền
        SAXParserFactory saxFactory = newSaxFactory();
        ContentTypes contentTypes = null;
        if (typesEntry != null) {
            PartScanner scanner = new PartScanner(typesEntry.name(), false, true, null, TextMode.NONE);
            scan(saxFactory, typesEntry, scanner);
            for (String type : scanner.contentTypes.all()) {
                String t = type.toLowerCase(Locale.ROOT);
                if (t.contains("oleobject") || t.contains("activex")) {
                    throw new DocxTemplateException(Reason.ACTIVE_CONTENT, DetailKind.CONTENT_TYPE, type, "loại nội dung " + type);
                }
            }
            contentTypes = scanner.contentTypes;
        }
        Set<RawEntry> searched = Collections.newSetFromMap(new IdentityHashMap<>());
        long searchedBytes = 0;
        for (RawEntry e : entries) {
            // Mục thư mục (tên kết thúc bằng "/") chỉ được rỗng và không được là phần được tìm chỗ điền: không thì nó
            // lọt lượt đọc luồng (kiểm mã trường, đếm phần tử) mà vẫn được dựng cây.
            if (e.name().endsWith("/") && (e.data().length > 0 || isSearched(e, contentTypes))) {
                throw new DocxTemplateException(Reason.UNSAFE_ENTRY_NAME, DetailKind.ENTRY, e.name(),
                        "mục thư mục có dữ liệu hoặc khai là phần văn bản: " + e.name());
            }
            if (isSearched(e, contentTypes)) {
                searched.add(e);
                searchedBytes += e.data().length;
            }
        }
        if (searchedBytes > MAX_SEARCHED_BYTES) {
            throw new DocxTemplateException(Reason.TOO_LARGE, DetailKind.LIMIT, "5 MB",
                    "thân, đầu trang và chân trang cộng lại quá 5 MB");
        }

        // một lượt đọc luồng mọi phần XML: cú pháp, DOCTYPE, độ sâu, quan hệ, mã trường, trộn thư; đếm phần tử; dạng chỗ
        // điền ở chỗ không bao giờ được điền (phần không tìm chỗ điền, công thức, mã trường, w:t ngoài đoạn)
        int[] elementBudget = {MAX_SEARCHED_ELEMENTS};
        List<Relationship> rootRelationships = null;
        for (RawEntry e : entries) {
            if (e == typesEntry || !isXmlPart(e, contentTypes)) {
                continue;
            }
            boolean rels = e.lower().endsWith(".rels");
            boolean isSearched = searched.contains(e);
            PartScanner scanner = new PartScanner(e.name(), rels, false, isSearched ? elementBudget : null,
                    isSearched ? TextMode.UNREACHABLE_ONLY : TextMode.ALL);
            scan(saxFactory, e, scanner);
            for (Relationship rel : scanner.relationships) {
                checkRelationship(e.name(), rel);
                checkTextPartTarget(e.name(), rel, byLower, contentTypes);
            }
            if (e.lower().equals("_rels/.rels")) {
                rootRelationships = scanner.relationships;
            }
        }
        checkMainDocument(rootRelationships, contentTypes);

        DocumentBuilderFactory domFactory = newDomFactory();
        List<TextPart> textParts = new ArrayList<>();
        int[] placeholderBudget = {MAX_PLACEHOLDERS};
        for (RawEntry e : entries) {
            if (!searched.contains(e)) {
                continue;
            }
            Document document = parse(domFactory, e);
            String encoding = document.getInputEncoding();
            if (encoding != null && !encoding.equalsIgnoreCase("UTF-8")) {
                throw new DocxTemplateException(Reason.UNSUPPORTED_ENCODING, DetailKind.ENTRY, e.name(),
                        e.name() + " mã hóa " + encoding);
            }
            textParts.add(new TextPart(e.name(), document, paragraphs(document, placeholderBudget)));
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
                    throw new DocxTemplateException(Reason.TOO_MANY_ENTRIES, DetailKind.LIMIT, String.valueOf(MAX_ENTRIES),
                            "quá " + MAX_ENTRIES + " mục");
                }
                checkName(e.getName());
                if (!names.add(e.getName().toLowerCase(Locale.ROOT))) {
                    throw new DocxTemplateException(Reason.DUPLICATE_ENTRY, DetailKind.ENTRY, e.getName(),
                            "mục trùng tên " + e.getName());
                }
                var data = new ByteArrayOutputStream();
                for (int n; (n = zip.read(buffer)) > 0;) {
                    total += n;
                    if (total > MAX_UNCOMPRESSED_BYTES) {
                        throw new DocxTemplateException(Reason.TOO_LARGE, DetailKind.LIMIT, "20 MB", "quá 20 MB sau giải nén");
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
            throw new DocxTemplateException(Reason.UNSAFE_ENTRY_NAME, DetailKind.ENTRY, name, "tên mục không an toàn: " + name);
        }
    }

    /**
     * Quan hệ ra ngoài: {@code TargetMode} (sau {@code strip()}) khác rỗng và khác {@code Internal}, hoặc đích có lược
     * đồ URI, hoặc bắt đầu bằng {@code \\} hay {@code //}, dù khai chế độ gì.
     */
    private static boolean isExternal(Relationship rel) {
        String mode = rel.targetMode() == null ? null : rel.targetMode().strip();
        boolean declaredInternal = mode == null || mode.equalsIgnoreCase("Internal");
        String target = rel.target() == null ? "" : rel.target().strip();
        return !declaredInternal || URI_SCHEME.matcher(target).find() || target.startsWith("\\\\") || target.startsWith("//");
    }

    /** Đích liên kết ra ngoài được phép: lược đồ {@code http}, {@code https}, {@code mailto}, {@code tel}. */
    private static boolean allowedExternalTarget(String target) {
        Matcher m = URI_SCHEME.matcher(target == null ? "" : target.strip());
        return m.find() && ALLOWED_SCHEMES.contains(m.group(1).toLowerCase(Locale.ROOT));
    }

    private static String lastSegment(String type) {
        String t = type == null ? "" : type.strip();
        return t.substring(t.lastIndexOf('/') + 1);
    }

    private static void checkRelationship(String part, Relationship rel) {
        String last = lastSegment(rel.type());
        String lower = last.toLowerCase(Locale.ROOT);
        if (isExternal(rel)) {
            if (lower.equals("hyperlink")) {
                if (!allowedExternalTarget(rel.target())) {
                    throw new DocxTemplateException(Reason.EXTERNAL_RELATIONSHIP, DetailKind.RELATIONSHIP, last,
                            part + " có liên kết tới đích không phải http, https, mailto, tel");
                }
                return;
            }
            throw new DocxTemplateException(Reason.EXTERNAL_RELATIONSHIP, DetailKind.RELATIONSHIP, last,
                    part + " có quan hệ ra ngoài loại " + last);
        }
        if (ACTIVE_RELATIONSHIPS.contains(lower)) {
            throw new DocxTemplateException(Reason.ACTIVE_CONTENT, DetailKind.RELATIONSHIP, last, part + " có quan hệ " + last);
        }
    }

    /**
     * Quan hệ (trong tệp) tới đầu trang, chân trang, chú thích, nhận xét phải trỏ tới một phần XML có trong tệp (theo
     * {@link #isXmlPart}), để phần đó chắc chắn được quét; không thì {@code NOT_DOCUMENT}, chi tiết là đích như ghi
     * trong quan hệ. Đích tương đối tính từ thư mục của phần nguồn, chuẩn hóa {@code .} và {@code ..}, so tên không
     * phân biệt hoa thường.
     */
    private static void checkTextPartTarget(String relsPart, Relationship rel, Map<String, RawEntry> byLower,
            ContentTypes contentTypes) {
        if (!TEXT_PART_RELATIONSHIPS.contains(lastSegment(rel.type()).toLowerCase(Locale.ROOT)) || isExternal(rel)) {
            return;
        }
        String target = rel.target() == null ? "" : rel.target().strip();
        String resolved = resolveTarget(relsPart, target);
        RawEntry entry = resolved == null ? null : byLower.get(resolved.toLowerCase(Locale.ROOT));
        if (entry == null || !isXmlPart(entry, contentTypes)) {
            throw new DocxTemplateException(Reason.NOT_DOCUMENT, DetailKind.ENTRY, target,
                    relsPart + " trỏ " + lastSegment(rel.type()) + " tới " + target + ", không phải phần XML có trong tệp");
        }
    }

    /**
     * Tên mục zip của đích {@code target} trong quan hệ của phần {@code relsPart} (ví dụ
     * {@code word/_rels/document.xml.rels} + {@code header1.xml} → {@code word/header1.xml}); đích vượt ra ngoài gốc
     * thì {@code null}.
     */
    static String resolveTarget(String relsPart, String target) {
        int rels = relsPart.lastIndexOf("_rels/");
        String base = rels < 0 ? "" : relsPart.substring(0, rels);
        String path = target.startsWith("/") ? target.substring(1) : base + target;
        Deque<String> segments = new ArrayDeque<>();
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            if (segment.equals("..")) {
                if (segments.isEmpty()) {
                    return null;
                }
                segments.removeLast();
            } else {
                segments.addLast(segment);
            }
        }
        return String.join("/", segments);
    }

    private static String contentTypeOf(RawEntry entry, ContentTypes contentTypes) {
        return contentTypes == null ? null : contentTypes.resolve("/" + entry.name());
    }

    /** Loại nội dung không tham số: bỏ phần sau {@code ;}, bỏ khoảng trắng, chữ thường. */
    private static String baseType(String type) {
        return type.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Được tìm chỗ điền: tên thân, đầu trang, chân trang; hoặc loại nội dung đầu trang, chân trang dù tên gì (chuẩn hóa
     * như {@link #isXmlPart}: bỏ tham số sau {@code ;}, khoảng trắng, không phân biệt hoa thường).
     */
    private static boolean isSearched(RawEntry entry, ContentTypes contentTypes) {
        if (TEXT_PART.matcher(entry.lower()).matches()) {
            return true;
        }
        String type = contentTypeOf(entry, contentTypes);
        return type != null && SEARCHED_CONTENT_TYPES.contains(baseType(type));
    }

    /**
     * Được quét (đọc luồng): tên {@code .xml}/{@code .rels}, hoặc loại nội dung là XML thật ({@code application/xml},
     * {@code text/xml}, hay kết thúc bằng {@code +xml}; bỏ tham số sau {@code ;}, không phân biệt hoa thường), dù tên gì.
     * Loại nhị phân của OOXML (phông nhúng {@code obfuscatedFont}, {@code printerSettings}, bảng tính nhúng của biểu
     * đồ...) có chữ "openxmlformats" nhưng không phải XML, nên không bị quét.
     */
    private static boolean isXmlPart(RawEntry entry, ContentTypes contentTypes) {
        if (entry.name().endsWith("/")) {
            return false;
        }
        if (entry.lower().endsWith(".xml") || entry.lower().endsWith(".rels")) {
            return true;
        }
        String type = contentTypeOf(entry, contentTypes);
        if (type == null) {
            return false;
        }
        String t = baseType(type);
        return t.equals("application/xml") || t.equals("text/xml") || t.endsWith("+xml");
    }

    /** Phần chính phải là {@code word/document.xml} với loại nội dung của tài liệu Word (không phải mẫu .dotx). */
    private static void checkMainDocument(List<Relationship> rootRelationships, ContentTypes contentTypes) {
        boolean pointsToDocument = rootRelationships != null && rootRelationships.stream().anyMatch(rel -> {
            String type = rel.type() == null ? "" : rel.type();
            String target = rel.target() == null ? "" : rel.target();
            while (target.startsWith("/")) {
                target = target.substring(1);
            }
            return type.endsWith("/officeDocument") && !isExternal(rel) && target.equalsIgnoreCase("word/document.xml");
        });
        if (!pointsToDocument) {
            throw new DocxTemplateException(Reason.NOT_DOCUMENT, DetailKind.ENTRY, "_rels/.rels",
                    "_rels/.rels không trỏ phần chính tới word/document.xml");
        }
        String type = contentTypes == null ? null : contentTypes.resolve("/word/document.xml");
        if (type == null || !type.trim().equalsIgnoreCase(MAIN_CONTENT_TYPE)) {
            throw new DocxTemplateException(Reason.NOT_DOCUMENT, DetailKind.CONTENT_TYPE, type == null ? "" : type,
                    "word/document.xml có loại nội dung " + type);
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

    /** Từ chối từ trong bộ đọc luồng; {@link #scan} lấy lại {@link DocxTemplateException} bên trong. */
    private static final class Rejection extends SAXException {

        final DocxTemplateException rejection;

        Rejection(DocxTemplateException rejection) {
            super(rejection.getMessage());
            this.rejection = rejection;
        }
    }

    /** Một trường {@code fldChar} đang mở: mã gom từ các {@code w:instrText}, và đã qua {@code separate} chưa. */
    private static final class OpenField {

        final StringBuilder code = new StringBuilder();
        boolean separated;
        /** Có mã trường xuất hiện sau {@code separate}: kiểm lại cả mã ở {@code end}. */
        boolean codeAfterSeparate;
    }

    /** Chữ nào của một phần được soát tìm dạng chỗ điền trong lượt đọc luồng. */
    private enum TextMode {
        /** Không soát ({@code [Content_Types].xml}). */
        NONE,
        /** Mọi chữ: phần XML không được tìm chỗ điền, nên dạng chỗ điền nào ở đó cũng không bao giờ được điền. */
        ALL,
        /**
         * Phần được tìm chỗ điền: chỉ chữ mà bộ duyệt đoạn không điền: {@code m:t} của công thức và {@code w:t} nằm ngoài
         * mọi {@code w:p} (mã trường được soát ở chỗ kiểm mã trường, mọi phần).
         */
        UNREACHABLE_ONLY
    }

    /**
     * Một lượt đọc luồng một phần XML: gom quan hệ ({@code .rels}) và loại nội dung ({@code [Content_Types].xml}); kiểm
     * mã trường theo danh sách cho phép, trường lồng trong mã trường, mã trường trong {@code mc:AlternateContent}, trộn
     * thư; đếm phần tử vào ngân sách chung của các phần được tìm chỗ điền; tìm dạng chỗ điền ở chỗ không bao giờ được
     * điền ({@link TextMode}). Chữ được soát theo từng khúc với {@value #TEXT_WINDOW} ký tự cuối của khúc trước (xóa
     * ở ranh giới {@code w:p}), nên chỗ điền vắt qua hai lần gọi {@code characters()} hay hai đoạn chữ vẫn thấy, mà bộ
     * nhớ không lớn theo độ dài chữ.
     */
    private static final class PartScanner extends DefaultHandler {

        final List<Relationship> relationships = new ArrayList<>();
        final ContentTypes contentTypes;
        private final String partName;
        private final boolean rels;
        /** Ngân sách phần tử còn lại (mảng một phần tử, dùng chung giữa các phần); {@code null}: không đếm. */
        private final int[] elementBudget;
        private final TextMode textMode;
        private final Deque<OpenField> openFields = new ArrayDeque<>();
        private final StringBuilder window = new StringBuilder();
        private StringBuilder instrText;
        private int alternateContentDepth;
        private int paragraphDepth;
        private int mathTextDepth;
        private int orphanTextDepth;

        PartScanner(String partName, boolean rels, boolean contentTypes, int[] elementBudget, TextMode textMode) {
            this.partName = partName;
            this.rels = rels;
            this.contentTypes = contentTypes ? new ContentTypes() : null;
            this.elementBudget = elementBudget;
            this.textMode = textMode;
        }

        private static boolean isWordNamespace(String uri) {
            return W_TRANSITIONAL.equals(uri) || W_STRICT.equals(uri);
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
            if (elementBudget != null && --elementBudget[0] < 0) {
                throw new Rejection(new DocxTemplateException(Reason.TOO_LARGE, DetailKind.LIMIT,
                        String.valueOf(MAX_SEARCHED_ELEMENTS), "thân, đầu trang và chân trang quá "
                        + MAX_SEARCHED_ELEMENTS + " phần tử"));
            }
            if (isWordNamespace(uri) && localName.equals("p")) {
                paragraphDepth++;
                window.setLength(0);
            } else if ((MATH.equals(uri) || MATH_STRICT.equals(uri)) && localName.equals("t")) {
                mathTextDepth++;
            } else if (isWordNamespace(uri) && localName.equals("t") && paragraphDepth == 0) {
                orphanTextDepth++;
            }
            if (rels && localName.equals("Relationship")) {
                relationships.add(new Relationship(attributes.getValue("Type"), attributes.getValue("Target"),
                        attributes.getValue("TargetMode")));
            } else if (contentTypes != null && localName.equals("Default")) {
                put(contentTypes.defaults, attributes.getValue("Extension"), attributes.getValue("ContentType"));
            } else if (contentTypes != null && localName.equals("Override")) {
                put(contentTypes.overrides, attributes.getValue("PartName"), attributes.getValue("ContentType"));
            } else if (MC.equals(uri) && localName.equals("AlternateContent")) {
                alternateContentDepth++;
            } else if (W_TRANSITIONAL.equals(uri) || W_STRICT.equals(uri)) {
                switch (localName) {
                    case "fldSimple" -> {
                        rejectIfInsideInstruction();
                        String instr = attributes.getValue(uri, "instr");
                        checkField(instr == null ? "" : instr);
                    }
                    case "fldChar" -> {
                        String kind = attributes.getValue(uri, "fldCharType");
                        if ("begin".equals(kind)) {
                            rejectIfInsideInstruction();
                            openFields.push(new OpenField());
                        } else if ("separate".equals(kind) && !openFields.isEmpty()) {
                            OpenField top = openFields.peek();
                            if (!top.separated) {
                                top.separated = true;
                                checkField(top.code.toString());
                            }
                        } else if ("end".equals(kind) && !openFields.isEmpty()) {
                            OpenField top = openFields.pop();
                            if (!top.separated || top.codeAfterSeparate) {
                                checkField(top.code.toString());
                            }
                        }
                    }
                    // Mã trường đã xóa khi theo dõi thay đổi (w:delInstrText) cũng là mã trường: Word khôi phục được.
                    case "instrText", "delInstrText" -> {
                        if (alternateContentDepth > 0) {
                            throw new Rejection(new DocxTemplateException(Reason.ACTIVE_CONTENT, DetailKind.ELEMENT,
                                    "AlternateContent", "mã trường nằm trong mc:AlternateContent"));
                        }
                        instrText = new StringBuilder();
                    }
                    case "mailMerge" -> throw new Rejection(new DocxTemplateException(Reason.ACTIVE_CONTENT,
                            DetailKind.ELEMENT, "mailMerge", "tài liệu trộn thư (w:mailMerge)"));
                    default -> {
                    }
                }
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) throws SAXException {
            if (instrText != null) {
                instrText.append(ch, start, length);
            }
            if (textMode == TextMode.ALL) {
                scanText(ch, start, length, DetailKind.ENTRY, partName, "chỗ điền nằm trong " + partName
                        + ", phần không được điền");
            } else if (textMode == TextMode.UNREACHABLE_ONLY && mathTextDepth > 0) {
                scanText(ch, start, length, DetailKind.ELEMENT, "oMath", "chỗ điền nằm trong công thức (m:t) của "
                        + partName);
            } else if (textMode == TextMode.UNREACHABLE_ONLY && orphanTextDepth > 0) {
                scanText(ch, start, length, DetailKind.ELEMENT, "t", "chỗ điền nằm trong w:t ngoài đoạn văn của "
                        + partName);
            }
        }

        /** Thêm khúc chữ vào cửa sổ, soát, rồi chỉ giữ {@value #TEXT_WINDOW} ký tự cuối; khúc lớn chia nhỏ. */
        private void scanText(char[] ch, int start, int length, DetailKind kind, String detail, String message)
                throws Rejection {
            int end = start + length;
            for (int from = start; from < end;) {
                int n = Math.min(end - from, 8_192);
                window.append(ch, from, n);
                from += n;
                if (hasPlaceholderShape(window)) {
                    throw new Rejection(new DocxTemplateException(Reason.UNFILLABLE_PLACEHOLDER, kind, detail, message));
                }
                if (window.length() > TEXT_WINDOW) {
                    window.delete(0, window.length() - TEXT_WINDOW);
                }
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) throws SAXException {
            if (isWordNamespace(uri) && localName.equals("p")) {
                paragraphDepth--;
                window.setLength(0);
            } else if ((MATH.equals(uri) || MATH_STRICT.equals(uri)) && localName.equals("t")) {
                mathTextDepth--;
            } else if (isWordNamespace(uri) && localName.equals("t") && orphanTextDepth > 0) {
                orphanTextDepth--;
            }
            if (MC.equals(uri) && localName.equals("AlternateContent")) {
                alternateContentDepth--;
            } else if (instrText != null && (localName.equals("instrText") || localName.equals("delInstrText"))
                    && (W_TRANSITIONAL.equals(uri) || W_STRICT.equals(uri))) {
                if (openFields.isEmpty()) {
                    checkField(instrText.toString());
                } else {
                    OpenField top = openFields.peek();
                    top.code.append(instrText);
                    if (top.separated) {
                        top.codeAfterSeparate = true;
                    }
                }
                instrText = null;
            }
        }

        @Override
        public void endDocument() throws SAXException {
            while (!openFields.isEmpty()) {
                OpenField top = openFields.pop();
                if (!top.separated || top.codeAfterSeparate) {
                    checkField(top.code.toString());
                }
            }
        }

        /** Một trường mới (hoặc {@code w:fldSimple}) mở ra khi trường ngoài còn đang ở phần mã: tên có thể bị dựng. */
        private void rejectIfInsideInstruction() throws Rejection {
            if (!openFields.isEmpty() && !openFields.peek().separated) {
                String outer = fieldName(openFields.peek().code.toString());
                throw new Rejection(new DocxTemplateException(Reason.ACTIVE_CONTENT, DetailKind.NESTED_FIELD, outer,
                        "trường lồng trong mã của trường " + outer));
            }
        }

        /**
         * Mã trường: theo danh sách cho phép (an toàn trước), rồi không được chứa dạng chỗ điền (ví dụ
         * {@code QUOTE "{{ten_khach}}"}): mã trường không bao giờ được điền.
         */
        private void checkField(String code) throws Rejection {
            try {
                DocxTemplate.checkField(code);
            } catch (DocxTemplateException e) {
                throw new Rejection(e);
            }
            if (hasPlaceholderShape(code)) {
                throw new Rejection(new DocxTemplateException(Reason.UNFILLABLE_PLACEHOLDER, DetailKind.ELEMENT,
                        "instrText", "chỗ điền nằm trong mã trường của " + partName));
            }
        }

        private static void put(Map<String, String> map, String key, String value) {
            if (key != null && value != null) {
                map.put(key.strip().toLowerCase(Locale.ROOT), value);
            }
        }
    }

    /**
     * Tên trường: từ đầu tiên sau khoảng trắng, dừng ở khoảng trắng, {@code \} hay {@code "}, viết hoa
     * ({@code " ddeauto c:\x"} → {@code DDEAUTO}; {@code "=SUM(ABOVE)"} → {@code =SUM(ABOVE)}).
     */
    private static String fieldName(String code) {
        String s = code.strip();
        int end = 0;
        while (end < s.length() && !Character.isWhitespace(s.charAt(end)) && s.charAt(end) != '\\' && s.charAt(end) != '"') {
            end++;
        }
        return s.substring(0, end).toUpperCase(Locale.ROOT);
    }

    /**
     * Mã trường được phép: tên trong {@link #ALLOWED_FIELDS} hoặc công thức bắt đầu bằng {@code =}; trường
     * {@code HYPERLINK} có đích thì đích phải là {@code http}, {@code https}, {@code mailto} hay {@code tel}.
     */
    private static void checkField(String code) {
        String name = fieldName(code);
        if (name.startsWith("=")) {
            return;
        }
        if (!ALLOWED_FIELDS.contains(name)) {
            throw new DocxTemplateException(Reason.ACTIVE_CONTENT, DetailKind.FIELD, name,
                    "trường không được phép: " + (name.isEmpty() ? "(không tên)" : name));
        }
        if (name.equals("HYPERLINK")) {
            for (String target : hyperlinkTargets(code)) {
                if (!allowedExternalTarget(target)) {
                    throw new DocxTemplateException(Reason.EXTERNAL_RELATIONSHIP, DetailKind.FIELD, name,
                            "trường HYPERLINK trỏ tới đích không phải http, https, mailto, tel");
                }
            }
        }
    }

    /**
     * Có dạng chỗ điền: một cặp từ hai ngoặc mở tới hai ngoặc đóng ({@code {{ten}}}, {@code {{ Ten }}},
     * {@code {{{a}}}}...) hoặc lỗi gõ thiếu một ngoặc (hai mở một đóng, hay một mở hai đóng); như những gì
     * {@link Paragraph} báo là chỗ điền hay chỗ sai dạng.
     */
    static boolean hasPlaceholderShape(CharSequence text) {
        return BRACE_PAIR.matcher(text).find() || ONE_CLOSING.matcher(text).find() || ONE_OPENING.matcher(text).find();
    }

    /**
     * Công tắc của {@code HYPERLINK} có đối số đi kèm (đối số đó không phải đích). {@code \m} (bản đồ ảnh) không có đối
     * số.
     */
    private static final Set<String> HYPERLINK_SWITCHES_WITH_ARGUMENT = Set.of("\\o", "\\t", "\\l");

    /**
     * Mọi đối số không phải công tắc của trường {@code HYPERLINK} (sau tên): mỗi cái có thể là đích, nên đều phải kiểm.
     * Đối số trong ngoặc kép hoặc tới khoảng trắng; đối số ngay sau {@code \o}, {@code \t}, {@code \l} bị bỏ qua (chú
     * thích, khung đích, chỗ đánh dấu); công tắc khác ({@code \m}, {@code \n}, {@code \h}...) không có đối số. Chữ không
     * trong ngoặc mà bắt đầu bằng hai dấu {@code \} là đường dẫn mạng ({@code \\srv\share\x.docx}), tức là đích, không
     * phải công tắc.
     */
    static List<String> hyperlinkTargets(String code) {
        record Token(String text, boolean quoted) {
        }
        List<Token> tokens = new ArrayList<>();
        String s = code.strip();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '"') {
                int close = s.indexOf('"', i + 1);
                int end = close < 0 ? s.length() : close;
                tokens.add(new Token(s.substring(i + 1, end), true));
                i = end + 1;
            } else {
                int end = i;
                while (end < s.length() && !Character.isWhitespace(s.charAt(end)) && s.charAt(end) != '"') {
                    end++;
                }
                tokens.add(new Token(s.substring(i, end), false));
                i = end;
            }
        }
        List<String> targets = new ArrayList<>();
        for (int k = 1; k < tokens.size(); k++) {   // bỏ tên trường
            Token token = tokens.get(k);
            // Công tắc chỉ là chữ không trong ngoặc kép bắt đầu bằng "\" (đường dẫn "\\srv\x" trong ngoặc là đích).
            if (!token.quoted() && token.text().startsWith("\\") && !token.text().startsWith("\\\\")) {
                if (HYPERLINK_SWITCHES_WITH_ARGUMENT.contains(token.text().toLowerCase(Locale.ROOT))) {
                    k++;
                }
            } else if (!token.text().isEmpty()) {
                targets.add(token.text());
            }
        }
        return targets;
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

    /** Đặt một thuộc tính của bộ đọc; JDK không nhận thuộc tính đó là lỗi nội bộ, không phải lỗi của tệp. */
    static void setParserProperty(SAXParser parser, String name, String value) {
        try {
            parser.setProperty(name, value);
        } catch (SAXException e) {
            throw new IllegalStateException("Bộ đọc XML của JDK không nhận thuộc tính " + name, e);
        }
    }

    private static SAXParser newSaxParser(SAXParserFactory factory) {
        SAXParser parser;
        try {
            parser = factory.newSAXParser();
        } catch (ParserConfigurationException | SAXException e) {
            throw new IllegalStateException("Không tạo được bộ đọc XML", e);
        }
        setParserProperty(parser, XMLConstants.ACCESS_EXTERNAL_DTD, "");
        setParserProperty(parser, XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        setParserProperty(parser, "jdk.xml.maxElementDepth", String.valueOf(MAX_ELEMENT_DEPTH));
        setParserProperty(parser, "jdk.xml.elementAttributeLimit", "10000");
        return parser;
    }

    private static void scan(SAXParserFactory factory, RawEntry entry, PartScanner scanner) {
        SAXParser parser = newSaxParser(factory);
        try {
            var reader = parser.getXMLReader();
            reader.setContentHandler(scanner);
            reader.setErrorHandler(STRICT_ERRORS);
            reader.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("không tải thực thể ngoài");
            });
            reader.parse(new InputSource(new ByteArrayInputStream(entry.data())));
        } catch (SAXException e) {
            DocxTemplateException rejection = rejectionIn(e);
            throw rejection != null ? rejection : xmlError(entry, e);
        } catch (DocxTemplateException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            DocxTemplateException rejection = rejectionIn(e);
            throw rejection != null ? rejection
                    : new DocxTemplateException(Reason.INVALID_XML, DetailKind.ENTRY, entry.name(), entry.name() + " không đọc được", e);
        }
    }

    /** {@link DocxTemplateException} do bộ quét ném, dù bộ đọc có bọc lại hay không. */
    private static DocxTemplateException rejectionIn(Throwable e) {
        Throwable t = e;
        for (int hops = 0; t != null && hops < 20; hops++, t = nextCause(t)) {
            if (t instanceof Rejection r) {
                return r.rejection;
            }
            if (t instanceof DocxTemplateException d) {
                return d;
            }
        }
        return null;
    }

    private static Throwable nextCause(Throwable t) {
        if (t instanceof SAXException sax && sax.getException() != null && sax.getException() != t) {
            return sax.getException();
        }
        return t.getCause();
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
            // cây dựng thẳng (không "deferred"): khi đã duyệt hết, bản hoãn chỉ thêm một bản sao nữa trong bộ nhớ
            factory.setFeature("http://apache.org/xml/features/dom/defer-node-expansion", false);
            return factory;
        } catch (ParserConfigurationException | IllegalArgumentException e) {
            // setAttribute ném IllegalArgumentException khi JDK không nhận thuộc tính: lỗi nội bộ, không phải lỗi tệp
            throw new IllegalStateException("Bộ đọc XML của JDK không nhận cấu hình giới hạn", e);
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
            throw new DocxTemplateException(Reason.INVALID_XML, DetailKind.ENTRY, entry.name(), entry.name() + " không đọc được", e);
        }
    }

    private static DocxTemplateException xmlError(RawEntry entry, SAXException e) {
        byte[] d = entry.data();
        boolean doctype = new String(d, UTF_8).contains("<!DOCTYPE") || new String(d, UTF_16LE).contains("<!DOCTYPE")
                || new String(d, UTF_16BE).contains("<!DOCTYPE");
        return doctype
                ? new DocxTemplateException(Reason.DOCTYPE, DetailKind.ENTRY, entry.name(), entry.name() + " có DOCTYPE", e)
                : new DocxTemplateException(Reason.INVALID_XML, DetailKind.ENTRY, entry.name(),
                        entry.name() + " hỏng: " + e.getMessage(), e);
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

    /**
     * Các đoạn có ký tự "{" của một phần. {@code placeholderBudget}: số chỗ điền còn được nhận (mảng một phần tử, dùng
     * chung cho mọi phần được tìm); mỗi chỗ điền (điền được hay không) và mỗi chỗ sai dạng trừ một, quá thì
     * {@code TOO_LARGE} ngay, trước khi dựng thêm.
     */
    private static List<Paragraph> paragraphs(Document document, int[] placeholderBudget) {
        List<Paragraph> paragraphs = new ArrayList<>();
        Map<Node, Paragraph> byElement = new IdentityHashMap<>();
        for (String ns : List.of(W_TRANSITIONAL, W_STRICT)) {
            NodeList list = document.getElementsByTagNameNS(ns, "p");
            for (int i = 0; i < list.getLength(); i++) {
                Element p = (Element) list.item(i);
                // đoạn không có ký tự "{" thì không có chỗ điền, chỗ sai dạng hay gì để báo: không dựng gì cho nó
                if (p.getTextContent().indexOf('{') >= 0) {
                    Paragraph paragraph = new Paragraph(p, placeholderBudget);
                    paragraphs.add(paragraph);
                    byElement.put(p, paragraph);
                }
            }
        }
        if (paragraphs.isEmpty()) {
            return paragraphs;
        }
        // lưới an toàn, một lượt cho cả phần: w:t của một đoạn đang xét (không nằm trong chữ đã xóa) mà lối duyệt
        // của đoạn không đi tới (nằm trong phần tử không được hỗ trợ)
        Set<Node> reached = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Paragraph paragraph : paragraphs) {
            reached.addAll(paragraph.texts);
        }
        for (String ns : List.of(W_TRANSITIONAL, W_STRICT)) {
            NodeList all = document.getElementsByTagNameNS(ns, "t");
            for (int i = 0; i < all.getLength(); i++) {
                Node t = all.item(i);
                if (!reached.contains(t)) {
                    Paragraph owner = byElement.get(visibleParagraph(t));
                    if (owner != null) {
                        owner.addUnreached(t.getTextContent());
                    }
                }
            }
        }
        for (Paragraph paragraph : paragraphs) {
            paragraph.finishUnreached();
        }
        return paragraphs;
    }

    /** Đoạn gần nhất chứa {@code t}; {@code null} nếu {@code t} nằm trong {@code w:del}/{@code w:moveFrom} của đoạn đó. */
    private static Node visibleParagraph(Node t) {
        for (Node n = t.getParentNode(); n != null; n = n.getParentNode()) {
            if (n.getNodeType() != Node.ELEMENT_NODE || !isWord(n)) {
                continue;
            }
            String name = n.getLocalName();
            if (name.equals("del") || name.equals("moveFrom")) {
                return null;
            }
            if (name.equals("p")) {
                return n;
            }
        }
        return null;
    }

    /**
     * Một đoạn {@code w:p}: các {@code w:t} đi tới được theo thứ tự (vị trí đầu tăng dần), vị trí ranh giới (tăng dần),
     * chỗ điền tìm thấy (theo vị trí đầu) và chữ sai dạng. Mọi bước tuyến tính theo kích thước đoạn.
     */
    private static final class Paragraph {

        private final List<Element> texts = new ArrayList<>();
        private int[] starts = new int[4];
        private int[] barriers = new int[4];
        private int barrierCount;
        private final StringBuilder joined = new StringBuilder();
        private List<Occurrence> occurrences = List.of();
        private List<String> malformed = List.of();
        private StringBuilder unreached;
        /** Số chỗ điền còn được nhận, dùng chung cho cả mẫu (xem {@link DocxTemplate#paragraphs}). */
        private final int[] budget;

        Paragraph(Element element, int[] budget) {
            this.budget = budget;
            walk(element);
            Matcher m = PLACEHOLDER.matcher(joined);
            while (m.find()) {
                addOccurrence(new Occurrence(m.group(1), m.start(), m.end(), !crossesBarrier(m.start(), m.end())));
            }
            collectMalformed(joined);
        }

        /** Trừ một chỗ điền khỏi ngân sách chung; hết thì {@code TOO_LARGE} (phán quyết R13). */
        private void spend() {
            if (--budget[0] < 0) {
                throw new DocxTemplateException(Reason.TOO_LARGE, DetailKind.LIMIT, String.valueOf(MAX_PLACEHOLDERS),
                        "thân, đầu trang và chân trang quá " + MAX_PLACEHOLDERS + " chỗ điền");
            }
        }

        private void addOccurrence(Occurrence occurrence) {
            spend();
            if (occurrences.isEmpty()) {
                occurrences = new ArrayList<>(2);
            }
            occurrences.add(occurrence);
        }

        void addUnreached(String text) {
            if (unreached == null) {
                unreached = new StringBuilder();
            }
            unreached.append(text);
        }

        /** Chỗ điền và chữ sai dạng trong chữ lưới an toàn tìm thấy: báo, không điền được. */
        void finishUnreached() {
            if (unreached == null) {
                return;
            }
            Matcher u = PLACEHOLDER.matcher(unreached);
            while (u.find()) {
                addOccurrence(new Occurrence(u.group(1), -1, -1, false));
            }
            collectMalformed(unreached);
            unreached = null;
        }

        List<Occurrence> occurrences() {
            return occurrences;
        }

        List<String> malformed() {
            return malformed;
        }

        /**
         * Chữ sai dạng: một cặp ngoặc mà dãy mở hay dãy đóng dài hơn hai ({@code {{{a}}}}), phần giữa không phải tên
         * hợp lệ (rỗng, có khoảng trắng, chữ hoa, gạch ngang, quá 64 ký tự), hoặc một cặp lồng trong cặp khác
         * ({@code {{ {{a}} }}}). Hai dấu mở hay hai dấu đóng đứng lẻ (không thành cặp) là chữ thường, không báo.
         */
        private void collectMalformed(CharSequence text) {
            Matcher pair = BRACE_PAIR.matcher(text);
            while (pair.find()) {
                boolean valid = pair.group(1).length() == 2 && pair.group(3).length() == 2
                        && VALID_NAME.matcher(pair.group(2)).matches();
                if (!valid) {
                    addMalformed(pair.group());
                }
            }
            Matcher nested = NESTED_PAIR.matcher(text);
            while (nested.find()) {
                addMalformed(nested.group());
            }
            // lỗi gõ hay gặp: thiếu một ngoặc đóng ({{ten}) hoặc một ngoặc mở ({ten}})
            for (Pattern typo : List.of(ONE_CLOSING, ONE_OPENING)) {
                Matcher m = typo.matcher(text);
                while (m.find()) {
                    addMalformed(m.group());
                }
            }
        }

        private void addMalformed(String text) {
            spend();
            if (malformed.isEmpty()) {
                malformed = new ArrayList<>(1);
            }
            malformed.add(shorten(text));
        }

        private static String shorten(String text) {
            return text.length() <= 80 ? text : text.substring(0, 64) + "…";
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

    /**
     * Đơn vị chữ điền vào của một giá trị (xem {@link #MAX_FILLED_CHARS}): độ dài sau khi đổi {@code \r\n} và
     * {@code \r} thành {@code \n}, mỗi xuống dòng hay tab tính {@value #BREAK_WEIGHT}.
     */
    static long cost(String value) {
        long units = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\r' && i + 1 < value.length() && value.charAt(i + 1) == '\n') {
                continue;   // \r\n là một xuống dòng, tính ở \n
            }
            units += c == '\n' || c == '\r' || c == '\t' ? BREAK_WEIGHT : 1;
        }
        return units;
    }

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
