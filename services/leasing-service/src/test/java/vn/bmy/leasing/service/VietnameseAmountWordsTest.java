package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class VietnameseAmountWordsTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', textBlock = """
            0            | Không đồng
            1            | Một đồng
            4            | Bốn đồng
            5            | Năm đồng
            10           | Mười đồng
            11           | Mười một đồng
            14           | Mười bốn đồng
            15           | Mười lăm đồng
            20           | Hai mươi đồng
            21           | Hai mươi mốt đồng
            24           | Hai mươi tư đồng
            25           | Hai mươi lăm đồng
            100          | Một trăm đồng
            105          | Một trăm linh năm đồng
            101          | Một trăm linh một đồng
            114          | Một trăm mười bốn đồng
            110          | Một trăm mười đồng
            111          | Một trăm mười một đồng
            115          | Một trăm mười lăm đồng
            121          | Một trăm hai mươi mốt đồng
            1100         | Một nghìn một trăm đồng
            10005        | Mười nghìn không trăm linh năm đồng
            100000       | Một trăm nghìn đồng
            2500000      | Hai triệu năm trăm nghìn đồng
            1000         | Một nghìn đồng
            1001         | Một nghìn không trăm linh một đồng
            1010         | Một nghìn không trăm mười đồng
            1005000      | Một triệu không trăm linh năm nghìn đồng
            1000001      | Một triệu không trăm linh một đồng
            6000000      | Sáu triệu đồng
            11967742     | Mười một triệu chín trăm sáu mươi bảy nghìn bảy trăm bốn mươi hai đồng
            4967742      | Bốn triệu chín trăm sáu mươi bảy nghìn bảy trăm bốn mươi hai đồng
            36000000     | Ba mươi sáu triệu đồng
            1000000000   | Một tỷ đồng
            1005000000   | Một tỷ không trăm linh năm triệu đồng
            1000005000   | Một tỷ không trăm linh năm nghìn đồng
            900000000000 | Chín trăm tỷ đồng
            1000000000000 | Một nghìn tỷ đồng
            """)
    void readsAmount(long vnd, String expected) {
        assertThat(VietnameseAmountWords.of(vnd)).isEqualTo(expected);
    }

    @Test
    void readsLongMaxValue() {
        assertThat(VietnameseAmountWords.of(Long.MAX_VALUE)).isEqualTo(
                "Chín tỷ hai trăm hai mươi ba triệu ba trăm bảy mươi hai nghìn không trăm ba mươi sáu tỷ"
                        + " tám trăm năm mươi tư triệu bảy trăm bảy mươi lăm nghìn tám trăm linh bảy đồng");
    }

    @Test
    void negativeIsRejected() {
        assertThatThrownBy(() -> VietnameseAmountWords.of(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("-1");
    }
}
