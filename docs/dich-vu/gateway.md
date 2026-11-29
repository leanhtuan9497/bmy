# gateway: cổng vào duy nhất

Module `services/gateway`, gói `vn.bmy.gateway`. Spring Cloud Gateway 5.1 (bản WebFlux, chạy trên Netty), cổng **8080**. Không dùng `libs/common` (thư viện đó dành cho dịch vụ servlet); gateway có bộ ghi lỗi problem+json riêng, cùng dạng.

## Cấu trúc mã

Chia gói theo tầng (từ 2026-11-29; trước đó mọi lớp nằm chung `vn.bmy.gateway`). Mã nguồn ở `services/gateway/src/main/java/vn/bmy/gateway/`:

| Gói | Chứa |
|---|---|
| `vn.bmy.gateway` | `GatewayApplication` (bật `GatewayProperties`) |
| `config` | `RouteConfig` (dựng route), `SecurityConfig` (hai chuỗi bảo mật, CORS), `GatewayProperties` (`bmy.gateway.*`) |
| `exception` | `UpstreamErrorHandler` (lỗi kết nối, 404, 500 thành problem+json), `ProblemWriter` (ghi thân problem+json, giữ các mã lỗi) |

`ProblemWriter` cùng `write`, `UNAUTHENTICATED`, `FORBIDDEN` là `public` vì `SecurityConfig` ở gói `config` dùng; các mã còn lại chỉ `UpstreamErrorHandler` dùng nên giữ phạm vi gói. Gateway không có controller, service hay repository. Test (`Gateway*Test`, `TestTokens`) ở gói gốc `vn.bmy.gateway`.

## Làm gì, không làm gì

Làm:
- Định tuyến `/api/<dịch vụ>/v<số>/**` và `/public/<dịch vụ>/**` tới dịch vụ.
- Kiểm mã đăng nhập (JWT của Keycloak, realm `bmy`) cho mọi đường dẫn trừ nhóm mở: chữ ký, hạn, issuer.
- CORS cho giao diện web.
- Đổi lỗi kết nối, hết giờ, không có route thành `application/problem+json` có `code`.

Không làm:
- Không kiểm vai trò. Việc đó của từng dịch vụ (dịch vụ cũng tự kiểm lại mã).
- Không sửa, không bỏ tiêu đề `Authorization`; không thêm tiêu đề danh tính (như `X-User-Id`).
- Không đổi phản hồi của dịch vụ: lỗi do dịch vụ trả (404, 409...) đi nguyên về người gọi.
- Không gọi Keycloak lúc khởi động. Khóa ký chỉ được tải khi có mã đầu tiên cần kiểm.

## Định tuyến

| Đường dẫn ngoài | Tới dịch vụ | Ví dụ |
|---|---|---|
| `/api/<tên>/v<số>/**` (mẫu `/api/<tên>/{version:v[0-9]+}/**`) | bỏ hai đoạn đầu | `/api/property/v1/owners?active=true` → `/v1/owners?active=true`; `/api/property/v2/owners` → `/v2/owners` |
| `/public/<tên>/**` | `/public/**` | `/public/property/ping` → `/public/ping` |

Chỉ đường có phiên bản mới được chuyển (từ 2026-11-29, Q-45 mục 8). Đường khác dưới `/api/<tên>/` không có route: `/api/property/actuator/health`, `/api/property/owners` (thiếu phiên bản), `/api/property/vx/owners` (phiên bản không phải số) đều trả 404 `ROUTE_NOT_FOUND` khi có mã hợp lệ, 401 khi không có mã; dịch vụ không bị gọi. Nhờ vậy actuator của dịch vụ không tới được qua gateway.

Chuỗi truy vấn, thân yêu cầu và các tiêu đề (gồm `Authorization`) giữ nguyên, trừ:

- `Forwarded` và `X-Forwarded-*` do client gửi bị gỡ, và gateway không tự thêm. Lý do: chưa đặt `spring.cloud.gateway.server.webflux.trusted-proxies`, nên gateway không tin máy nào phía trước.
- `Host` thành máy đích (ví dụ `property-service:8101`), không giữ `Host` client gửi.

