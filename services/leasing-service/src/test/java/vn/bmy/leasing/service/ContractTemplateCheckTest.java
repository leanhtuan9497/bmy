package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static vn.bmy.leasing.service.DocxTemplateTest.END;
import static vn.bmy.leasing.service.DocxTemplateTest.REL;
import static vn.bmy.leasing.service.DocxTemplateTest.body;
import static vn.bmy.leasing.service.DocxTemplateTest.docx;
import static vn.bmy.leasing.service.DocxTemplateTest.field;
import static vn.bmy.leasing.service.DocxTemplateTest.fieldDoc;
import static vn.bmy.leasing.service.DocxTemplateTest.p;
import static vn.bmy.leasing.service.DocxTemplateTest.r;
import static vn.bmy.leasing.service.DocxTemplateTest.rels;
import static vn.bmy.leasing.service.DocxTemplateTest.withPart;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import vn.bmy.leasing.exception.TemplateInvalidException;

/**
 * Lời nhắn của {@link ContractTemplateCheck} theo mã lý do và chi tiết ({@code detailKind}, {@code detail}) của
 * {@link vn.bmy.leasing.exception.DocxTemplateException} (kế hoạch 2e, việc 5, vòng sửa 2). Java thuần; mẫu dựng bằng
 * các hàm của {@link DocxTemplateTest}.
 */
class ContractTemplateCheckTest {

    static TemplateInvalidException rejected(byte[] docx) {
        TemplateInvalidException e = catchThrowableOfType(TemplateInvalidException.class,
                () -> ContractTemplateCheck.check(docx, HttpStatus.UNPROCESSABLE_ENTITY));
        assertThat(e).isNotNull();
        return e;
    }

    static byte[] externalRelationship(String type, String target) {
        return withPart("word/_rels/document.xml.rels", rels("<Relationship Id=\"rId7\" Type=\"" + REL + type
                + "\" Target=\"" + target + "\" TargetMode=\"External\"/>"));
    }

    @Test
    void attachedTemplateTellsHowToDetach() {
        TemplateInvalidException e = rejected(withPart("word/_rels/settings.xml.rels", rels("<Relationship Id=\"rId1\" Type=\""
                + REL + "attachedTemplate\" Target=\"file:///C:/Mau/HopDong.dotx\" TargetMode=\"External\"/>")));
        assertThat(e.getReason()).isEqualTo("EXTERNAL_RELATIONSHIP");
        assertThat(e.getMessage()).contains("Developer → Document Template").doesNotContain("Link to File");
    }

    @Test
    void linkedImageTellsToInsertARealPicture() {
        TemplateInvalidException e = rejected(externalRelationship("image", "file:///C:/anh.png"));
        assertThat(e.getReason()).isEqualTo("EXTERNAL_RELATIONSHIP");
        assertThat(e.getMessage()).contains("chèn ảnh thật, không dùng Link to File").doesNotContain("Document Template");
    }

    @Test
    void badHyperlinkNamesTheAllowedSchemes() {
        TemplateInvalidException e = rejected(externalRelationship("hyperlink", "file:///C:/x.docx"));
        assertThat(e.getMessage()).contains("http", "https", "mailto", "tel");
        TemplateInvalidException field = rejected(fieldDoc("HYPERLINK \"file:///C:/x.docx\""));
        assertThat(field.getReason()).isEqualTo("EXTERNAL_RELATIONSHIP");
        assertThat(field.getMessage()).contains("mailto");
    }

    @Test
    void otherExternalRelationshipIsGeneric() {
        TemplateInvalidException e = rejected(externalRelationship("subDocument", "file:///C:/con.docx"));
        assertThat(e.getMessage()).contains("ngoài tệp").contains("subDocument")
                .doesNotContain("Document Template").doesNotContain("Link to File");
    }

    @Test
    void chartOrEmbeddedPackageSaysNotSupported() {
        TemplateInvalidException e = rejected(withPart("word/charts/_rels/chart1.xml.rels", rels("<Relationship Id=\"rId1\" Type=\""
                + REL + "package\" Target=\"../embeddings/Microsoft_Excel_Worksheet.xlsx\"/>")));
        assertThat(e.getReason()).isEqualTo("ACTIVE_CONTENT");
        assertThat(e.getMessage()).contains("biểu đồ").contains("chưa hỗ trợ");
    }

    @Test
    void forbiddenFieldIsNamedWithAltF9Hint() {
        TemplateInvalidException e = rejected(fieldDoc("MERGEFIELD ten_khach"));
        assertThat(e.getReason()).isEqualTo("ACTIVE_CONTENT");
        assertThat(e.getMessage()).contains("MERGEFIELD").contains("Alt+F9");
    }

    @Test
    void nestedFieldIsExplainedWithAltF9Hint() {
        byte[] docx = docx(body("<w:p>" + field("PAGE") + "<w:fldSimple w:instr=\"NUMPAGES\"/>" + END + "</w:p>" + p(r("{{a}}"))));
        TemplateInvalidException e = rejected(docx);
        assertThat(e.getReason()).isEqualTo("ACTIVE_CONTENT");
        assertThat(e.getMessage()).contains("lồng").contains("Alt+F9");
    }

    @Test
    void mailMergeTellsToStopMerging() {
        TemplateInvalidException e = rejected(withPart("word/settings.xml", DocxTemplateTest.DECL + "<w:settings "
                + DocxTemplateTest.NS + "><w:mailMerge/></w:settings>"));
        assertThat(e.getReason()).isEqualTo("ACTIVE_CONTENT");
        assertThat(e.getMessage()).contains("Normal Word Document");
    }

    @Test
    void oleObjectIsGenericActiveContent() {
        TemplateInvalidException e = rejected(withPart("word/_rels/document.xml.rels", rels("<Relationship Id=\"rId1\" Type=\""
                + REL + "oleObject\" Target=\"embeddings/oleObject1.bin\"/>")));
        assertThat(e.getReason()).isEqualTo("ACTIVE_CONTENT");
        assertThat(e.getMessage()).contains("nhúng").doesNotContain("Alt+F9");
    }

    @Test
    void tooManyElementsMentionsParagraphs() {
        TemplateInvalidException e = rejected(docx(body("<w:p/>".repeat(250_000))));
        assertThat(e.getReason()).isEqualTo("TOO_LARGE");
        assertThat(e.getMessage()).contains("đoạn");
    }
}
