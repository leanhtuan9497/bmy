package vn.bmy.leasing.service;

import static java.nio.charset.StandardCharsets.UTF_16BE;
import static java.nio.charset.StandardCharsets.UTF_16LE;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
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
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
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
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.DocxTemplateException.Reason;

/**
 * Tìm và điền chỗ điền {@code {{ten_truong}}} trong tệp DOCX, chỉ dùng {@code java.util.zip} và bộ đọc XML của JDK
 * (kế hoạch 2e, việc 5; Q-49). Lớp thuần, không trạng thái; mọi phương thức an toàn khi gọi song song.
 *
 * <p><b>Nơi tìm:</b> {@code word/document.xml}, {@code word/header*.xml}, {@code word/footer*.xml}; trong từng đoạn
 * {@code w:p} (kể cả đoạn trong ô bảng và ô chữ). Chỗ điền không vượt qua ranh giới đoạn.
 *
 * <p><b>Điền được:</b> chữ của các {@code w:t} liền nhau trong đoạn được nối lại; giữa hai {@code w:t} chỉ được có
 * ranh giới đoạn chữ ({@code w:r}, {@code w:rPr}), dấu lỗi chính tả ({@code w:proofErr}), dấu trang, dấu quyền, dấu
 * vùng chú thích, {@code w:lastRenderedPageBreak}, vỏ {@code w:hyperlink}, {@code w:smartTag}, {@code w:sdt},
 * {@code w:ins}, {@code w:customXml}... Giá trị ghi vào {@code w:t} chứa "{{", phần còn lại của chỗ điền bị xóa khỏi
 * các {@code w:t} sau; chữ ngoài chỗ điền giữ nguyên đoạn chữ và định dạng.
 *
 * <p><b>Báo nhưng không điền:</b> chỗ điền vắt qua phần tử khác ({@code w:tab}, {@code w:br}, {@code w:cr},
 * {@code w:sym}, mã trường {@code w:fldChar}/{@code w:instrText}, ranh giới {@code w:fldSimple}, hình vẽ, phần tử
 * không thuộc không gian tên WordprocessingML...) hoặc nằm trong phần tử không được duyệt ({@code mc:AlternateContent},
 * {@code w:ruby}...). Chữ của nó để nguyên; {@link #inspect} liệt kê nó trong {@link Inspection#unfillable()} để lúc
 * tải mẫu lên từ chối với thông báo rõ.
 */
public final class DocxTemplate {

