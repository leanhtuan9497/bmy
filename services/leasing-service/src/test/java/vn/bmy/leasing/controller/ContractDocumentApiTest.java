package vn.bmy.leasing.controller;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import vn.bmy.common.test.TestJwt;

/**
 * Mẫu hợp đồng của cơ sở và sinh tệp hợp đồng (kế hoạch 2e, việc 6; Q-49, Q-39, Q-53). Kho MinIO thật; hôm nay là
 * 04/12/2026 ({@link ActivationApiTest.FixedClock}). Mẫu thử dựng bằng mã (zip tối thiểu: loại nội dung, quan hệ gốc,
 * thân văn bản), mỗi trường một đoạn.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
@ExtendWith(OutputCaptureExtension.class)
class ContractDocumentApiTest extends LeasingFilesTestBase {

    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\r\n";
    static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";

    /** Bảng trường của brief việc 6 (đề xuất của nhóm xây), đúng thứ tự. */
    static final List<String> FIELDS = List.of("ten_chu_nha", "ten_co_so", "dia_chi_co_so", "ma_phong", "ten_phong",
            "ten_khach", "so_giay_to", "ngay_sinh", "quoc_tich", "dien_thoai", "email", "so_nguoi_o", "nguoi_o_cung",
            "ngay_bat_dau", "ngay_ket_thuc", "tien_thue", "tien_thue_bang_chu", "tien_coc", "tien_coc_bang_chu",
            "lich_dong_tien", "cac_khoan_phi", "ngay_lap", "ngay_lap_chu");

    static final String BAO = """
        {"fullName":"Phạm Quốc Bảo","phone":"0903202202","email":"bao@example.com",
         "idNumber":"079088001234","dateOfBirth":"1988-03-09","nationality":"Việt Nam"}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID ownerId;
    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        clean();
        ownerId = UUID.randomUUID();
        jdbc.update("""
                insert into owner_copy (id, name, kind, active, version, created_at, created_by, updated_at, updated_by)
                values (?, 'Trần Văn Chủ', 'INDIVIDUAL', true, 0, now(), 't', now(), 't')""", ownerId);
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Apartment Bình Minh', 'APARTMENT_BUILDING', '12 Đường Số 3, Phường 5', true, 0,
                        now(), 't', now(), 't')""", propertyId, ownerId);
        unitId = data.unit(propertyId, "P.202");
        String tenant = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(BAO)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(tenant, "$.id"));
    }

    @AfterEach void clean() {
        data.cleanUp();
        jdbc.update("delete from stored_file");
        jdbc.update("delete from tenant");
        jdbc.update("delete from owner_copy");
    }

    // ---------- dựng mẫu ----------

    static String p(String text) {
        return "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:p>";
    }

    static String body(String paragraphs) {
        return DECL + "<w:document xmlns:w=\"" + W + "\"><w:body>" + paragraphs + "<w:sectPr/></w:body></w:document>";
    }

    static String contentTypes() {
        return DECL + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\""
                + "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>";
    }

    static String rels(String relationships) {
        return DECL + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationships + "</Relationships>";
    }

    /** Tệp DOCX tối thiểu với thân {@code documentXml} và các phần thêm (tên → nội dung). */
    static byte[] docx(String documentXml, Map<String, byte[]> extra) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", contentTypes().getBytes(UTF_8));
        parts.put("_rels/.rels", rels("<Relationship Id=\"rId1\" Type=\"" + REL + "officeDocument\" "
                + "Target=\"word/document.xml\"/>").getBytes(UTF_8));
        parts.put("word/document.xml", documentXml.getBytes(UTF_8));
        parts.putAll(extra);
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, UTF_8)) {
            for (var part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static byte[] docx(String documentXml) {
        return docx(documentXml, Map.of());
    }

    /** Mẫu dùng mọi trường, mỗi trường một đoạn "tên: {{tên}}". */
    static byte[] allFieldsTemplate() {
        StringBuilder paragraphs = new StringBuilder(p("HỢP ĐỒNG THUÊ PHÒNG"));
        FIELDS.forEach(f -> paragraphs.append(p(f + ": {{" + f + "}}")));
        return docx(body(paragraphs.toString()));
    }

    static String documentXml(byte[] docx) throws IOException {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx), UTF_8)) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.getName().equals("word/document.xml")) {
                    return new String(zip.readAllBytes(), UTF_8);
                }
            }
        }
        throw new AssertionError("Không có word/document.xml");
    }

    // ---------- tải mẫu lên ----------

    private ResultActions requestTemplate(UUID property, String role, String fileName, String contentType, long size)
            throws Exception {
        return mvc.perform(post("/v1/properties/" + property + "/contract-template").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"fileName\":\"" + fileName + "\",\"contentType\":\""
                        + contentType + "\",\"sizeBytes\":" + size + "}"));
    }

    private static int put(String ticketJson, byte[] bytes) throws Exception {
        Map<String, String> headers = JsonPath.read(ticketJson, "$.headers");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(JsonPath.read(ticketJson, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes));
        headers.forEach((name, value) -> {
            if (!name.equalsIgnoreCase("content-length")) {
                request.header(name, value);
            }
        });
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    /** Xin vé (ADMIN), tải tệp lên kho; trả mã tệp (chưa báo xong). */
    private String uploadOnly(byte[] bytes, String fileName) throws Exception {
        String ticket = requestTemplate(propertyId, "ADMIN", fileName, DOCX, bytes.length)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(put(ticket, bytes)).isEqualTo(200);
        return JsonPath.read(ticket, "$.fileId");
    }

    private ResultActions complete(String fileId, String role) throws Exception {
        return mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles(role)));
    }

    /** Tải mẫu lên và báo xong (ADMIN); trả mã tệp. */
    private String uploadTemplate(byte[] bytes) throws Exception {
        String fileId = uploadOnly(bytes, "Mẫu hợp đồng.docx");
        complete(fileId, "ADMIN").andExpect(status().isOk());
        return fileId;
    }

    private ResultActions generate(UUID contract, String role) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/document").with(TestJwt.withRoles(role)));
    }

    private String keyOf(String fileId) {
        return jdbc.queryForObject("select object_key from stored_file where id = ?::uuid", String.class, fileId);
    }

    private static boolean existsOnStorage(String key) {
        try (var s3 = admin()) {
            s3.headObject(b -> b.bucket(BUCKET).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    private long attachedTemplates() {
        return data.count("select count(*) from stored_file where kind = 'contract-template' and status = 'ATTACHED' "
                + "and owner_id = ?", propertyId);
    }

    /** Hợp đồng nháp P.202 của Phạm Quốc Bảo: 01/06/2026 – 31/05/2027, 6.000.000, một người ở cùng. */
    private UUID draftContract(String feeOverridesJson) throws Exception {
        String body = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"2026-06-01\","
                + "\"endDate\":\"2027-05-31\",\"rentVnd\":6000000,"
                + "\"occupants\":[{\"fullName\":\"Phạm Thị Lan\",\"idNumber\":\"079190005678\",\"relation\":\"Vợ\"}]"
                + (feeOverridesJson == null ? "" : ",\"feeOverrides\":" + feeOverridesJson) + "}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    // ---------- trường ----------

    @Test void fieldsEndpointListsEveryFieldTheServiceFills() throws Exception {
        String json = mvc.perform(get("/v1/contract-template/fields").with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> names = JsonPath.read(json, "$[*].name");
        assertThat(names).containsExactlyElementsOf(FIELDS);
        List<String> descriptions = JsonPath.read(json, "$[*].description");
        List<String> examples = JsonPath.read(json, "$[*].example");
        assertThat(descriptions).allSatisfy(d -> assertThat(d).isNotBlank());
        assertThat(examples).allSatisfy(e -> assertThat(e).isNotNull());
        assertThat(descriptions.get(FIELDS.indexOf("tien_thue"))).contains("ngày bắt đầu");

        // Và ngược lại: mẫu dùng đúng mọi trường của danh sách được nhận, và sau khi sinh không còn chỗ điền nào.
        uploadTemplate(allFieldsTemplate());
        UUID contract = draftContract(null);
        byte[] out = generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        String xml = documentXml(out);
        assertThat(xml).doesNotContain("{{").doesNotContain("}}");
        for (String f : FIELDS) {
            assertThat(xml).contains(f + ": ");
        }
    }

    @Test void uploadTemplateThenGenerateFillsEveryField() throws Exception {
        data.sampleTariff(propertyId);
        UUID service = jdbc.queryForObject("select id from fee_item where property_id = ? and name = 'Phí dịch vụ'",
                UUID.class, propertyId);
        UUID water = jdbc.queryForObject("select id from fee_item where property_id = ? and name = 'Nước'",
                UUID.class, propertyId);
        String fileId = uploadTemplate(allFieldsTemplate());
        mvc.perform(get("/v1/properties/" + propertyId + "/contract-template").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.fileId").value(fileId))
           .andExpect(jsonPath("$.fileName").value("Mẫu hợp đồng.docx"))
           .andExpect(jsonPath("$.uploadedBy").value("test-user"))
           .andExpect(jsonPath("$.uploadedAt").isNotEmpty())
           .andExpect(jsonPath("$.fields.length()").value(FIELDS.size()))
           .andExpect(jsonPath("$.fields[0]").value("cac_khoan_phi"));

        UUID contract = draftContract("[{\"feeItemId\":\"" + service + "\",\"mode\":\"OVERRIDE\",\"rates\":"
                + "[{\"effectiveFrom\":\"2026-06-01\",\"unitPriceVnd\":250000}]},"
                + "{\"feeItemId\":\"" + water + "\",\"mode\":\"EXCLUDED\"}]");
        byte[] out = generate(contract, "ADMIN").andExpect(status().isOk())
                .andExpect(content().contentType(DOCX))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();
        String xml = documentXml(out);
        assertThat(xml).doesNotContain("{{")
                .contains("ten_chu_nha: Trần Văn Chủ")
                .contains("ten_co_so: Apartment Bình Minh")
                .contains("dia_chi_co_so: 12 Đường Số 3, Phường 5")
                .contains("ma_phong: P.202")
                .contains("ten_phong: Phòng P.202")
                .contains("ten_khach: Phạm Quốc Bảo")
                .contains("so_giay_to: 079088001234")
                .contains("ngay_sinh: 09/03/1988")
                .contains("quoc_tich: Việt Nam")
                .contains("dien_thoai: 0903202202")
                .contains("email: bao@example.com")
                .contains("so_nguoi_o: 2")
                .contains("nguoi_o_cung: Phạm Thị Lan, 079190005678, Vợ")
                .contains("ngay_bat_dau: 01/06/2026")
                .contains("ngay_ket_thuc: 31/05/2027")
                .contains("tien_thue: 6.000.000")
                .contains("tien_thue_bang_chu: Sáu triệu đồng")
                .contains("tien_coc: 6.000.000")
                .contains("tien_coc_bang_chu: Sáu triệu đồng")
                .contains("lich_dong_tien: Trả trước, hạn đóng ngày 5 hằng tháng")
                .contains("ngay_lap: 04/12/2026")
                .contains("ngay_lap_chu: ngày 04 tháng 12 năm 2026");
        // Phí: điện bậc thang ghi câu cố định; nước bị hợp đồng bỏ; phí dịch vụ theo giá ghi đè; gửi xe số lượng 0 thì
        // không thu nên không ghi. Mỗi khoản một dòng (w:br).
        assertThat(xml).contains("cac_khoan_phi: Điện: theo bảng giá bậc thang của cơ sở")
                .contains("Phí dịch vụ: 250.000 đồng/tháng")
                .doesNotContain("Nước:").doesNotContain("300.000").doesNotContain("Gửi xe");
        assertThat(xml).containsPattern("Điện: theo bảng giá bậc thang của cơ sở</w:t><w:br/><w:t[^>]*>Phí dịch vụ");
        // Không lưu gì: chỉ còn đúng tệp mẫu.
        assertThat(data.count("select count(*) from stored_file")).isEqualTo(1);
    }

    @Test void controlCharactersAreStrippedFromValues() throws Exception {
        uploadTemplate(docx(body(p("{{ten_khach}}|{{nguoi_o_cung}}"))));
        UUID contract = draftContract(null);
        jdbc.update("update tenant set full_name = ? where id = ?", "Phạm\u0001 Quốc\u000B Bảo\uFFFF", tenantId);
        jdbc.update("update contract_occupant set relation = ? where contract_id = ?", "V\u0002ợ\r", contract);
        String xml = documentXml(generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray());
        assertThat(xml).contains("Phạm Quốc Bảo|Phạm Thị Lan, 079190005678, Vợ");
    }

    // ---------- từ chối mẫu ----------

    @Test void templateWithUnknownFieldIs422AndNotAttached() throws Exception {
        String fileId = uploadOnly(docx(body(p("{{ten_khach}}") + p("{{so_tai_khoan}} {{chu_ky}}"))),
                "Mẫu.docx");
        String key = keyOf(fileId);
        complete(fileId, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("TEMPLATE_INVALID"))
           .andExpect(jsonPath("$.reason").value("UNKNOWN_FIELD"))
           .andExpect(jsonPath("$.fields.length()").value(2))
           .andExpect(jsonPath("$.fields[0]").value("chu_ky"))
           .andExpect(jsonPath("$.fields[1]").value("so_tai_khoan"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("{{so_tai_khoan}}")));
        assertThat(attachedTemplates()).isZero();
        assertThat(jdbc.queryForObject("select status from stored_file where id = ?::uuid", String.class, fileId))
                .isEqualTo("PENDING");
        assertThat(existsOnStorage(key)).isFalse();
        mvc.perform(get("/v1/properties/" + propertyId + "/contract-template").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TEMPLATE_NOT_FOUND"));
    }

    @Test void macroTemplateIs422() throws Exception {
        byte[] macro = docx(body(p("{{ten_khach}}")), Map.of("word/vbaProject.bin", new byte[] {1, 2, 3}));
        String fileId = uploadOnly(macro, "Mẫu.docx");
        String key = keyOf(fileId);
        complete(fileId, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.code").value("TEMPLATE_INVALID"))
           .andExpect(jsonPath("$.reason").value("MACRO_ENABLED"))
           .andExpect(jsonPath("$.fields").doesNotExist())
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("macro")));
        assertThat(attachedTemplates()).isZero();
        assertThat(existsOnStorage(key)).isFalse();
    }

    @Test void unfillableMalformedExternalAndBrokenTemplatesAre422WithReason() throws Exception {
        // Chỗ điền vắt qua tab: không điền được.
        String tab = uploadOnly(docx(body("<w:p><w:r><w:t>{{ten_</w:t><w:tab/><w:t>khach}}</w:t></w:r></w:p>")),
                "a.docx");
        complete(tab, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.reason").value("UNFILLABLE_PLACEHOLDER"))
           .andExpect(jsonPath("$.fields[0]").value("ten_khach"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("liền một mạch")));
        // Sai dạng.
        String malformed = uploadOnly(docx(body(p("{{ Ten_Khach }}"))), "b.docx");
        complete(malformed, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.reason").value("MALFORMED_PLACEHOLDER"))
           .andExpect(jsonPath("$.fields[0]").value("{{ Ten_Khach }}"));
        // Gắn mẫu Word bên ngoài (R11): từ chối, lời nhắn chỉ cách gỡ mẫu đính kèm.
        byte[] attached = docx(body(p("{{ten_khach}}")), Map.of("word/_rels/settings.xml.rels", rels(
                "<Relationship Id=\"rId1\" Type=\"" + REL + "attachedTemplate\" "
                        + "Target=\"file:///C:/Mau/HopDong.dotx\" TargetMode=\"External\"/>").getBytes(UTF_8)));
        String external = uploadOnly(attached, "c.docx");
        complete(external, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.reason").value("EXTERNAL_RELATIONSHIP"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Document Template")))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                   org.hamcrest.Matchers.containsString("TargetMode"))));
        // Không phải zip.
        String broken = uploadOnly("không phải tệp Word".getBytes(UTF_8), "d.docx");
        complete(broken, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.reason").value("NOT_ZIP"));
        assertThat(attachedTemplates()).isZero();
    }

    @Test void uploadRequestIsValidated() throws Exception {
        requestTemplate(propertyId, "ADMIN", "mau.pdf", DOCX, 1000).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        requestTemplate(propertyId, "ADMIN", "mau.docx", "application/pdf", 1000).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        requestTemplate(propertyId, "ADMIN", "mau.docx", DOCX, 2 * 1024 * 1024 + 1).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        requestTemplate(UUID.randomUUID(), "ADMIN", "mau.docx", DOCX, 1000).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        assertThat(data.count("select count(*) from stored_file")).isZero();
        requestTemplate(propertyId, "ADMIN", "MẪU HĐ.DOCX", DOCX, 2 * 1024 * 1024).andExpect(status().isCreated());
    }

    // ---------- quyền ----------

    @Test void staffCannotUploadOrDeleteTemplate() throws Exception {
        requestTemplate(propertyId, "STAFF", "mau.docx", DOCX, 1000).andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        String pending = uploadOnly(allFieldsTemplate(), "mau.docx");
        complete(pending, "STAFF").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(attachedTemplates()).isZero();
        complete(pending, "ADMIN").andExpect(status().isOk());
        mvc.perform(delete("/v1/files/" + pending).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(attachedTemplates()).isEqualTo(1);
        String key = keyOf(pending);
        mvc.perform(delete("/v1/files/" + pending).with(TestJwt.withRoles("ADMIN"))).andExpect(status().isNoContent());
        assertThat(attachedTemplates()).isZero();
        assertThat(existsOnStorage(key)).isFalse();
        mvc.perform(get("/v1/properties/" + propertyId + "/contract-template").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TEMPLATE_NOT_FOUND"));
    }

    @Test void staffCanGenerate() throws Exception {
        uploadTemplate(docx(body(p("Bên thuê: {{ten_khach}}"))));
        UUID contract = draftContract(null);
        String xml = documentXml(generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray());
        assertThat(xml).contains("Bên thuê: Phạm Quốc Bảo");
        mvc.perform(get("/v1/contract-template/fields").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
        mvc.perform(get("/v1/properties/" + propertyId + "/contract-template").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.fields[0]").value("ten_khach"));
    }

    // ---------- một mẫu hiện hành ----------

    @Test void newTemplateReplacesOld() throws Exception {
        String old = uploadTemplate(docx(body(p("Mẫu cũ {{ten_khach}}"))));
        String oldKey = keyOf(old);
        String fresh = uploadTemplate(docx(body(p("Mẫu mới {{ten_khach}}"))));
        assertThat(attachedTemplates()).isEqualTo(1);
        assertThat(data.count("select count(*) from stored_file where id = ?::uuid", old)).isZero();
        assertThat(existsOnStorage(oldKey)).isFalse();
        assertThat(existsOnStorage(keyOf(fresh))).isTrue();
        UUID contract = draftContract(null);
        String xml = documentXml(generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray());
        assertThat(xml).contains("Mẫu mới Phạm Quốc Bảo").doesNotContain("Mẫu cũ");
    }

    @Test void concurrentCompletesLeaveExactlyOneTemplate() throws Exception {
        for (int round = 0; round < 3; round++) {
            String a = uploadOnly(docx(body(p("A {{ten_khach}}"))), "a.docx");
            String b = uploadOnly(docx(body(p("B {{ten_khach}}"))), "b.docx");
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                List<Future<Integer>> results = new ArrayList<>();
                for (String id : List.of(a, b)) {
                    Callable<Integer> call = () -> {
                        start.await();
                        return complete(id, "ADMIN").andReturn().getResponse().getStatus();
                    };
                    results.add(pool.submit(call));
                }
                start.countDown();
                for (Future<Integer> r : results) {
                    assertThat(r.get(30, TimeUnit.SECONDS)).isEqualTo(200);
                }
            } finally {
                pool.shutdownNow();
            }
            assertThat(attachedTemplates()).isEqualTo(1);
            assertThat(data.count("select count(*) from stored_file where kind = 'contract-template'")).isEqualTo(1);
            String survivor = jdbc.queryForObject("select id::text from stored_file where kind = 'contract-template'",
                    String.class);
            String gone = survivor.equals(a) ? b : a;
            assertThat(survivor).isIn(a, b);
            assertThat(existsOnStorage(keyOf(survivor))).isTrue();
            assertThat(data.count("select count(*) from stored_file where id = ?::uuid", gone)).isZero();
        }
    }

    // ---------- sinh tệp ----------

    @Test void generateWithoutTemplateIs409() throws Exception {
        UUID contract = draftContract(null);
        mvc.perform(post("/v1/contracts/" + contract + "/document").with(TestJwt.withRoles("STAFF")).accept(DOCX))
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("TEMPLATE_NOT_FOUND"));
        generate(UUID.randomUUID(), "STAFF").andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void generateForCancelledContractIs409() throws Exception {
        uploadTemplate(docx(body(p("{{ten_khach}}"))));
        UUID contract = draftContract(null);
        mvc.perform(post("/v1/contracts/" + contract + "/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        generate(contract, "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_CANCELLED"));
    }

    @Test void generatedFileNameIsUtf8Safe() throws Exception {
        uploadTemplate(docx(body(p("{{ma_phong}}"))));
        UUID odd = data.unit(propertyId, "Đỏ/1 \"A\"");
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"unitId\":\"" + odd + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"2027-01-15\","
                        + "\"rentVnd\":6000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID contract = UUID.fromString(JsonPath.read(json, "$.id"));
        String disposition = generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getHeader("Content-Disposition");
        assertThat(disposition).startsWith("attachment; filename=\"").contains("filename*=UTF-8''");
        String fallback = disposition.substring(disposition.indexOf("filename=\"") + 10,
                disposition.indexOf('"', disposition.indexOf("filename=\"") + 10));
        assertThat(fallback).matches("[\\x20-\\x7E]+").doesNotContain("/").doesNotContain("\\")
                .startsWith("hop-dong-").endsWith("-20270115.docx");
        String encoded = disposition.substring(disposition.indexOf("filename*=UTF-8''") + 17);
        assertThat(encoded).matches("[A-Za-z0-9%!#$&+\\-.^_`|~]+");
        assertThat(URLDecoder.decode(encoded.replace("+", "%2B"), UTF_8)).isEqualTo("hop-dong-Đỏ-1 -A--20270115.docx");

        // Mã phòng thường: tên đúng mẫu brief.
        UUID plain = draftContract(null);
        assertThat(generate(plain, "STAFF").andReturn().getResponse().getHeader("Content-Disposition"))
                .contains("filename=\"hop-dong-P.202-20260601.docx\"");
    }

    @Test void generateForImportedContractWorks() throws Exception {
        uploadTemplate(allFieldsTemplate());
        UUID other = data.unit(propertyId, "P.203");
        UUID contract = data.importContract(other, tenantId, "2026-05-01", null, 6_000_000, "2026-11-30", null, null,
                null);
        String xml = documentXml(generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray());
        assertThat(xml).doesNotContain("{{")
                .contains("ma_phong: P.203")
                .contains("ngay_bat_dau: 01/05/2026")
                .contains("ngay_ket_thuc: không thời hạn")
                .contains("tien_coc: 6.000.000")
                .contains("tien_coc_bang_chu: Sáu triệu đồng")
                .contains("so_nguoi_o: 1")
                .contains("cac_khoan_phi: <")   // không có khoản phí nào: chuỗi rỗng
                .contains("nguoi_o_cung: <");
    }

    @Test void storedTemplateThatNoLongerPassesIs409(CapturedOutput output) throws Exception {
        // Mẫu đã gắn từ trước nhưng nay có trường hệ thống không còn biết (ghi thẳng vào kho và bảng).
        String key = "leasing/contract-template/" + UUID.randomUUID();
        byte[] stale = docx(body(p("{{ten_khach}} {{truong_da_bo}}")));
        try (var s3 = admin()) {
            s3.putObject(b -> b.bucket(BUCKET).key(key).contentType(DOCX), RequestBody.fromBytes(stale));
        }
        UUID fileId = UUID.randomUUID();
        jdbc.update("""
                insert into stored_file (id, object_key, kind, owner_type, owner_id, label, content_type, size_bytes,
                                         status, attached_at, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'contract-template', 'PROPERTY', ?, 'cu.docx', ?, ?, 'ATTACHED', now(),
                        now(), 't', now(), 't')""", fileId, key, propertyId, DOCX, stale.length);
        UUID contract = draftContract(null);
        generate(contract, "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TEMPLATE_INVALID"))
           .andExpect(jsonPath("$.reason").value("UNKNOWN_FIELD"))
           .andExpect(jsonPath("$.fields[0]").value("truong_da_bo"));
        assertThat(output.getAll()).contains("WARN").contains(contract.toString()).contains(fileId.toString())
                .doesNotContain("Phạm Quốc Bảo");
    }

    @Test void logLineHasNoPersonalData(CapturedOutput output) throws Exception {
        uploadTemplate(allFieldsTemplate());
        UUID contract = draftContract(null);
        int before = output.getAll().length();
        generate(contract, "STAFF").andExpect(status().isOk());
        String log = output.getAll().substring(before);
        assertThat(log).contains("Sinh tệp hợp đồng " + contract + " bởi test-user")
                .doesNotContain("Phạm Quốc Bảo").doesNotContain("0903202202").doesNotContain("079088001234")
                .doesNotContain("bao@example.com").doesNotContain("Phạm Thị Lan").doesNotContain("Mẫu hợp đồng.docx")
                .doesNotContain("6.000.000");
        assertThat(log.lines().filter(l -> l.contains(contract.toString())).count()).isEqualTo(1);
    }
}