Khi đặt một máy chủ chuyển tiếp phía trước gateway (kế hoạch triển khai), phải đặt `spring.cloud.gateway.server.webflux.trusted-proxies` (biểu thức chính quy khớp địa chỉ của máy đó) thì các tiêu đề chuyển tiếp mới được giữ và thêm. Test: `forwardedHeadersFromClientAreDroppedAndHostIsBackend`.

Đường dẫn có mẹo (`..`, `%2e`, `%2f`, `//`...) bị tường lửa của Spring Security chặn trước khi định tuyến: 400, thân rỗng, dịch vụ không bị gọi.

Bảng dịch vụ nằm trong `application.yml`, khóa `bmy.gateway.services`; route dựng trong `RouteConfig`:

| Tên | Biến môi trường | Bắt buộc |
|---|---|---|
| `property` | `BMY_PROPERTY_URL` | có |
| `leasing` | `BMY_LEASING_URL` | không (Compose đặt `http://leasing-service:8102`) |
| `finance` | `BMY_FINANCE_URL` | không |
| `notification` | `BMY_NOTIFICATION_URL` | không |
| `maintenance` | `BMY_MAINTENANCE_URL` | không |

- Biến trống hoặc không đặt: dịch vụ đó **không có route**. Gọi tới trả 404 `ROUTE_NOT_FOUND`. Gateway vẫn khởi động.
- Dịch vụ bắt buộc (`bmy.gateway.required-services`, hiện chỉ `property`) mà thiếu địa chỉ: gateway không khởi động, lỗi nêu tên biến.
- Thêm dịch vụ mới: thêm một dòng `<tên>: ${BMY_<TÊN>_URL:}` dưới `bmy.gateway.services`. Bốn dịch vụ sắp có đã khai sẵn, chỉ cần đặt biến môi trường. Không phải sửa mã.

## Đăng nhập

| Đường dẫn | Cần mã? |
|---|---|
| `/public/**` | Không. Tiêu đề `Authorization` nếu có được chuyển nguyên cho dịch vụ, gateway không đọc. |
| `/actuator/health/**` | Không |
| Yêu cầu thăm dò CORS (preflight `OPTIONS`) từ nguồn được phép | Không |
| Mọi đường dẫn khác (`/api/**`, các đường actuator khác, đường dẫn lạ) | Có |

Hai chuỗi bảo mật trong `SecurityConfig`: chuỗi mở khớp trước, chuỗi cần mã khớp mọi thứ còn lại. Không phiên, không CSRF.

Kiểm mã do bộ giải mã của Spring Boot làm, giống các dịch vụ:

| Thuộc tính | Biến môi trường | Dùng để | Ví dụ trong Docker |
|---|---|---|---|
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `BMY_ISSUER_URI` | so nguyên văn với claim `iss` (không gọi) | `http://localhost:8081/realms/bmy` |
| `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` | `BMY_JWK_SET_URI` | tải khóa ký | `http://keycloak:8080/realms/bmy/protocol/openid-connect/certs` |

Lý do tách hai địa chỉ: xem `ha-tang.md`, mục "Issuer và địa chỉ lấy khóa ký". Thiếu một trong hai: gateway không khởi động, báo `Thiếu cấu hình bảo mật <thuộc tính> (đặt qua biến môi trường BMY_..., ví dụ ...)`.

## CORS

- Nguồn được phép: `BMY_WEB_ORIGIN`, một nguồn hoặc nhiều nguồn cách nhau bằng dấu phẩy (ví dụ `http://localhost:5173,https://app.example.vn`). Phải ghi đủ giao thức và cổng, không có `/` ở cuối.
- Phương thức: `GET`, `POST`, `PUT`, `DELETE`, `OPTIONS`. Tiêu đề: `Authorization`, `Content-Type`. Trình duyệt nhớ kết quả thăm dò 1 giờ.
- Không gửi cookie (`allowCredentials` tắt): mã đi trong tiêu đề.
- Nguồn không được phép, hoặc biến không đặt: yêu cầu gọi chéo bị từ chối 403, thân rỗng (đó là bộ lọc CORS của Spring trả, không phải problem+json; trình duyệt không đọc thân này).
- CORS chỉ làm ở gateway. Dịch vụ không cấu hình CORS.

