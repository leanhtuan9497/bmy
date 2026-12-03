package vn.bmy.leasing.controller;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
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

import javax.sql.DataSource;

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
import vn.bmy.leasing.service.FillPermits;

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
    @Autowired DataSource dataSource;
    @Autowired FillPermits permits;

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
        return uploadOnly(propertyId, bytes, fileName);
    }

    private String uploadOnly(UUID property, byte[] bytes, String fileName) throws Exception {
        String ticket = requestTemplate(property, "ADMIN", fileName, DOCX, bytes.length)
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

    @Test void ownerViewerAndTenantCannotGenerate() throws Exception {
        uploadTemplate(docx(body(p("Bên thuê: {{ten_khach}}"))));
        UUID contract = draftContract(null);
        for (String role : List.of("OWNER_VIEWER", "TENANT")) {
            generate(contract, role).andExpect(status().isForbidden())
               .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
               .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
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
        String problem = generate(contract, "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TEMPLATE_INVALID"))
           .andExpect(jsonPath("$.reason").value("UNKNOWN_FIELD"))
           .andExpect(jsonPath("$.fields[0]").value("truong_da_bo"))
           .andReturn().getResponse().getContentAsString();
        String detail = JsonPath.read(problem, "$.detail");
        assertThat(detail).startsWith("Mẫu hợp đồng hiện hành của cơ sở không dùng được nữa")
                .contains("nhờ quản trị tải mẫu mới ở màn Cài đặt").doesNotContain("/v1/");
        assertThat(detail.split("tải mẫu mới", -1)).hasSize(2);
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

    // ---------- vòng sửa 1 ----------

    /** Chữ của {@code word/document.xml}: ngắt dòng thành {@code \n}, bỏ thẻ. */
    static String text(String xml) {
        String body = xml.substring(xml.indexOf("<w:body>"));
        return body.replace("<w:br/>", "\n").replaceAll("<[^>]+>", "").strip();
    }

    /** Giữ hết chỗ của {@link FillPermits} (2 trong context test) tới khi {@code release} mở. */
    private ExecutorService holdAllPermits(CountDownLatch release) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch held = new CountDownLatch(2);
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> permits.call(() -> {
                held.countDown();
                try {
                    release.await(60, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
        }
        assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
        return pool;
    }

    private UUID otherProperty(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""", id, ownerId, name);
        return id;
    }

    private UUID draftOn(UUID unit, String start, String end) throws Exception {
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start + "\""
                + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":6000000}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private String fees(UUID contract) throws Exception {
        return text(documentXml(generate(contract, "STAFF").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray()));
    }

    @Test void templateValidationGoesThroughFillPermits() throws Exception {
        uploadTemplate(docx(body(p("{{ten_khach}}"))));
        UUID contract = draftContract(null);
        String pending = uploadOnly(docx(body(p("Mới {{ten_khach}}"))), "moi.docx");
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService holders = holdAllPermits(release);
        try {
            complete(pending, "ADMIN").andExpect(status().isServiceUnavailable())
               .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
               .andExpect(jsonPath("$.code").value("DOCUMENT_BUSY"));
            assertThat(jdbc.queryForObject("select status from stored_file where id = ?::uuid", String.class, pending))
                    .isEqualTo("PENDING");
            generate(contract, "STAFF").andExpect(status().isServiceUnavailable())
               .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
               .andExpect(jsonPath("$.code").value("DOCUMENT_BUSY"));
        } finally {
            release.countDown();
            holders.shutdown();
        }
        // Tệp vẫn còn trên kho: báo xong lại thì được, mẫu mới thay mẫu cũ.
        complete(pending, "ADMIN").andExpect(status().isOk());
        assertThat(attachedTemplates()).isEqualTo(1);
        assertThat(fees(contract)).contains("Mới Phạm Quốc Bảo");
    }

    @Test void propertyLockAndFileRowAreNotHeldDuringValidation() throws Exception {
        String pending = uploadOnly(allFieldsTemplate(), "mau.docx");
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService holders = holdAllPermits(release);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> completing = caller.submit(() -> complete(pending, "ADMIN").andReturn().getResponse()
                    .getStatus());
            // Lượt báo xong đang chờ chỗ để kiểm mẫu (bước kiểm), chưa ở bước gắn.
            await().atMost(java.time.Duration.ofSeconds(4)).until(() -> permits.queueLength() == 1);
            try (var connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (var lock = connection.prepareStatement(
                        "select pg_try_advisory_xact_lock(hashtextextended('leasing.property:' || cast(? as text), 0))")) {
                    lock.setObject(1, propertyId);
                    try (var rs = lock.executeQuery()) {
                        assertThat(rs.next()).isTrue();
                        assertThat(rs.getBoolean(1)).as("khóa cơ sở không bị giữ khi kiểm mẫu").isTrue();
                    }
                }
                try (var row = connection.prepareStatement("select id from stored_file where id = ? for update nowait")) {
                    row.setObject(1, UUID.fromString(pending));
                    try (var rs = row.executeQuery()) {
                        assertThat(rs.next()).as("dòng tệp không bị khóa khi kiểm mẫu").isTrue();
                    }
                }
                connection.rollback();
            }
            // Hai phép kiểm trên chạy khi lượt báo xong còn đang chờ chỗ (chờ tối đa 1 giây trong test), không phải sau
            // khi nó đã bỏ cuộc: nếu không thì phép thử này không chứng minh gì.
            assertThat(permits.queueLength()).as("lượt báo xong vẫn đang chờ chỗ khi kiểm xong").isEqualTo(1);
            release.countDown();
            assertThat(completing.get(30, TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            release.countDown();
            holders.shutdown();
            caller.shutdownNow();
        }
        assertThat(attachedTemplates()).isEqualTo(1);
    }

    @Test void completingAgainAfterRejectionIs409FileNotUploaded() throws Exception {
        String fileId = uploadOnly(docx(body(p("{{khong_co}}"))), "a.docx");
        complete(fileId, "ADMIN").andExpect(status().isUnprocessableEntity());
        complete(fileId, "ADMIN").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_NOT_UPLOADED"));
        assertThat(attachedTemplates()).isZero();
    }

    @Test void generateAfterAdminDeleteIs409() throws Exception {
        String fileId = uploadTemplate(docx(body(p("{{ten_khach}}"))));
        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("ADMIN"))).andExpect(status().isNoContent());
        generate(draftContract(null), "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TEMPLATE_NOT_FOUND"));
    }

    @Test void templateObjectMissingAtGenerationIs409WithWarn(CapturedOutput output) throws Exception {
        String fileId = uploadTemplate(docx(body(p("{{ten_khach}}"))));
        String key = keyOf(fileId);
        try (var s3 = admin()) {
            s3.deleteObject(b -> b.bucket(BUCKET).key(key));
        }
        UUID contract = draftContract(null);
        generate(contract, "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TEMPLATE_NOT_FOUND"));
        assertThat(output.getAll()).contains("WARN").contains("Không thấy tệp của mẫu hợp đồng " + fileId)
                .contains(contract.toString()).doesNotContain(key);
    }

    @Test void activeContractWithSecondRentPeriodPrintsStartDatePrice() throws Exception {
        uploadTemplate(docx(body(p("{{tien_thue}}|{{tien_thue_bang_chu}}"))));
        UUID contract = draftContract(null);
        mvc.perform(post("/v1/contracts/" + contract + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(post("/v1/contracts/" + contract + "/rent-periods").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2027-01-01\",\"rentVnd\":6500000,\"version\":" + version + "}"))
                .andExpect(status().is2xxSuccessful());
        assertThat(data.count("select count(*) from rent_period where contract_id = ?", contract)).isEqualTo(2);
        assertThat(fees(contract)).contains("6.000.000|Sáu triệu đồng").doesNotContain("6.500.000");
    }

    @Test void templateOfUnknownPropertyIs404() throws Exception {
        mvc.perform(get("/v1/properties/" + UUID.randomUUID() + "/contract-template").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
    }

    @Test void fileNameWithControlOrBidiCharactersIs400() throws Exception {
        // tên viết dạng thoát JSON (\\uXXXX) để thân là JSON hợp lệ; ký tự tới máy chủ nguyên vẹn
        for (String name : List.of("hop\\u202Excod.docx", "a\\u0085b.docx", "\\u200Ea.docx", "\\u2066a\\u2069.docx",
                "a\\u200Fb.docx", "a\\u0007.docx", "a\\u2028b.docx")) {
            requestTemplate(propertyId, "ADMIN", name, DOCX, 1000).andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        assertThat(data.count("select count(*) from stored_file")).isZero();
    }

    @Test void feeLinesCoverEveryKind() throws Exception {
        uploadTemplate(docx(body(p("{{cac_khoan_phi}}"))));
        data.fee(propertyId, """
                {"name":"Điện","kind":"METERED_FLAT","meterType":"ELECTRICITY",
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":3500}}""");
        data.fee(propertyId, """
                {"name":"Nước","kind":"METERED_FLAT","meterType":"WATER",
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":17000}}""");
        data.fee(propertyId, """
                {"name":"Rác","kind":"PER_HEAD","rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":30000}}""");
        data.fee(propertyId, """
                {"name":"Gửi xe","kind":"FIXED","defaultQuantity":2,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":100000}}""");
        UUID service = data.fee(propertyId, """
                {"name":"Phí dịch vụ","kind":"FIXED","defaultQuantity":1,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":300000}}""");
        UUID internet = data.fee(propertyId, """
                {"name":"Internet","kind":"FIXED","defaultQuantity":1,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":150000}}""");
        // Ghi đè có hiệu lực sau ngày lấy giá (hôm nay 04/12/2026): vẫn in giá của cơ sở.
        UUID contract = draftContract("[{\"feeItemId\":\"" + service + "\",\"mode\":\"OVERRIDE\",\"rates\":"
                + "[{\"effectiveFrom\":\"2027-01-01\",\"unitPriceVnd\":250000}]}]");
        // Khoản đã ngừng từ hôm nay: không in.
        mvc.perform(post("/v1/fees/" + internet + "/end").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"endedOn\":\"2026-12-04\",\"version\":0}")).andExpect(status().isOk());

        assertThat(fees(contract)).isEqualTo("Điện: 3.500 đồng/kWh\nNước: 17.000 đồng/m³\n"
                + "Gửi xe: 100.000 đồng/tháng × 2\nPhí dịch vụ: 300.000 đồng/tháng\nRác: 30.000 đồng/người/tháng");
    }

    // ---------- đợt sửa cuối kế hoạch 2e ----------

    @Test void storageFailureReadingTemplateIs503NotA500(CapturedOutput output) throws Exception {
        // Đọc tệp mẫu trên kho hỏng (ở đây: tệp trên kho lớn hơn kích thước đã ghi, kho từ chối đọc quá giới hạn):
        // 503 STORAGE_UNAVAILABLE dạng problem+json, khi sinh tệp và khi xem mẫu.
        String fileId = uploadTemplate(docx(body(p("Bên thuê: {{ten_khach}}"))));
        jdbc.update("update stored_file set size_bytes = 10 where id = ?::uuid", fileId);
        UUID contract = draftContract(null);
        generate(contract, "STAFF").andExpect(status().isServiceUnavailable())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("STORAGE_UNAVAILABLE"));
        mvc.perform(get("/v1/properties/" + propertyId + "/contract-template").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isServiceUnavailable())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("STORAGE_UNAVAILABLE"));
        assertThat(output.getAll()).contains("WARN").contains(fileId).contains(contract.toString())
                .doesNotContain("Phạm Quốc Bảo");
        // chỗ của FillPermits đã được trả
        assertThat(permits.call(() -> "còn chỗ")).isEqualTo("còn chỗ");
    }

    @Test void filledTextOverTheLimitIs409TooLargeAtGeneration() throws Exception {
        // 2.000 chỗ điền (đúng giới hạn, mẫu được nhận); địa chỉ cơ sở 1.001 ký tự: chữ điền vào 2.002.000 > 2.000.000.
        uploadTemplate(docx(body(p("{{dia_chi_co_so}}".repeat(2_000)))));
        jdbc.update("update property_copy set address = ? where id = ?", "x".repeat(1_001), propertyId);
        UUID contract = draftContract(null);
        String problem = generate(contract, "STAFF").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TEMPLATE_INVALID"))
           .andExpect(jsonPath("$.reason").value("TOO_LARGE"))
           .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(problem, "$.detail")).contains("2.000.000").contains("tải mẫu mới");
        // địa chỉ ngắn lại thì sinh được
        jdbc.update("update property_copy set address = ? where id = ?", "x".repeat(1_000), propertyId);
        generate(contract, "STAFF").andExpect(status().isOk());
    }

    @Test void templateWithPlaceholderInFootnoteIs422AtUpload() throws Exception {
        String footnotes = DECL + "<w:footnotes xmlns:w=\"" + W + "\"><w:footnote w:id=\"1\">" + p("{{ten_khach}}")
                + "</w:footnote></w:footnotes>";
        String fileId = uploadOnly(docx(body(p("{{ten_khach}}")), Map.of("word/footnotes.xml", footnotes.getBytes(UTF_8))),
                "a.docx");
        complete(fileId, "ADMIN").andExpect(status().isUnprocessableEntity())
           .andExpect(jsonPath("$.reason").value("UNFILLABLE_PLACEHOLDER"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("chú thích cuối trang")));
        assertThat(attachedTemplates()).isZero();
    }

    @Test void feePriceDateIsStartForFutureAndEndForPastContracts() throws Exception {
        UUID property = otherProperty("Villa");
        String template = uploadOnly(property, docx(body(p("{{cac_khoan_phi}}"))), "mau.docx");
        complete(template, "ADMIN").andExpect(status().isOk());
        // Điện bậc thang chỉ có giá từ 01/03/2027: trước đó không có giá nên không in.
        data.fee(property, """
                {"name":"Điện","kind":"METERED_TIERED","meterType":"ELECTRICITY","rate":{"effectiveFrom":"2027-03-01",
                 "tiers":[{"upTo":100,"priceVnd":2000},{"upTo":null,"priceVnd":3000}]}}""");
        UUID service = data.fee(property, """
                {"name":"Phí dịch vụ","kind":"FIXED","defaultQuantity":1,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":300000}}""");
        mvc.perform(post("/v1/fees/" + service + "/rates").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2026-11-15\",\"unitPriceVnd\":320000}")).andExpect(status().isCreated());
        mvc.perform(post("/v1/fees/" + service + "/rates").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2027-01-15\",\"unitPriceVnd\":350000}")).andExpect(status().isCreated());

        // Bắt đầu sau hôm nay: giá tại ngày bắt đầu 01/02/2027.
        UUID future = draftOn(data.unit(property, "V.1"), "2027-02-01", null);
        assertThat(fees(future)).isEqualTo("Phí dịch vụ: 350.000 đồng/tháng");
        // Bắt đầu từ trước, đang chạy: giá hôm nay.
        UUID current = draftOn(data.unit(property, "V.2"), "2026-06-01", null);
        assertThat(fees(current)).isEqualTo("Phí dịch vụ: 320.000 đồng/tháng");
        // Đã kết thúc 31/10/2026: giá tại ngày cuối hợp đồng.
        UUID past = draftOn(data.unit(property, "V.3"), "2025-11-01", "2026-10-31");
        assertThat(fees(past)).isEqualTo("Phí dịch vụ: 300.000 đồng/tháng");
        // Bậc thang có giá từ 01/03/2027: hợp đồng bắt đầu 01/04/2027 thì in câu cố định.
        UUID later = draftOn(data.unit(property, "V.4"), "2027-04-01", null);
        assertThat(fees(later)).isEqualTo("Điện: theo bảng giá bậc thang của cơ sở\nPhí dịch vụ: 350.000 đồng/tháng");
    }
}