    /** Số mục tối đa của zip. */
    public static final int MAX_ENTRIES = 2_000;
    /** Tổng byte tối đa sau giải nén (đếm khi đọc, không tin kích thước khai báo). */
    public static final long MAX_UNCOMPRESSED_BYTES = 20L * 1024 * 1024;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z0-9_]+)\\}\\}");
    private static final Pattern TEXT_PART = Pattern.compile("word/(document|header[^/]*|footer[^/]*)\\.xml");
    private static final String W_TRANSITIONAL = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String W_STRICT = "http://purl.oclc.org/ooxml/wordprocessingml/main";

    /** Bỏ qua cả cây con: định dạng và dấu mốc không hiện chữ. */
    private static final Set<String> IGNORED = Set.of(
            "rPr", "pPr", "sdtPr", "sdtEndPr", "proofErr", "bookmarkStart", "bookmarkEnd", "lastRenderedPageBreak",
            "permStart", "permEnd", "commentRangeStart", "commentRangeEnd", "moveFromRangeStart", "moveFromRangeEnd",
            "moveToRangeStart", "moveToRangeEnd", "del", "moveFrom");
    /** Vỏ trong suốt: đi vào trong, không tạo ranh giới. */
    private static final Set<String> CONTAINERS = Set.of(
            "r", "hyperlink", "smartTag", "sdt", "sdtContent", "ins", "moveTo", "customXml", "dir", "bdo");

    private DocxTemplate() {
    }

    /** Kết quả soát mẫu: mọi tên chỗ điền, và những tên có ít nhất một chỗ không điền được. Cả hai xếp theo tên. */
    public record Inspection(Set<String> placeholders, Set<String> unfillable) {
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
        Template template = load(docx);
        Set<String> names = new TreeSet<>();
        Set<String> unfillable = new TreeSet<>();
        for (TextPart part : template.textParts()) {
            for (Paragraph paragraph : part.paragraphs()) {
                for (Occurrence o : paragraph.occurrences()) {
                    names.add(o.name());
                    if (!o.fillable()) {
                        unfillable.add(o.name());
                    }
                }
            }
        }
        return new Inspection(Collections.unmodifiableSet(names), Collections.unmodifiableSet(unfillable));
    }

    /**
     * Điền mọi chỗ điền. Thiếu giá trị (hoặc giá trị {@code null}) cho một tên nào: {@link IllegalArgumentException}
     * nêu tên; giá trị thừa bị bỏ qua. Chỗ điền không điền được giữ nguyên chữ. {@code \n} (và {@code \r\n}) thành
     * {@code w:br}, {@code \t} thành {@code w:tab}; ký tự XML không cho phép thì ném {@link IllegalArgumentException}.
     * Mục zip khác và phần XML không có chỗ điền được chép nguyên nội dung, giữ thứ tự, tên và cách nén.
     */
    public static byte[] fill(byte[] docx, Map<String, String> values) {
        Template template = load(docx);
        Set<String> missing = new TreeSet<>();
        for (TextPart part : template.textParts()) {
            for (Paragraph paragraph : part.paragraphs()) {
                for (Occurrence o : paragraph.occurrences()) {
                    if (values.get(o.name()) == null) {
                        missing.add(o.name());
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Thiếu giá trị cho chỗ điền: "
                    + String.join(", ", missing.stream().map(n -> "{{" + n + "}}").toList()));
        }
        Map<String, List<Object>> pieces = new HashMap<>();
        for (TextPart part : template.textParts()) {
            for (Paragraph paragraph : part.paragraphs()) {
                for (Occurrence o : paragraph.occurrences()) {
                    if (o.fillable()) {
                        pieces.computeIfAbsent(o.name(), n -> pieces(n, values.get(n)));
                    }
                }
            }
        }
        List<RawEntry> out = new ArrayList<>(template.entries().size());
        Map<String, TextPart> partsByName = new HashMap<>();
        for (TextPart part : template.textParts()) {
            partsByName.put(part.name(), part);
        }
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

    // ---------- đọc zip ----------

    private record RawEntry(String name, int method, long time, byte[] data) {
    }

    private record TextPart(String name, Document document, List<Paragraph> paragraphs) {
    }

    private record Template(List<RawEntry> entries, List<TextPart> textParts) {
    }

    private static Template load(byte[] docx) {
        List<RawEntry> entries = readZip(docx);
        boolean hasDocument = false;
        for (RawEntry e : entries) {
            String lower = e.name().toLowerCase(Locale.ROOT);
            if (lower.endsWith("vbaproject.bin") || lower.endsWith("vbadata.xml")) {
                throw new DocxTemplateException(Reason.MACRO_ENABLED, "tệp có macro (" + e.name() + ")");
            }
            if (e.name().equals("[Content_Types].xml")) {
                String types = new String(e.data(), UTF_8).toLowerCase(Locale.ROOT);
                if (types.contains("macroenabled") || types.contains("vbaproject")) {
                    throw new DocxTemplateException(Reason.MACRO_ENABLED, "loại nội dung có macro");
                }
            }
            hasDocument |= e.name().equals("word/document.xml");
        }
        if (!hasDocument) {
            throw new DocxTemplateException(Reason.MISSING_DOCUMENT, "không có word/document.xml");
        }
        DocumentBuilder builder = newBuilder();
        List<TextPart> textParts = new ArrayList<>();
        for (RawEntry e : entries) {
            String lower = e.name().toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".xml") && !lower.endsWith(".rels")) {
                continue;
            }
            Document document = parse(builder, e);
            if (TEXT_PART.matcher(e.name()).matches()) {
                String encoding = document.getInputEncoding();
                if (encoding != null && !encoding.equalsIgnoreCase("UTF-8")) {
                    throw new DocxTemplateException(Reason.UNSUPPORTED_ENCODING, e.name() + " mã hóa " + encoding);
                }
                textParts.add(new TextPart(e.name(), document, paragraphs(document)));
            }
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
                if (!names.add(e.getName())) {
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
        } catch (IOException | IllegalArgumentException e) {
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

    // ---------- XML ----------

    private static DocumentBuilder newBuilder() {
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
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new ErrorHandler() {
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
            });
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("không tải thực thể ngoài");
            });
            return builder;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Document parse(DocumentBuilder builder, RawEntry entry) {
        try {
            return builder.parse(new ByteArrayInputStream(entry.data()));
        } catch (SAXException e) {
            byte[] d = entry.data();
            boolean doctype = new String(d, UTF_8).contains("<!DOCTYPE") || new String(d, UTF_16LE).contains("<!DOCTYPE")
                    || new String(d, UTF_16BE).contains("<!DOCTYPE");
            throw doctype
                    ? new DocxTemplateException(Reason.DOCTYPE, entry.name() + " có DOCTYPE", e)
                    : new DocxTemplateException(Reason.INVALID_XML, entry.name() + " hỏng: " + e.getMessage(), e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            builder.reset();
        }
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

    /** Một đoạn {@code w:p}: các {@code w:t} đi tới được theo thứ tự, vị trí ranh giới, và chỗ điền tìm thấy. */
    private static final class Paragraph {

        private final Element element;
        private final List<Element> texts = new ArrayList<>();
        private final List<Integer> starts = new ArrayList<>();
        private final List<Integer> barriers = new ArrayList<>();
        private final StringBuilder joined = new StringBuilder();
        private final List<Occurrence> occurrences = new ArrayList<>();

        Paragraph(Element element) {
            this.element = element;
            walk(element);
            Matcher m = PLACEHOLDER.matcher(joined);
            while (m.find()) {
                int start = m.start();
                int end = m.end();
                boolean crossesBarrier = barriers.stream().anyMatch(b -> b > start && b < end);
                occurrences.add(new Occurrence(m.group(1), start, end, !crossesBarrier));
            }
            // lưới an toàn: w:t của đoạn này mà lối duyệt không đi tới (trong phần tử không được hỗ trợ)
            Set<Node> reached = Collections.newSetFromMap(new IdentityHashMap<>());
            reached.addAll(texts);
            StringBuilder unreached = new StringBuilder();
            NodeList all = element.getElementsByTagNameNS(element.getNamespaceURI(), "t");
            for (int i = 0; i < all.getLength(); i++) {
                Node t = all.item(i);
                if (!reached.contains(t) && nearestParagraph(t) == element) {
                    unreached.append(t.getTextContent());
                }
            }
            Matcher u = PLACEHOLDER.matcher(unreached);
            while (u.find()) {
                occurrences.add(new Occurrence(u.group(1), -1, -1, false));
            }
        }

        List<Occurrence> occurrences() {
            return occurrences;
        }

        private static Node nearestParagraph(Node node) {
            for (Node n = node.getParentNode(); n != null; n = n.getParentNode()) {
                if (n.getNodeType() == Node.ELEMENT_NODE && isWord(n) && "p".equals(n.getLocalName())) {
                    return n;
                }
            }
            return null;
        }

        private void walk(Node parent) {
            for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (c.getNodeType() != Node.ELEMENT_NODE) {
                    continue;
                }
                if (!isWord(c)) {
                    barriers.add(joined.length());
                    continue;
                }
                String name = c.getLocalName();
                if (name.equals("t")) {
                    texts.add((Element) c);
                    starts.add(joined.length());
                    joined.append(c.getTextContent());
                } else if (IGNORED.contains(name)) {
                    continue;
                } else if (CONTAINERS.contains(name)) {
                    walk(c);
                } else if (name.equals("fldSimple")) {
                    barriers.add(joined.length());
                    walk(c);
                    barriers.add(joined.length());
                } else {
                    barriers.add(joined.length());
                }
            }
        }

        /** Điền các chỗ điền được của đoạn; trả {@code true} nếu đã sửa cây DOM. */
        boolean fill(Map<String, List<Object>> values) {
            List<Occurrence> fillable = occurrences.stream().filter(Occurrence::fillable).toList();
            if (fillable.isEmpty()) {
                return false;
            }
            boolean changed = false;
            for (int i = 0; i < texts.size(); i++) {
                int ns = starts.get(i);
                String original = texts.get(i).getTextContent();
                int ne = ns + original.length();
                List<Object> pieces = new ArrayList<>();
                int cursor = ns;
                boolean touched = false;
                for (Occurrence o : fillable) {
                    if (o.end() <= ns || o.start() >= ne) {
                        continue;
                    }
                    touched = true;
                    if (o.start() >= ns) {
                        pieces.add(original.substring(cursor - ns, o.start() - ns));
                        pieces.addAll(values.get(o.name()));
                    }
                    cursor = Math.min(o.end(), ne);
                }
                if (!touched) {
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
                    markers.add(marker.localName);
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