Một trường hợp khác cũng có thân rỗng, không phải problem+json: đường dẫn bị tường lửa của Spring Security (`StrictServerWebExchangeFirewall`) chặn (`..`, `%2e`, `%2f`, `//`, ký tự lạ...) trả 400 thân rỗng. Nguyên nhân chỉ ghi log ở mức `DEBUG` (`HttpStatusExchangeRejectedHandler`).

## Hết giờ

| Thuộc tính | Giá trị | Ý nghĩa |
|---|---|---|
| `spring.cloud.gateway.server.webflux.httpclient.connect-timeout` | `2000` (mili giây) | chờ mở kết nối tới dịch vụ |
| `spring.cloud.gateway.server.webflux.httpclient.response-timeout` | `30s` | chờ dịch vụ trả phản hồi |

Hết giờ thì trả 503 `UPSTREAM_UNAVAILABLE`. Đổi bằng biến môi trường kiểu Spring (ví dụ `SPRING_CLOUD_GATEWAY_SERVER_WEBFLUX_HTTPCLIENT_RESPONSE_TIMEOUT=60s`).

503 sau khi hết giờ chờ phản hồi **không** có nghĩa thao tác ghi chưa xảy ra: dịch vụ có thể đã ghi xong mà phản hồi đến muộn. Vì vậy giao diện không tự gửi lại các lệnh ghi (`POST`, `PUT`, `DELETE`); báo người dùng tải lại để xem trạng thái rồi mới làm lại.

## Lỗi

Thân `application/problem+json`, cùng dạng với dịch vụ (`libs-common.md`, "Định dạng lỗi"): `title`, `status`, `detail` (tiếng Việt), `instance` (đường dẫn yêu cầu), `code`. Không có stack trace, tên lớp hay địa chỉ nội bộ. Nguyên nhân ghi log.

| `code` | HTTP | Khi nào | Ai ghi |
|---|---|---|---|
| `UNAUTHENTICATED` | 401 | thiếu mã; mã sai chữ ký, hết hạn, sai issuer, sai dạng. Kèm `WWW-Authenticate: Bearer ...` | `SecurityConfig` |
| `FORBIDDEN` | 403 | không xảy ra trong luồng thường (gateway không kiểm vai trò) | `SecurityConfig` |
| `ROUTE_NOT_FOUND` | 404 | không có route: dịch vụ không tồn tại hoặc chưa đặt địa chỉ | `UpstreamErrorHandler` |
| `UPSTREAM_UNAVAILABLE` | 503 | không nối được dịch vụ (từ chối kết nối, không phân giải được tên, hết giờ kết nối hay chờ phản hồi, dịch vụ đóng kết nối giữa chừng). Log mức `WARN` kèm nguyên nhân | `UpstreamErrorHandler` |
| `HTTP_<số>` | khác | lỗi HTTP khác do Spring ném trong gateway | `UpstreamErrorHandler` |
| `INTERNAL_ERROR` | 500 | lỗi không lường trước trong gateway. Log mức `ERROR` kèm stack trace | `UpstreamErrorHandler` |

`UpstreamErrorHandler` là một `ErrorWebExceptionHandler` thứ tự `-2`, chạy trước bộ xử lý mặc định của Spring Boot. Không có nó, lỗi kết nối thành 500 với thân JSON mặc định.

## Actuator

Chỉ mở `health` (`/actuator/health`, không cần mã). Các đường khác (`/actuator/info`, `/actuator/gateway/...`) không được mở; gọi không mã thì 401.

## Dấu vết và số đo

