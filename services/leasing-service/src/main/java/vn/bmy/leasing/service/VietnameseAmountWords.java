package vn.bmy.leasing.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Số tiền đồng Việt Nam bằng chữ (kế hoạch 2e, việc 5), cho trường {@code ..._bang_chu} của mẫu hợp đồng.
 *
 * <p>Quy tắc: nhóm ba chữ số với "nghìn", "triệu", "tỷ" (trên 999 tỷ đọc lặp: "một nghìn tỷ"); nhóm không phải nhóm
 * đầu đọc đủ "không trăm", hàng chục 0 có hàng đơn vị đọc "linh"; "mốt" cho 1 sau hàng chục từ 2, "tư" cho 4 sau hàng
 * chục từ 2, "lăm" cho 5 sau hàng chục từ 1; nhóm toàn 0 bỏ qua. Chữ đầu viết hoa, cuối có " đồng".
 */
public final class VietnameseAmountWords {

    private static final String[] DIGITS = {
        "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"
    };
    private static final long BILLION = 1_000_000_000L;

    private VietnameseAmountWords() {
    }

    /** {@code 6000000} → "Sáu triệu đồng"; số âm ném {@link IllegalArgumentException}. */
    public static String of(long vnd) {
        if (vnd < 0) {
            throw new IllegalArgumentException("Số tiền âm không đọc thành chữ được: " + vnd);
        }
        List<String> words = new ArrayList<>();
        if (vnd == 0) {
            words.add("không");
        } else {
            read(vnd, false, words);
        }
        String text = String.join(" ", words) + " đồng";
        return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    /** {@code hasHigher}: đã có phần lớn hơn đứng trước, nên nhóm đầu của phần này cũng đọc đủ ba chữ số. */
    private static void read(long n, boolean hasHigher, List<String> out) {
        if (n >= BILLION) {
            read(n / BILLION, hasHigher, out);
            out.add("tỷ");
            belowBillion(n % BILLION, true, out);
        } else {
            belowBillion(n, hasHigher, out);
        }
    }

    private static void belowBillion(long n, boolean hasHigher, List<String> out) {
        int[] groups = {(int) (n / 1_000_000), (int) (n / 1_000 % 1_000), (int) (n % 1_000)};
        String[] units = {"triệu", "nghìn", null};
        boolean higher = hasHigher;
        for (int i = 0; i < groups.length; i++) {
            if (groups[i] == 0) {
                continue;
            }
            group(groups[i], higher, out);
            if (units[i] != null) {
                out.add(units[i]);
            }
            higher = true;
        }
    }

    private static void group(int g, boolean full, List<String> out) {
        int hundreds = g / 100;
        int tens = g / 10 % 10;
        int units = g % 10;
        if (hundreds > 0 || full) {
            out.add(DIGITS[hundreds]);
            out.add("trăm");
        }
        if (tens == 0) {
            if (units != 0 && (hundreds > 0 || full)) {
                out.add("linh");
            }
        } else if (tens == 1) {
            out.add("mười");
        } else {
            out.add(DIGITS[tens]);
            out.add("mươi");
        }
        if (units == 0) {
            return;
        }
        if (units == 1 && tens >= 2) {
            out.add("mốt");
        } else if (units == 4 && tens >= 2) {
            out.add("tư");
        } else if (units == 5 && tens >= 1) {
            out.add("lăm");
        } else {
            out.add(DIGITS[units]);
        }
    }
}
