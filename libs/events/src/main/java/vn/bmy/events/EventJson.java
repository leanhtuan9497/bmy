package vn.bmy.events;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** ObjectMapper dùng chung cho mọi sự kiện (Jackson 3). */
public final class EventJson {
    // Jackson 3 có sẵn kiểu java.time và mặc định ghi Instant dạng chuỗi ISO-8601.
    // Bỏ qua trường lạ để bên nhận cũ không vỡ khi bên phát thêm trường.
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private EventJson() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }
}