`spring-boot-starter-opentelemetry`. Gateway mở một chặng cho mỗi yêu cầu và gửi tiêu đề `traceparent` sang dịch vụ (quan sát của Spring Cloud Gateway bật sẵn), nên dịch vụ nối chặng của mình vào cùng dấu vết. `spring.reactor.context-propagation: auto` đưa mã dấu vết vào log của luồng phản ứng. Cấu hình xuất giống dịch vụ: `BMY_OTLP_ENABLED` (mặc định `false`), `BMY_OTLP_URL` (mặc định `http://localhost:4318`). Chi tiết và cách tìm một dấu vết: `ha-tang.md`, mục "Theo dõi".

## Chạy

```bash
export BMY_ISSUER_URI=http://localhost:8081/realms/bmy
export BMY_JWK_SET_URI=http://localhost:8081/realms/bmy/protocol/openid-connect/certs
export BMY_PROPERTY_URL=http://localhost:8101
export BMY_LEASING_URL=http://localhost:8102   # tùy chọn, khi chạy leasing-service từ IDE
export BMY_WEB_ORIGIN=http://localhost:5173
./mvnw -pl services/gateway spring-boot:run
```

Rồi gọi qua gateway với mã lấy từ Keycloak (`ha-tang.md`, "Lấy mã đăng nhập thử"):

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/property/v1/owners
```

## Test

```bash
./mvnw -q -pl services/gateway verify
```

Không cần Docker. Dịch vụ phía sau giả bằng WireMock (`wiremock-standalone`, đóng gói Jetty và Jackson 2 riêng, không đụng Netty và Jackson 3 của gateway). Mã đăng nhập thử ký RS256 bằng khóa RSA thử; bộ khóa công khai phục vụ từ `HttpServer` của JDK trên cổng ngẫu nhiên (`TestTokens`).

- `GatewayRoutingTest` (30 test; 8 test mới của Q-45 mục 8: actuator sau tiền tố `/api` → 404 `ROUTE_NOT_FOUND`, thiếu phiên bản → 404, phiên bản không phải số → 404, `v2` được chuyển, không mã → 401, và 3 mẹo đường dẫn từ `/api/property/v1/` sang actuator gửi bằng socket thô → 400; còn lại như sau): 6 test của brief (không mã → 401 và dịch vụ không bị gọi; hết hạn → 401; khóa khác → 401; mã hợp lệ được chuyển tiếp, bỏ tiền tố, giữ `Authorization`; `/public/**` không cần mã; dịch vụ lạ → 404); thêm: sai issuer → 401; thân 401 và 404 là problem+json; dịch vụ chưa có địa chỉ → 404 `ROUTE_NOT_FOUND`; `Authorization` trên `/public/**` được chuyển nguyên, không kiểm; tiếng Việt đi về nguyên vẹn; `/actuator/health` mở, actuator khác cần mã; preflight từ nguồn được phép (không mã) và từ nguồn khác (403); yêu cầu gọi chéo có tiêu đề CORS; tiêu đề `Forwarded`/`X-Forwarded-*` của client bị gỡ và `Host` là máy đích; 4 mẹo đường dẫn trên route công khai (`/public/property/../v1/owners`, `/public/property/%2e%2e/v1/owners`, `/public/property%2f..%2fv1/owners`, `/public//property/v1/owners`) gửi bằng socket thô, không mã → 400 thân rỗng, dịch vụ không bị gọi; một test đối chứng cho cách gửi bằng socket thô.
- `GatewayBackendDownTest` (2 test): dịch vụ không chạy → 503 `UPSTREAM_UNAVAILABLE`, thân không lộ địa chỉ hay tên lớp.
- `GatewayTimeoutTest` (1 test): dịch vụ trả chậm hơn `response-timeout` (đặt 300 ms trong test) → 503.
- `GatewayStartupTest` (4 test): thiếu `BMY_ISSUER_URI`, `BMY_JWK_SET_URI` hay `BMY_PROPERTY_URL` thì không khởi động, lỗi nêu tên biến; đủ ba biến thì khởi động mà không gọi địa chỉ nào.
