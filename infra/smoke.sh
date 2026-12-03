#!/usr/bin/env bash
# Kiểm tra từ đầu đến cuối trên cụm Docker Compose đang chạy:
#   Keycloak -> gateway (8080) -> property-service -> bảng chờ gửi -> RabbitMQ -> leasing-service (bản sao);
#   rồi khách thuê, ảnh giấy tờ (MinIO), hợp đồng nháp, hóa đơn đầu, kích hoạt, và property-service chặn ngừng dùng
#   phòng đang có hợp đồng (bước 14 đến 18); rồi vòng tính tiền hằng tháng: khoản phí và đồng hồ, lần đọc nhận phòng,
#   mở kỳ và nhập chỉ số, chốt kỳ (tin và tổng), sửa chỉ số kỳ đã chốt (bước 19 đến 23); rồi trả phòng: báo trả, biên bản
#   trả phòng, xem trước và chốt quyết toán, Tài chính (tin gửi tay qua API quản trị RabbitMQ) báo hóa đơn đã phát hành
#   và cọc đã xử lý xong, hợp đồng kết thúc, ngừng dùng phòng được (bước 24 đến 28); rồi nhập hợp đồng đang chạy, sửa số
#   dư mở đầu, tải mẫu hợp đồng lên và sinh tệp hợp đồng, hủy hợp đồng nhập và nhập lại (bước 29 đến 32).
# Chạy: bash infra/smoke.sh   (từ thư mục gốc kho mã hay bất kỳ đâu; cần bash, curl, od, gzip và unzip, không cần jq).
# Đặt BMY_SMOKE_SAVE_DIR=<thư mục có sẵn> để giữ lại mẫu thử và tệp hợp đồng sinh ở bước 31 (mặc định không giữ).
# Ngày lấy từ ngày chạy (giờ Việt Nam), không gắn cứng: chạy ngày nào trong tháng cũng được.
# In "OK" và thoát mã 0 khi mọi bước đạt; bước nào sai thì in lý do và thoát mã khác 0.
# Bước 12, 13 dừng và bật lại leasing-service qua $BMY_COMPOSE (mặc định: docker compose -f infra/docker-compose.yml);
# cụm chạy với tên dự án khác thì đặt BMY_COMPOSE cho khớp.
#
# Chạy lại nhiều lần được: mỗi lần tạo cơ sở mới (tên có hậu tố thời gian) nên phòng P.101 không trùng
# giữa các lần chạy. Bước 8 và 9 trên cụm sạch (sau "down -v") kiểm đúng "units":1 và đúng 4 tin;
# trên cụm đã có dữ liệu, chúng kiểm theo số đếm mà phát lại trả về (mỗi chủ nhà, cơ sở, phòng một tin,
# thêm một tin đồ đạc cho mỗi phòng).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${BMY_ENV_FILE:-$SCRIPT_DIR/.env}"
GATEWAY="${BMY_GATEWAY_URL:-http://localhost:8080}"
KEYCLOAK="${BMY_KEYCLOAK_URL:-http://localhost:8081}"
RABBIT_API="${BMY_RABBIT_API_URL:-http://localhost:15672/api}"
WAIT_SECONDS="${BMY_SMOKE_WAIT:-30}"
# Lệnh docker compose trỏ đúng cụm đang chạy; các bước 12, 13 dừng và khởi động lại leasing-service qua lệnh này.
# Cụm chạy với tên dự án khác (ví dụ -p bmyci) thì đặt biến cho khớp: BMY_COMPOSE='docker compose -p bmyci -f infra/docker-compose.yml'
BMY_COMPOSE="${BMY_COMPOSE:-docker compose -f \"$SCRIPT_DIR/docker-compose.yml\"}"

OWNER_NAME="Chủ nhà thử nghiệm"
RUN_ID="$(date +%Y%m%d%H%M%S)-$$"
QUEUE="bmy-smoke-$RUN_ID"

fail() {
    echo "SAI: $*" >&2
    # Các bước từ 14 so ngày với TODAY chốt một lần lúc đầu: lỗi sau nửa đêm giờ Việt Nam có thể chỉ do đổi ngày.
    if [ -n "${TODAY:-}" ] && [ "$(date -u -d '+7 hours' +%Y-%m-%d)" != "$TODAY" ]; then
        echo "   (lần chạy đã qua nửa đêm giờ Việt Nam: bắt đầu ngày $TODAY; chạy lại smoke.sh)" >&2
    fi
    exit 1
}
step() { echo "== $*"; }

command -v curl >/dev/null 2>&1 || fail "cần curl"
# Bước 31 dựng tệp DOCX bằng gzip (không cần zip hay python3, đều không chắc có trong Git Bash) và đọc tệp sinh ra bằng unzip.
for tool in gzip unzip; do
    command -v "$tool" >/dev/null 2>&1 || fail "cần $tool cho bước 31 (dựng mẫu hợp đồng thử và đọc tệp hợp đồng sinh ra)"
done
if [ -n "${BMY_SMOKE_SAVE_DIR:-}" ] && [ ! -d "$BMY_SMOKE_SAVE_DIR" ]; then fail "BMY_SMOKE_SAVE_DIR không phải thư mục có sẵn: $BMY_SMOKE_SAVE_DIR"; fi
[ -f "$ENV_FILE" ] || fail "không thấy $ENV_FILE (sao từ infra/.env.example rồi điền mật khẩu)"

# Đọc mật khẩu từ infra/.env mà không chạy tệp như mã shell; bỏ \r nếu tệp có xuống dòng kiểu Windows.
env_value() {
    local line
    line="$(grep -E "^$1=" "$ENV_FILE" | tail -n 1 | tr -d '\r')" || true
    [ -n "$line" ] || fail "thiếu $1 trong $ENV_FILE"
    printf '%s' "${line#*=}"
}
ADMIN_PASSWORD="$(env_value BMY_ADMIN_PASSWORD)"
STAFF_PASSWORD="$(env_value BMY_STAFF_PASSWORD)"
RABBIT_USER="$(env_value RABBITMQ_USER)"
RABBIT_PASSWORD="$(env_value RABBITMQ_PASSWORD)"

TMP="$(mktemp -d)"
QUEUE_CREATED=0
LEASING_STOPPED=0
# $BMY_COMPOSE có thể chứa dấu nháy (đường dẫn), nên chạy qua eval. Có hạn chờ: không treo vô thời hạn.
compose() { eval "$BMY_COMPOSE $*"; }
# stderr của lệnh docker compose gần nhất (ghi vào $TMP/compose-err), gộp một dòng để in trong thông báo lỗi.
compose_errors() { [ -s "$TMP/compose-err" ] && tr '\r\n' '  ' < "$TMP/compose-err" || echo "(không có)"; }
cleanup() {
    # Kịch bản bị ngắt khi leasing-service đang dừng thì bật lại, để không để cụm thiếu dịch vụ.
    if [ "$LEASING_STOPPED" = 1 ]; then
        compose up -d --wait --wait-timeout 120 leasing-service >/dev/null 2>&1 || echo "CẢNH BÁO: không bật lại được leasing-service, chạy: $BMY_COMPOSE up -d leasing-service" >&2
    fi
    if [ "$QUEUE_CREATED" = 1 ]; then
        curl -s -o /dev/null -u "$RABBIT_USER:$RABBIT_PASSWORD" -X DELETE "$RABBIT_API/queues/%2F/$QUEUE" || true
    fi
    rm -rf "$TMP"
}
trap cleanup EXIT

# http METHOD URL [TOKEN] [BODY]: thân phản hồi vào $TMP/body, trả mã HTTP vào biến STATUS.
# Thân yêu cầu đi qua tệp (--data-binary @tệp) để chữ tiếng Việt giữ nguyên byte UTF-8 trên mọi shell.
STATUS=""
http() {
    local method="$1" url="$2" token="${3:-}" body="${4:-}"
    local args=(-s -o "$TMP/body" -w '%{http_code}' -X "$method" -H 'Accept: application/json')
    [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
    if [ -n "$body" ]; then
        printf '%s' "$body" > "$TMP/request"
        args+=(-H 'Content-Type: application/json; charset=utf-8' --data-binary "@$TMP/request")
    fi
    : > "$TMP/body"   # không để thân của yêu cầu trước (có thể chứa mã đăng nhập) lọt vào thông báo lỗi
    STATUS="$(curl "${args[@]}" "$url")" || STATUS="000"
    [ "$STATUS" != "000" ] || fail "không gọi được $url (dịch vụ chưa chạy?)"
}
body() { cat "$TMP/body"; }
expect_status() {
    [ "$STATUS" = "$1" ] || fail "$2: mong HTTP $1, nhận $STATUS. Thân: $(body)"
}
# Giá trị chuỗi (hoặc số) đầu tiên của trường $1 trong thân phản hồi; không có thì in rỗng.
# "|| true": grep không thấy thì thoát mã 1, dưới set -euo pipefail phép gán sẽ dừng script lặng lẽ và
# thông báo "fail ..." ở bước kiểm ngay sau không bao giờ được in.
json_string() { { grep -o "\"$1\" *: *\"[^\"]*\"" "$TMP/body" || true; } | head -n 1 | sed 's/.*: *"\(.*\)"/\1/'; }
json_number() { { grep -o "\"$1\" *: *[0-9]*" "$TMP/body" || true; } | head -n 1 | sed 's/.*: *//'; }

# put_upload TỆP NHÃN: thân phản hồi hiện tại là một vé tải lên {fileId, url, headers}; PUT tệp lên đường đã ký với mọi
# tiêu đề trả về trừ content-length (curl tự đặt theo thân gửi đi), đòi HTTP 200 từ kho tệp.
put_upload() {
    local file="$1" label="$2" url line hname hvalue code
    url="$(json_string url)"
    [ -n "$(json_string fileId)" ] && [ -n "$url" ] || fail "$label: thiếu fileId hay url: $(body)"
    { grep -o '"headers" *: *{[^}]*}' "$TMP/body" || true; } | sed 's/^"headers" *: *{//; s/}$//; s/","/"\n"/g' > "$TMP/hdr-lines"
    local headers=()
    while IFS= read -r line; do
        [ -n "$line" ] || continue
        hname="$(printf '%s' "$line" | sed 's/^"\([^"]*\)" *: *".*/\1/')"
        hvalue="$(printf '%s' "$line" | sed 's/^"[^"]*" *: *"\(.*\)"$/\1/')"
        [ "$(printf '%s' "$hname" | tr 'A-Z' 'a-z')" = content-length ] || headers+=(-H "$hname: $hvalue")
    done < "$TMP/hdr-lines"
    [ "${#headers[@]}" -gt 0 ] || fail "$label: phản hồi không có tiêu đề để gửi kèm: $(body)"
    code="$(curl -s -o "$TMP/put-body" -w '%{http_code}' -X PUT "${headers[@]}" --data-binary "@$file" "$url")" || code="000"
    [ "$code" = 200 ] || fail "$label: PUT lên kho tệp mong HTTP 200, nhận $code. Thân: $(head -c 500 "$TMP/put-body" 2>/dev/null)"
}

token_for() {
    local user="$1" password="$2"
    STATUS="$(curl -s -o "$TMP/body" -w '%{http_code}' -X POST \
        "$KEYCLOAK/realms/bmy/protocol/openid-connect/token" \
        -d grant_type=password -d client_id=bmy-web \
        --data-urlencode "username=$user" --data-urlencode "password=$password")" || STATUS="000"
    expect_status 200 "lấy mã đăng nhập cho $user"
    local token
    token="$(json_string access_token)"
    : > "$TMP/body"
    [ -n "$token" ] || fail "Keycloak không trả access_token cho $user"
    printf '%s' "$token"
}

rabbit() {
    local method="$1" path="$2" data="${3:-}"
    local args=(-s -o "$TMP/rabbit" -w '%{http_code}' -u "$RABBIT_USER:$RABBIT_PASSWORD" -X "$method")
    [ -n "$data" ] && args+=(-H 'Content-Type: application/json' -d "$data")
    curl "${args[@]}" "$RABBIT_API$path" || echo "000"
}

# Lấy (và xóa khỏi hàng đợi) mọi tin đang có, ghi routing key mỗi tin một dòng vào $TMP/keys.
drain_queue() {
    local code
    while :; do
        code="$(rabbit POST "/queues/%2F/$QUEUE/get" '{"count":200,"ackmode":"ack_requeue_false","encoding":"auto","truncate":50000}')"
        [ "$code" = 200 ] || fail "đọc hàng đợi tạm $QUEUE: HTTP $code $(cat "$TMP/rabbit")"
        cat "$TMP/rabbit" >> "$TMP/payloads"   # thân tin (JSON thoát dấu nháy) để bước 17 kiểm nội dung
        grep -o '"routing_key":"[^"]*"' "$TMP/rabbit" | sed 's/.*:"\(.*\)"/\1/' >> "$TMP/keys" || true
        grep -q '"routing_key"' "$TMP/rabbit" || break
    done
}
key_count() { [ -f "$TMP/keys" ] && wc -l < "$TMP/keys" | tr -d ' ' || echo 0; }

# Chờ (có hạn) đến khi đủ $1 tin, chờ thêm 3 giây (tiến trình đẩy chạy mỗi giây) để bắt tin thừa,
# rồi so số tin theo từng khóa với danh sách mong đợi "khóa=số" truyền vào sau $2 (tên của lần kiểm).
expect_messages() {
    local total="$1" label="$2"; shift 2
    : > "$TMP/keys"; : > "$TMP/payloads"
    local deadline=$((SECONDS + WAIT_SECONDS))
    while :; do
        drain_queue
        [ "$(key_count)" -ge "$total" ] && break
        [ "$SECONDS" -ge "$deadline" ] && break
        sleep 0.5
    done
    sleep 3
    drain_queue
    local got
    got="$(key_count)"
    [ "$got" = "$total" ] || fail "$label: mong đúng $total tin trên hàng đợi tạm, nhận $got: $(sort "$TMP/keys" | uniq -c | tr '\n' ';')"
    local pair key want have
    for pair in "$@"; do
        key="${pair%=*}"; want="${pair#*=}"
        have="$(grep -cxF "$key" "$TMP/keys" || true)"
        [ "$have" = "$want" ] || fail "$label: mong $want tin khóa $key, nhận $have"
    done
}

# ---------------------------------------------------------------------------------------------------

step "0. (chuẩn bị) BMY_COMPOSE trỏ đúng cụm đang chạy"
# Chạy trước mọi lời gọi tới cụm: cấu hình sai thì dừng ngay. Chỉ stdout (mã container) vào biến; stderr (cảnh báo
# hay lỗi của docker compose) vào tệp riêng và được in khi thất bại, không lẫn vào phép kiểm "có container".
command -v docker >/dev/null 2>&1 || fail "cần docker cho bước 12, 13 (dừng và bật lại leasing-service)"
LEASING_CONTAINER="$(compose ps -aq leasing-service 2>"$TMP/compose-err")" \
    || fail "BMY_COMPOSE không chạy được ($BMY_COMPOSE): $(compose_errors)"
[ -n "$LEASING_CONTAINER" ] || fail "BMY_COMPOSE ($BMY_COMPOSE) không thấy container leasing-service: sai tên dự án (-p) hay tệp compose? Đặt BMY_COMPOSE cho khớp cụm đang chạy. docker compose báo: $(compose_errors)"

step "1. Lấy mã đăng nhập cho admin@bmy.test"
ADMIN_TOKEN="$(token_for admin@bmy.test "$ADMIN_PASSWORD")"

# Cụm sạch hay đã có dữ liệu: quyết định cách kiểm bước 8, 9.
FRESH=0
if [ "$(curl -s -H "Authorization: Bearer $ADMIN_TOKEN" "$GATEWAY/api/property/v1/owners" | tr -d ' \r\n')" = "[]" ]; then
    FRESH=1
fi

step "9. (chuẩn bị) Tạo hàng đợi tạm $QUEUE gắn bmy.events với khóa property.#"
# Khai báo exchange giống hệt ứng dụng (topic, bền) để kịch bản không phụ thuộc thứ tự khởi động.
code="$(rabbit PUT "/exchanges/%2F/bmy.events" '{"type":"topic","durable":true,"auto_delete":false,"internal":false,"arguments":{}}')"
case "$code" in 201|204) ;; *) fail "khai báo exchange bmy.events: HTTP $code $(cat "$TMP/rabbit")";; esac
# x-expires: hàng đợi tự xóa sau 10 phút không dùng, phòng khi kịch bản bị ngắt trước bước dọn.
code="$(rabbit PUT "/queues/%2F/$QUEUE" '{"durable":true,"auto_delete":false,"arguments":{"x-expires":600000}}')"
case "$code" in 201|204) QUEUE_CREATED=1 ;; *) fail "tạo hàng đợi tạm: HTTP $code $(cat "$TMP/rabbit")";; esac
code="$(rabbit POST "/bindings/%2F/e/bmy.events/q/$QUEUE" '{"routing_key":"property.#","arguments":{}}')"
[ "$code" = 201 ] || fail "gắn hàng đợi tạm vào bmy.events: HTTP $code $(cat "$TMP/rabbit")"

step "2. Tạo chủ nhà \"$OWNER_NAME\" qua gateway"
OWNER_BODY="{\"name\":\"$OWNER_NAME\",\"kind\":\"SELF\"}"
http POST "$GATEWAY/api/property/v1/owners" "$ADMIN_TOKEN" "$OWNER_BODY"
expect_status 201 "bước 2"
OWNER_ID="$(json_string id)"
[ -n "$OWNER_ID" ] || fail "bước 2: phản hồi không có id: $(body)"
grep -qF "$OWNER_NAME" "$TMP/body" || fail "bước 2: tên tiếng Việt không về nguyên vẹn: $(body)"

step "3. Tạo cơ sở APARTMENT_BUILDING"
http POST "$GATEWAY/api/property/v1/properties" "$ADMIN_TOKEN" \
    "{\"ownerId\":\"$OWNER_ID\",\"name\":\"Tòa thử nghiệm $RUN_ID\",\"kind\":\"APARTMENT_BUILDING\",\"address\":\"12 Đường Thử, Phường Bến Nghé\"}"
expect_status 201 "bước 3"
PROPERTY_ID="$(json_string id)"
[ -n "$PROPERTY_ID" ] || fail "bước 3: phản hồi không có id: $(body)"

UNIT_BODY='{"code":"P.101","name":"Phòng 101","kind":"ROOM","floor":1,"listedRentVnd":5500000}'
step "4. Tạo phòng P.101 giá 5500000"
http POST "$GATEWAY/api/property/v1/properties/$PROPERTY_ID/units" "$ADMIN_TOKEN" "$UNIT_BODY"
expect_status 201 "bước 4"
[ "$(json_number listedRentVnd)" = 5500000 ] || fail "bước 4: giá trả về sai: $(body)"
UNIT_ID="$(json_string id)"
[ -n "$UNIT_ID" ] || fail "bước 4: phản hồi không có id: $(body)"

step "9. Sau bước 4: hàng đợi tạm có đúng 3 tin"
expect_messages 3 "sau bước 4" \
    property.owner.upserted.v1=1 property.property.upserted.v1=1 property.unit.upserted.v1=1

step "5. Tạo lại phòng P.101: mong 409 UNIT_CODE_DUPLICATE"
http POST "$GATEWAY/api/property/v1/properties/$PROPERTY_ID/units" "$ADMIN_TOKEN" "$UNIT_BODY"
expect_status 409 "bước 5"
[ "$(json_string code)" = UNIT_CODE_DUPLICATE ] || fail "bước 5: mong code UNIT_CODE_DUPLICATE: $(body)"

step "6. Tạo chủ nhà không kèm mã đăng nhập: mong 401"
http POST "$GATEWAY/api/property/v1/owners" "" "$OWNER_BODY"
expect_status 401 "bước 6"

step "7. staff@bmy.test: tạo chủ nhà mong 403, liệt kê chủ nhà mong 200"
STAFF_TOKEN="$(token_for staff@bmy.test "$STAFF_PASSWORD")"
http POST "$GATEWAY/api/property/v1/owners" "$STAFF_TOKEN" "$OWNER_BODY"
expect_status 403 "bước 7 (tạo)"
http GET "$GATEWAY/api/property/v1/owners" "$STAFF_TOKEN"
expect_status 200 "bước 7 (liệt kê)"
grep -qF "$OWNER_NAME" "$TMP/body" || fail "bước 7: danh sách không chứa \"$OWNER_NAME\": $(body)"

step "8. Phát lại toàn bộ"
http POST "$GATEWAY/api/property/v1/admin/republish" "$ADMIN_TOKEN"
expect_status 202 "bước 8"
OWNERS="$(json_number owners)"; PROPERTIES="$(json_number properties)"; UNITS="$(json_number units)"
[ -n "$OWNERS" ] && [ -n "$PROPERTIES" ] && [ -n "$UNITS" ] || fail "bước 8: thân thiếu số đếm: $(body)"
if [ "$FRESH" = 1 ]; then
    body | tr -d ' ' | grep -qF '"units":1' || fail "bước 8: mong \"units\":1 trên cụm sạch: $(body)"
else
    echo "   (cụm đã có dữ liệu từ trước: $(body); bước 8, 9 kiểm theo số đếm này. Cụm sạch: down -v)"
    [ "$UNITS" -ge 1 ] || fail "bước 8: mong ít nhất 1 phòng: $(body)"
fi

step "9. Sau bước 8: hàng đợi tạm có thêm $((OWNERS + PROPERTIES + 2 * UNITS)) tin"
expect_messages $((OWNERS + PROPERTIES + 2 * UNITS)) "sau bước 8" \
    property.owner.upserted.v1="$OWNERS" property.property.upserted.v1="$PROPERTIES" \
    property.unit.upserted.v1="$UNITS" property.unit-items.replaced.v1="$UNITS"

# Chờ (có hạn) đến khi leasing trả 200 cho phòng $1 bằng mã admin; hết hạn thì để nguyên STATUS cuối cho bước kiểm sau.
wait_unit_copy() {
    local deadline=$((SECONDS + WAIT_SECONDS))
    while :; do
        http GET "$GATEWAY/api/leasing/v1/units/$1" "$ADMIN_TOKEN"
        [ "$STATUS" = 200 ] && return 0
        [ "$SECONDS" -ge "$deadline" ] && return 0
        sleep 0.5
    done
}

step "10. Bản sao phòng P.101 xuất hiện ở leasing-service (chờ tối đa ${WAIT_SECONDS}s)"
wait_unit_copy "$UNIT_ID"
expect_status 200 "bước 10 (GET /api/leasing/v1/units/$UNIT_ID; leasing-service đang chạy và đã nhận sự kiện?)"
[ "$(json_string code)" = P.101 ] || fail "bước 10: mong code P.101: $(body)"
[ "$(json_number listedRentVnd)" = 5500000 ] || fail "bước 10: mong listedRentVnd 5500000: $(body)"
[ "$(json_string ownerName)" = "$OWNER_NAME" ] || fail "bước 10: mong ownerName \"$OWNER_NAME\" nguyên dấu: $(body)"
case "$(json_string propertyName)" in "Tòa thử nghiệm"*) ;; *) fail "bước 10: mong propertyName bắt đầu bằng \"Tòa thử nghiệm\": $(body)";; esac

step "11. Cùng đường qua gateway: staff 200, không mã 401, /actuator của leasing không lộ ra"
http GET "$GATEWAY/api/leasing/v1/units/$UNIT_ID" "$STAFF_TOKEN"
expect_status 200 "bước 11 (staff)"
http GET "$GATEWAY/api/leasing/v1/units/$UNIT_ID"
expect_status 401 "bước 11 (không mã)"
http GET "$GATEWAY/api/leasing/actuator/health" "$ADMIN_TOKEN"
expect_status 404 "bước 11 (actuator)"
[ "$(json_string code)" = ROUTE_NOT_FOUND ] || fail "bước 11: mong code ROUTE_NOT_FOUND: $(body)"

step "12. Dịch vụ ra đời sau: dừng leasing-service, mất hàng đợi, tạo dữ liệu mới, bật lại"
LEASING_STOPPED=1
compose stop leasing-service >/dev/null 2>"$TMP/compose-err" \
    || fail "bước 12: không dừng được leasing-service bằng: $BMY_COMPOSE stop leasing-service. docker compose báo: $(compose_errors)"
for q in leasing.property-copy leasing.property-copy.dlq; do
    code="$(rabbit DELETE "/queues/%2F/$q")"
    [ "$code" = 204 ] || fail "bước 12: xóa hàng đợi $q: HTTP $code $(cat "$TMP/rabbit")"
done
http POST "$GATEWAY/api/property/v1/properties" "$ADMIN_TOKEN" \
    "{\"ownerId\":\"$OWNER_ID\",\"name\":\"Tòa thứ hai $RUN_ID\",\"kind\":\"APARTMENT_BUILDING\",\"address\":\"34 Đường Hai, Phường Bến Thành\"}"
expect_status 201 "bước 12 (cơ sở thứ hai)"
PROPERTY2_NAME="Tòa thứ hai $RUN_ID"
PROPERTY2_ID="$(json_string id)"
[ -n "$PROPERTY2_ID" ] || fail "bước 12: phản hồi không có id: $(body)"
http POST "$GATEWAY/api/property/v1/properties/$PROPERTY2_ID/units" "$ADMIN_TOKEN" \
    '{"code":"P.201","name":"Phòng 201","kind":"ROOM","floor":2,"listedRentVnd":6000000}'
expect_status 201 "bước 12 (phòng P.201)"
UNIT2_ID="$(json_string id)"
[ -n "$UNIT2_ID" ] || fail "bước 12: phản hồi không có id: $(body)"
http PUT "$GATEWAY/api/property/v1/units/$UNIT2_ID/items" "$ADMIN_TOKEN" '[{"name":"Giường đơn","quantity":1}]'
expect_status 200 "bước 12 (đồ đạc)"
# Đợi các tin này ra khỏi bảng chờ gửi TRƯỚC khi bật lại leasing-service: nếu không, tin có thể tới sau khi
# hàng đợi được khai lại và bản sao có mặt mà không cần phát lại, làm phép kiểm "chưa có" bên dưới thành ngẫu nhiên.
expect_messages 3 "bước 12 (tin phát đi lúc leasing-service dừng)" \
    property.property.upserted.v1=1 property.unit.upserted.v1=1 property.unit-items.replaced.v1=1
compose up -d --wait --wait-timeout 120 leasing-service >/dev/null 2>"$TMP/compose-err" \
    || fail "bước 12: leasing-service không lên (healthy) sau 120 giây: $BMY_COMPOSE up -d --wait leasing-service. docker compose báo: $(compose_errors)"
LEASING_STOPPED=0
http GET "$GATEWAY/api/leasing/v1/units/$UNIT2_ID" "$ADMIN_TOKEN"
expect_status 404 "bước 12 (bản sao chưa có trước khi phát lại)"
[ "$(json_string code)" = UNIT_NOT_FOUND ] || fail "bước 12: mong code UNIT_NOT_FOUND: $(body)"

step "13. Phát lại toàn bộ nạp bù bản sao (chờ tối đa ${WAIT_SECONDS}s)"
http POST "$GATEWAY/api/property/v1/admin/republish" "$ADMIN_TOKEN"
expect_status 202 "bước 13"
OWNERS="$(json_number owners)"; PROPERTIES="$(json_number properties)"; UNITS="$(json_number units)"
# Chờ các tin phát lại ra hết hàng đợi tạm, để bước 17 chỉ thấy tin của leasing.
expect_messages $((OWNERS + PROPERTIES + 2 * UNITS)) "bước 13 (tin phát lại)" \
    property.owner.upserted.v1="$OWNERS" property.property.upserted.v1="$PROPERTIES" \
    property.unit.upserted.v1="$UNITS" property.unit-items.replaced.v1="$UNITS"
wait_unit_copy "$UNIT2_ID"
expect_status 200 "bước 13 (bản sao P.201 sau phát lại)"
[ "$(json_string code)" = P.201 ] || fail "bước 13: mong code P.201: $(body)"
[ "$(json_string propertyName)" = "$PROPERTY2_NAME" ] || fail "bước 13: mong propertyName \"$PROPERTY2_NAME\": $(body)"
grep -qF '"Giường đơn"' "$TMP/body" || fail "bước 13: bản sao thiếu đồ đạc \"Giường đơn\": $(body)"

# Ngày nghiệp vụ theo giờ Việt Nam (UTC+7), không phụ thuộc múi giờ máy chạy và không cần cơ sở dữ liệu múi giờ.
vn_today() { date -u -d '+7 hours' +%Y-%m-%d; }
days_in_month() { # $1 năm, $2 tháng (1-12)
    case "$2" in
        1|3|5|7|8|10|12) echo 31 ;;
        4|6|9|11) echo 30 ;;
        *) if { [ $(($1 % 4)) = 0 ] && [ $(($1 % 100)) != 0 ]; } || [ $(($1 % 400)) = 0 ]; then echo 29; else echo 28; fi ;;
    esac
}
# Số cuối cùng của trường $1 trong thân phản hồi (với hợp đồng, "version" của chính hợp đồng nằm cuối thân).
json_last_number() { { grep -o "\"$1\" *: *[0-9]*" "$TMP/body" || true; } | tail -n 1 | sed 's/.*: *//'; }

# Từ bước 14 trở đi dùng hợp đồng: bắt đầu ngày 10 của tháng sau, không ngày kết thúc. Mỗi lần chạy có cơ sở và phòng mới
# nên các lần chạy không chạm nhau; ngày tính từ hôm nay nên chạy ngày nào cũng được.
TODAY="$(vn_today)"
YEAR="${TODAY%%-*}"; MONTH="$(echo "$TODAY" | cut -d- -f2)"; MONTH=$((10#$MONTH + 1))
if [ "$MONTH" -gt 12 ]; then MONTH=1; YEAR=$((YEAR + 1)); fi
START_DATE="$(printf '%04d-%02d-10' "$YEAR" "$MONTH")"
SECOND_START_DATE="$(printf '%04d-%02d-20' "$YEAR" "$MONTH")"
DAYS_IN_START_MONTH="$(days_in_month "$YEAR" "$MONTH")"
RENT=5500000

TENANT_NAME="Nguyễn Văn Kiểm Thử"
step "14. Tạo khách thuê \"$TENANT_NAME\" qua gateway và đọc lại"
http POST "$GATEWAY/api/leasing/v1/tenants" "$ADMIN_TOKEN" \
    "{\"fullName\":\"$TENANT_NAME\",\"phone\":\"0901234567\",\"email\":\"kiem.thu@example.com\"}"
expect_status 201 "bước 14 (tạo khách)"
TENANT_ID="$(json_string id)"
[ -n "$TENANT_ID" ] || fail "bước 14: phản hồi không có id: $(body)"
http GET "$GATEWAY/api/leasing/v1/tenants/$TENANT_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 14 (đọc lại khách)"
[ "$(json_string fullName)" = "$TENANT_NAME" ] || fail "bước 14: mong fullName \"$TENANT_NAME\" nguyên dấu: $(body)"

step "15. Ảnh giấy tờ: xin đường tải, PUT tệp JPEG lên MinIO với đúng các tiêu đề, báo xong, khách có 1 ảnh"
PHOTO="$TMP/photo.jpg"
printf '\377\330\377\340\000\020JFIF\000\001\001\000\000\001\000\001\000\000\377\331' > "$PHOTO"   # JPEG tối thiểu
PHOTO_SIZE="$(wc -c < "$PHOTO" | tr -d ' ')"
http POST "$GATEWAY/api/leasing/v1/tenants/$TENANT_ID/id-photos" "$ADMIN_TOKEN" \
    "{\"contentType\":\"image/jpeg\",\"sizeBytes\":$PHOTO_SIZE}"
expect_status 201 "bước 15 (xin đường tải lên)"
FILE_ID="$(json_string fileId)"
put_upload "$PHOTO" "bước 15"
http POST "$GATEWAY/api/leasing/v1/files/$FILE_ID/complete" "$ADMIN_TOKEN"
expect_status 200 "bước 15 (báo xong)"
http GET "$GATEWAY/api/leasing/v1/tenants/$TENANT_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 15 (đọc lại khách)"
[ "$(grep -o '"fileId"' "$TMP/body" | wc -l | tr -d ' ')" = 1 ] || fail "bước 15: mong đúng 1 ảnh giấy tờ: $(body)"
grep -q "\"fileId\" *: *\"$FILE_ID\"" "$TMP/body" || fail "bước 15: ảnh của khách không phải $FILE_ID: $(body)"

step "16. Hợp đồng nháp P.101 từ $START_DATE, xem trước hóa đơn đầu: cọc + tiền thuê chia ngày"
# Từ đây leasing phát sự kiện: gắn hàng đợi tạm thêm khóa leasing.# (chưa có sự kiện nào của leasing trước bước này).
code="$(rabbit POST "/bindings/%2F/e/bmy.events/q/$QUEUE" '{"routing_key":"leasing.#","arguments":{}}')"
[ "$code" = 201 ] || fail "bước 16: gắn hàng đợi tạm với leasing.#: HTTP $code $(cat "$TMP/rabbit")"
http POST "$GATEWAY/api/leasing/v1/contracts" "$ADMIN_TOKEN" \
    "{\"unitId\":\"$UNIT_ID\",\"tenantId\":\"$TENANT_ID\",\"startDate\":\"$START_DATE\",\"rentVnd\":$RENT}"
expect_status 201 "bước 16 (tạo nháp)"
CONTRACT_ID="$(json_string id)"; CONTRACT_VERSION="$(json_last_number version)"
[ -n "$CONTRACT_ID" ] && [ -n "$CONTRACT_VERSION" ] || fail "bước 16: thiếu id hay version: $(body)"
[ "$(json_string status)" = DRAFT ] || fail "bước 16: mong status DRAFT: $(body)"
http GET "$GATEWAY/api/leasing/v1/contracts/$CONTRACT_ID/first-invoice-preview" "$ADMIN_TOKEN"
expect_status 200 "bước 16 (xem trước hóa đơn đầu)"
# Mong đợi tính lại bằng số nguyên: cọc = tiền thuê một tháng; phần tiền thuê của tháng bắt đầu là ngày 10 đến cuối tháng,
# chia theo số ngày thật của tháng, làm tròn nửa lên (Q-11). Cụm sạch nên chưa kỳ nào chốt: không có tháng nào khác.
RENT_DAYS=$((DAYS_IN_START_MONTH - 9))
PRORATED=$(( (RENT * RENT_DAYS * 2 + DAYS_IN_START_MONTH) / (2 * DAYS_IN_START_MONTH) ))
EXPECTED_TOTAL=$((RENT + PRORATED))
[ "$(json_number totalVnd)" = "$EXPECTED_TOTAL" ] || fail "bước 16: mong totalVnd $EXPECTED_TOTAL (cọc $RENT + $PRORATED = $RENT×$RENT_DAYS/$DAYS_IN_START_MONTH ngày), nhận: $(body)"
[ "$(grep -o '"type"' "$TMP/body" | wc -l | tr -d ' ')" = 2 ] || fail "bước 16: mong đúng 2 dòng (cọc, tiền thuê): $(body)"
grep -q "\"amountVnd\" *: *$PRORATED" "$TMP/body" || fail "bước 16: mong một dòng tiền thuê $PRORATED: $(body)"

step "17. Kích hoạt (200, sự kiện ra hàng đợi), nháp thứ hai chồng ngày kích hoạt: 409 OCCUPANCY_OVERLAP"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT_ID/activate" "$ADMIN_TOKEN" "{\"version\":$CONTRACT_VERSION}"
expect_status 200 "bước 17 (kích hoạt)"
[ "$(json_string status)" = ACTIVE ] || fail "bước 17: mong status ACTIVE: $(body)"
[ "$(json_number totalVnd)" = "$EXPECTED_TOTAL" ] || fail "bước 17: hóa đơn đầu mong totalVnd $EXPECTED_TOTAL: $(body)"
http POST "$GATEWAY/api/leasing/v1/contracts" "$ADMIN_TOKEN" \
    "{\"unitId\":\"$UNIT_ID\",\"tenantId\":\"$TENANT_ID\",\"startDate\":\"$SECOND_START_DATE\",\"rentVnd\":$RENT}"
expect_status 201 "bước 17 (nháp thứ hai)"
CONTRACT2_ID="$(json_string id)"; CONTRACT2_VERSION="$(json_last_number version)"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT2_ID/activate" "$ADMIN_TOKEN" "{\"version\":$CONTRACT2_VERSION}"
expect_status 409 "bước 17 (kích hoạt nháp chồng ngày)"
[ "$(json_string code)" = OCCUPANCY_OVERLAP ] || fail "bước 17: mong code OCCUPANCY_OVERLAP: $(body)"
# Hàng đợi tạm: hợp đồng thứ nhất tạo (DRAFT) và kích hoạt (ACTIVE), hợp đồng thứ hai tạo; một bản tính FIRST. Lần kích hoạt
# bị từ chối không phát gì.
expect_messages 4 "bước 17 (sự kiện của leasing)" leasing.contract.upserted.v1=3 leasing.receivable.calculated.v1=1
grep -qE '\\"status\\": *\\"ACTIVE\\"' "$TMP/payloads" || fail "bước 17: không có ContractUpserted mang status ACTIVE: $(head -c 800 "$TMP/payloads")"
grep -qE '\\"kind\\": *\\"FIRST\\"' "$TMP/payloads" || fail "bước 17: không có ReceivableCalculated mang kind FIRST: $(head -c 800 "$TMP/payloads")"

step "18. property-service từ chối ngừng dùng phòng P.101 đang có hợp đồng (chờ tối đa ${WAIT_SECONDS}s bản sao hợp đồng)"
# Bản sao hợp đồng ở property-service đến bất đồng bộ. Chưa tới thì ngừng dùng thành công (200): hoàn lại bằng
# reactivate rồi thử lại, để không để phòng ở trạng thái ngừng dùng và không dựa vào đoán thời gian.
deadline=$((SECONDS + WAIT_SECONDS))
while :; do
    http POST "$GATEWAY/api/property/v1/units/$UNIT_ID/deactivate" "$ADMIN_TOKEN"
    [ "$STATUS" = 200 ] || break
    http POST "$GATEWAY/api/property/v1/units/$UNIT_ID/reactivate" "$ADMIN_TOKEN"
    expect_status 200 "bước 18 (hoàn lại phòng vừa lỡ ngừng dùng)"
    [ "$SECONDS" -ge "$deadline" ] && fail "bước 18: mong HTTP 409 khi ngừng dùng phòng đang có hợp đồng, nhận 200 (property-service không nhận bản sao hợp đồng trong ${WAIT_SECONDS}s?)"
    sleep 1
done
expect_status 409 "bước 18"
[ "$(json_string code)" = HAS_ACTIVE_CONTRACT ] || fail "bước 18: mong code HAS_ACTIVE_CONTRACT: $(body)"
http GET "$GATEWAY/api/property/v1/units/$UNIT_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 18 (đọc lại phòng)"
body | tr -d ' ' | grep -qF '"active":true' || fail "bước 18: phòng phải còn đang dùng: $(body)"

# ---------------------------------------------------------------------------------------------------
# Bước 19 đến 23: vòng tính tiền hằng tháng (đồng hồ, kỳ, chốt kỳ, sửa chỉ số kỳ đã chốt).
# Dùng một phòng mới P.102 và hợp đồng bắt đầu từ ngày đọc của THÁNG HIỆN TẠI (đã qua hoặc là hôm nay), vì hợp đồng của
# bước 17 bắt đầu tháng sau nên chưa phải đọc trong kỳ tháng này. Ngày đọc của cơ sở đặt bằng ngày hôm nay (tối đa 20),
# để ngày đọc của tháng này luôn không sau hôm nay (chỉ số phải có ngày đọc trong khoảng 7 ngày trước ngày đọc đến hôm nay)
# và luôn không sau ngày 26 (ngày phát hành mặc định), nhờ vậy tiền thuê tháng sau thuộc đúng kỳ này.

CUR_YEAR="${TODAY%%-*}"; CUR_MONTH=$((10#$(echo "$TODAY" | cut -d- -f2))); CUR_DAY=$((10#$(echo "$TODAY" | cut -d- -f3)))
CUR_PERIOD="$(printf '%04d-%02d' "$CUR_YEAR" "$CUR_MONTH")"
NEXT_PERIOD="$(printf '%04d-%02d' "$YEAR" "$MONTH")"      # YEAR, MONTH: tháng sau (tính ở trên)
DIM_CUR="$(days_in_month "$CUR_YEAR" "$CUR_MONTH")"
READING_DAY=$CUR_DAY; [ "$READING_DAY" -le 20 ] || READING_DAY=20
READ_DATE="$(printf '%s-%02d' "$CUR_PERIOD" "$READING_DAY")"
# Lần đọc nhận phòng ghi đúng ngày bắt đầu, cũng là ngày đọc của kỳ (luôn trong cửa sổ "7 ngày trước ngày bắt đầu đến hôm
# nay", vì ngày đọc không sau hôm nay): dòng điện nước của kỳ có khoảng ngày một ngày (từ ngày được kẹp về ngày đọc).
MOVE_IN_DATE="$READ_DATE"
RENT2=6000000
FEE_PRICE=300000
# Chỉ số: điện nhận phòng 1000, kỳ 1160 (160 kWh, trải hai bậc), nước 500 và 511 (11 m3).
ELEC_START=1000; ELEC_READ=1160; ELEC_FIXED=1170; WATER_START=500; WATER_READ=511

# Tổng số tiền các dòng loại $1 trong thân phản hồi (mỗi dòng là một đối tượng phẳng chứa "type" và "amountVnd").
sum_type() {
    local s=0 v
    while read -r v; do s=$((s + v)); done < <(tr '{' '\n' < "$TMP/body" | { grep "\"type\" *: *\"$1\"" || true; } \
        | { grep -o '"amountVnd" *: *-*[0-9]*' || true; } | sed 's/.*: *//')
    echo "$s"
}
count_type() { tr '{' '\n' < "$TMP/body" | { grep -c "\"type\" *: *\"$1\"" || true; }; }
# Tiền điện theo bậc 100 x 2000, 100 x 2500, còn lại x 3000 (bảng giá mẫu), tính bằng số nguyên.
electricity_cost() {
    local u="$1" a b c
    a=$(( u < 100 ? u : 100 )); b=$(( u > 100 ? (u < 200 ? u - 100 : 100) : 0 )); c=$(( u > 200 ? u - 200 : 0 ))
    echo $(( a * 2000 + b * 2500 + c * 3000 ))
}

step "19. Cài đặt cơ sở (ngày đọc $READING_DAY), khoản điện bậc thang, nước một giá, phí dịch vụ; phòng P.102 với hai đồng hồ"
http PUT "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/settings" "$ADMIN_TOKEN" \
    "{\"readingDay\":$READING_DAY,\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\",\"issueDay\":26}}"
expect_status 200 "bước 19 (cài đặt cơ sở)"
[ "$(json_number readingDay)" = "$READING_DAY" ] || fail "bước 19: mong readingDay $READING_DAY: $(body)"
FEE_FROM="$CUR_YEAR-01-01"
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/fees" "$ADMIN_TOKEN" \
    "{\"name\":\"Điện\",\"kind\":\"METERED_TIERED\",\"meterType\":\"ELECTRICITY\",\"rate\":{\"effectiveFrom\":\"$FEE_FROM\",\"tiers\":[{\"upTo\":100,\"priceVnd\":2000},{\"upTo\":200,\"priceVnd\":2500},{\"upTo\":null,\"priceVnd\":3000}]}}"
expect_status 201 "bước 19 (khoản điện bậc thang)"
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/fees" "$ADMIN_TOKEN" \
    "{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\",\"rate\":{\"effectiveFrom\":\"$FEE_FROM\",\"unitPriceVnd\":17000}}"
expect_status 201 "bước 19 (khoản nước một giá)"
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/fees" "$ADMIN_TOKEN" \
    "{\"name\":\"Phí dịch vụ\",\"kind\":\"FIXED\",\"defaultQuantity\":1,\"rate\":{\"effectiveFrom\":\"$FEE_FROM\",\"unitPriceVnd\":$FEE_PRICE}}"
expect_status 201 "bước 19 (phí dịch vụ)"
http POST "$GATEWAY/api/property/v1/properties/$PROPERTY_ID/units" "$ADMIN_TOKEN" \
    "{\"code\":\"P.102\",\"name\":\"Phòng 102\",\"kind\":\"ROOM\",\"floor\":1,\"listedRentVnd\":$RENT2}"
expect_status 201 "bước 19 (phòng P.102)"
UNIT3_ID="$(json_string id)"
[ -n "$UNIT3_ID" ] || fail "bước 19: phản hồi không có id: $(body)"
# Bỏ các tin của property-service tới sau bước 17 (tin phòng P.102 và, nếu bước 18 lỡ ngừng dùng rồi bật lại, tin của lần đó),
# để các phép đếm tin của bước 20 đến 23 chỉ thấy tin của leasing.
sleep 3; drain_queue
wait_unit_copy "$UNIT3_ID"
expect_status 200 "bước 19 (bản sao phòng P.102)"
http POST "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/meters" "$ADMIN_TOKEN" '{"type":"ELECTRICITY","label":"Điện P.102"}'
expect_status 201 "bước 19 (đồng hồ điện)"
ELEC_METER_ID="$(json_string id)"
http POST "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/meters" "$ADMIN_TOKEN" '{"type":"WATER","label":"Nước P.102"}'
expect_status 201 "bước 19 (đồng hồ nước)"
WATER_METER_ID="$(json_string id)"
[ -n "$ELEC_METER_ID" ] && [ -n "$WATER_METER_ID" ] || fail "bước 19: thiếu mã đồng hồ"
http GET "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/meters" "$ADMIN_TOKEN"
expect_status 200 "bước 19 (liệt kê đồng hồ)"
[ "$(grep -o '"label"' "$TMP/body" | wc -l | tr -d ' ')" = 2 ] || fail "bước 19: mong đúng 2 đồng hồ đang dùng: $(body)"

step "20. Hợp đồng P.102 từ $READ_DATE: kích hoạt, nhập lần đọc nhận phòng (điện $ELEC_START, nước $WATER_START)"
http POST "$GATEWAY/api/leasing/v1/contracts" "$ADMIN_TOKEN" \
    "{\"unitId\":\"$UNIT3_ID\",\"tenantId\":\"$TENANT_ID\",\"startDate\":\"$READ_DATE\",\"rentVnd\":$RENT2}"
expect_status 201 "bước 20 (tạo nháp)"
CONTRACT3_ID="$(json_string id)"; CONTRACT3_VERSION="$(json_last_number version)"
[ -n "$CONTRACT3_ID" ] && [ -n "$CONTRACT3_VERSION" ] || fail "bước 20: thiếu id hay version: $(body)"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/activate" "$ADMIN_TOKEN" "{\"version\":$CONTRACT3_VERSION}"
expect_status 200 "bước 20 (kích hoạt; hợp đồng bắt đầu ngày đã qua hay hôm nay vẫn kích hoạt được)"
[ "$(json_string status)" = ACTIVE ] || fail "bước 20: mong status ACTIVE: $(body)"
http GET "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 20 (đọc lại hợp đồng)"
CONTRACT3_VERSION="$(json_last_number version)"
http PUT "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/move-in-readings" "$ADMIN_TOKEN" \
    "{\"readings\":[{\"meterId\":\"$ELEC_METER_ID\",\"value\":$ELEC_START,\"readingDate\":\"$MOVE_IN_DATE\"},{\"meterId\":\"$WATER_METER_ID\",\"value\":$WATER_START,\"readingDate\":\"$MOVE_IN_DATE\"}],\"version\":$CONTRACT3_VERSION}"
expect_status 200 "bước 20 (lần đọc nhận phòng)"
[ "$(grep -o '"kind" *: *"MOVE_IN"' "$TMP/body" | wc -l | tr -d ' ')" = 2 ] || fail "bước 20: mong 2 lần đọc MOVE_IN: $(body)"
# Hợp đồng thứ ba tạo và kích hoạt: hai ContractUpserted và một bản tính FIRST; lần đọc nhận phòng không phát gì.
expect_messages 3 "bước 20 (sự kiện của leasing)" leasing.contract.upserted.v1=2 leasing.receivable.calculated.v1=1

step "21. Mở kỳ $CUR_PERIOD, nhập chỉ số: thấp hơn lần đọc nhận phòng bị từ chối (400 READING_DECREASED), rồi nhập đúng"
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/periods" "$ADMIN_TOKEN" "{\"periodMonth\":\"$CUR_PERIOD\"}"
expect_status 201 "bước 21 (mở kỳ)"
PERIOD_ID="$(json_string id)"; PERIOD_VERSION="$(json_last_number version)"
[ -n "$PERIOD_ID" ] && [ -n "$PERIOD_VERSION" ] || fail "bước 21: thiếu id hay version của kỳ: $(body)"
[ "$(json_string status)" = OPEN ] || fail "bước 21: mong kỳ OPEN: $(body)"
[ "$(json_string readingDate)" = "$READ_DATE" ] || fail "bước 21: mong ngày đọc của kỳ $READ_DATE: $(body)"
expect_messages 1 "bước 21 (mở kỳ)" leasing.billing-period.upserted.v1=1
http PUT "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/readings/$ELEC_METER_ID" "$ADMIN_TOKEN" \
    "{\"value\":$((ELEC_START - 100)),\"readingDate\":\"$READ_DATE\"}"
expect_status 400 "bước 21 (chỉ số điện thấp hơn lần đọc nhận phòng)"
[ "$(json_string code)" = READING_DECREASED ] || fail "bước 21: mong code READING_DECREASED: $(body)"
http PUT "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/readings/$ELEC_METER_ID" "$ADMIN_TOKEN" \
    "{\"value\":$ELEC_READ,\"readingDate\":\"$READ_DATE\"}"
expect_status 200 "bước 21 (chỉ số điện)"
[ "$(json_number usage)" = "$((ELEC_READ - ELEC_START))" ] || fail "bước 21: mong lượng điện $((ELEC_READ - ELEC_START)): $(body)"
ELEC_READING_VERSION="$(json_last_number version)"
[ -n "$ELEC_READING_VERSION" ] || fail "bước 21: thiếu version của lần đọc điện: $(body)"
http PUT "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/readings/$WATER_METER_ID" "$ADMIN_TOKEN" \
    "{\"value\":$WATER_READ,\"readingDate\":\"$READ_DATE\"}"
expect_status 200 "bước 21 (chỉ số nước)"
[ "$(json_number usage)" = "$((WATER_READ - WATER_START))" ] || fail "bước 21: mong lượng nước $((WATER_READ - WATER_START)): $(body)"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 21 (xem kỳ)"
[ "$(json_number missingReadings)" = 0 ] || fail "bước 21: mong missingReadings 0: $(body)"
[ "$(json_number unconfirmedAnomalies)" = 0 ] || fail "bước 21: mong unconfirmedAnomalies 0: $(body)"

step "22. Chốt kỳ: kỳ sau chưa chốt được khi kỳ này còn mở; chốt kỳ $CUR_PERIOD (200), tin ra hàng đợi, tổng bản tính"
# Mở kỳ kế tiếp (hợp lệ: ngay sau kỳ mới nhất) rồi thử chốt: kỳ trước còn mở nên phải 409 PREVIOUS_PERIOD_OPEN.
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY_ID/periods" "$ADMIN_TOKEN" "{\"periodMonth\":\"$NEXT_PERIOD\"}"
expect_status 201 "bước 22 (mở kỳ kế tiếp)"
NEXT_PERIOD_ID="$(json_string id)"; NEXT_PERIOD_VERSION="$(json_last_number version)"
[ -n "$NEXT_PERIOD_ID" ] && [ -n "$NEXT_PERIOD_VERSION" ] || fail "bước 22: thiếu id hay version của kỳ kế tiếp: $(body)"
http POST "$GATEWAY/api/leasing/v1/periods/$NEXT_PERIOD_ID/close" "$ADMIN_TOKEN" "{\"version\":$NEXT_PERIOD_VERSION}"
expect_status 409 "bước 22 (chốt kỳ kế tiếp khi kỳ trước còn mở)"
[ "$(json_string code)" = PREVIOUS_PERIOD_OPEN ] || fail "bước 22: mong code PREVIOUS_PERIOD_OPEN: $(body)"
http POST "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/close" "$ADMIN_TOKEN" "{\"version\":$PERIOD_VERSION}"
expect_status 200 "bước 22 (chốt kỳ)"
[ "$(json_string status)" = CLOSED ] || fail "bước 22: mong kỳ CLOSED: $(body)"
# Hợp đồng của bước 17 bắt đầu tháng sau, chưa phải đọc và không có gì để tính: bị bỏ qua, không bản tính.
[ "$(grep -o '"receivableId"' "$TMP/body" | wc -l | tr -d ' ')" = 1 ] || fail "bước 22: mong đúng 1 bản tính (P.102): $(body)"
grep -q '"reason" *: *"NOTHING_TO_CHARGE"' "$TMP/body" || fail "bước 22: mong hợp đồng P.101 bị bỏ qua NOTHING_TO_CHARGE: $(body)"
expect_messages 3 "bước 22 (sự kiện chốt kỳ)" leasing.billing-period.upserted.v1=2 leasing.receivable.calculated.v1=1
grep -qE '\\"status\\": *\\"CLOSED\\"' "$TMP/payloads" || fail "bước 22: không có BillingPeriodUpserted mang status CLOSED: $(head -c 800 "$TMP/payloads")"
grep -qE '\\"kind\\": *\\"PERIOD\\"' "$TMP/payloads" || fail "bước 22: không có ReceivableCalculated mang kind PERIOD: $(head -c 800 "$TMP/payloads")"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/receivables" "$ADMIN_TOKEN"
expect_status 200 "bước 22 (bản tính của kỳ)"
# Số mong đợi tính lại tại đây bằng số nguyên (không lấy từ phản hồi):
#  - điện: bậc thang theo lượng dùng; nước: một giá; phí dịch vụ: chia theo số ngày hợp đồng ở trong tháng đọc
#    (từ ngày bắt đầu đến cuối tháng), làm tròn nửa lên; tiền thuê: phần đầu tháng bắt đầu đã nằm ở hóa đơn đầu, nên bản tính
#    kỳ này chỉ có đúng một tháng trọn (tháng sau, lịch trả trước hạn ngày 5, phát hành ngày 26 thuộc kỳ này).
EXPECT_ELEC="$(electricity_cost $((ELEC_READ - ELEC_START)))"
EXPECT_WATER=$(( (WATER_READ - WATER_START) * 17000 ))
FEE_DAYS=$((DIM_CUR - READING_DAY + 1))
EXPECT_FEE=$(( (FEE_PRICE * FEE_DAYS * 2 + DIM_CUR) / (2 * DIM_CUR) ))
EXPECT_TOTAL=$((RENT2 + EXPECT_ELEC + EXPECT_WATER + EXPECT_FEE))
[ "$(json_number totalVnd)" = "$EXPECT_TOTAL" ] || fail "bước 22: mong totalVnd $EXPECT_TOTAL (thuê $RENT2 + điện $EXPECT_ELEC + nước $EXPECT_WATER + phí $EXPECT_FEE = $FEE_PRICE×$FEE_DAYS/$DIM_CUR ngày), nhận: $(body)"
[ "$(sum_type ELECTRICITY)" = "$EXPECT_ELEC" ] || fail "bước 22: mong tiền điện $EXPECT_ELEC, nhận $(sum_type ELECTRICITY): $(body)"
[ "$(count_type ELECTRICITY)" = 2 ] || fail "bước 22: mong điện chia 2 bậc (2 dòng), nhận $(count_type ELECTRICITY): $(body)"
[ "$(sum_type WATER)" = "$EXPECT_WATER" ] || fail "bước 22: mong tiền nước $EXPECT_WATER, nhận $(sum_type WATER): $(body)"
[ "$(sum_type FIXED_FEE)" = "$EXPECT_FEE" ] || fail "bước 22: mong phí dịch vụ $EXPECT_FEE, nhận $(sum_type FIXED_FEE): $(body)"
[ "$(count_type RENT)" = 1 ] && [ "$(sum_type RENT)" = "$RENT2" ] || fail "bước 22: mong đúng một dòng tiền thuê $RENT2 (một tháng trọn), nhận $(count_type RENT) dòng, $(sum_type RENT): $(body)"
[ "$(json_number calcNo)" = 1 ] || fail "bước 22: mong calcNo 1: $(body)"
[ "$(json_string issueDate)" = "$CUR_PERIOD-26" ] || fail "bước 22: mong issueDate $CUR_PERIOD-26: $(body)"
[ "$(json_string dueDate)" = "$NEXT_PERIOD-05" ] || fail "bước 22: mong dueDate $NEXT_PERIOD-05: $(body)"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/summary" "$ADMIN_TOKEN"
expect_status 200 "bước 22 (tóm tắt kỳ)"
[ "$(json_number count)" = 1 ] && [ "$(json_number totalVnd)" = "$EXPECT_TOTAL" ] || fail "bước 22: tóm tắt mong 1 bản tính tổng $EXPECT_TOTAL: $(body)"

step "23. Sửa chỉ số điện của kỳ đã chốt ($ELEC_READ -> $ELEC_FIXED): bản tính calcNo 2 với tổng mới, thêm một tin ReceivableCalculated"
http PUT "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/readings/$ELEC_METER_ID" "$ADMIN_TOKEN" \
    "{\"value\":$ELEC_FIXED,\"readingDate\":\"$READ_DATE\",\"version\":$ELEC_READING_VERSION}"
expect_status 200 "bước 23 (sửa chỉ số kỳ đã chốt)"
[ "$(json_number usage)" = "$((ELEC_FIXED - ELEC_START))" ] || fail "bước 23: mong lượng điện $((ELEC_FIXED - ELEC_START)): $(body)"
EXPECT_ELEC2="$(electricity_cost $((ELEC_FIXED - ELEC_START)))"
EXPECT_TOTAL2=$((EXPECT_TOTAL - EXPECT_ELEC + EXPECT_ELEC2))
[ "$EXPECT_TOTAL2" != "$EXPECT_TOTAL" ] || fail "bước 23: lỗi kịch bản, số mới phải khác số cũ"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/receivables" "$ADMIN_TOKEN"
expect_status 200 "bước 23 (bản tính sau khi sửa)"
[ "$(json_number calcNo)" = 2 ] || fail "bước 23: mong calcNo 2: $(body)"
[ "$(json_number totalVnd)" = "$EXPECT_TOTAL2" ] || fail "bước 23: mong totalVnd $EXPECT_TOTAL2 (điện $EXPECT_ELEC2), nhận: $(body)"
[ "$(sum_type ELECTRICITY)" = "$EXPECT_ELEC2" ] || fail "bước 23: mong tiền điện $EXPECT_ELEC2, nhận $(sum_type ELECTRICITY): $(body)"
expect_messages 1 "bước 23 (sự kiện tính lại)" leasing.receivable.calculated.v1=1
grep -qE '\\"calcNo\\": *2' "$TMP/payloads" || fail "bước 23: tin ReceivableCalculated không mang calcNo 2: $(head -c 800 "$TMP/payloads")"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/summary" "$ADMIN_TOKEN"
expect_status 200 "bước 23 (tóm tắt kỳ)"
[ "$(json_number totalVnd)" = "$EXPECT_TOTAL2" ] || fail "bước 23: tóm tắt mong tổng $EXPECT_TOTAL2: $(body)"

# ---------------------------------------------------------------------------------------------------
# Bước 24 đến 28: trả phòng (kế hoạch 2d) trên hợp đồng P.102 của bước 20 đến 23: báo trả với ngày ra X = hôm nay, biên bản
# trả phòng, xem trước và chốt quyết toán, Tài chính (giả lập bằng tin gửi tay) báo cọc đã xử lý xong, hợp đồng kết thúc.
# Số tiền do kịch bản tự tính, chạy ngày nào cũng ra cùng kết luận:
#  - Tiền thuê đã tính đến T = cuối tháng sau (bản tính kỳ của bước 22), luôn sau X: quyết toán không có dòng tiền thuê mà có
#    gợi ý hoàn (Q-24) cho các ngày X + 1…T, tính theo từng dòng tiền thuê đã lưu (dòng của hóa đơn đầu, nếu X chưa phải cuối
#    tháng, và dòng tháng sau). Nhánh "T trước X" (quyết toán thu thêm tiền thuê) không xảy ra trong kịch bản này.
#  - Phí dịch vụ đã tính đến tháng này, cũng là tháng chứa X: quyết toán không có dòng phí. Báo trả tự tính lại bản tính kỳ chưa
#    phát hành: phí tháng này chia đến X (khác số cũ trừ khi hôm nay là ngày cuối tháng), tiền thuê đã tính giữ nguyên (R3).
#  - Điện nước: đoạn cuối từ chỉ số kỳ (điện 1.170 sau khi sửa ở bước 23, nước 511) đến chỉ số trả phòng, bậc thang tính riêng.
# Tài chính chưa có (kế hoạch 3): tin "hóa đơn đã phát hành" và "cọc đã xử lý xong" được gửi tay lên exchange bmy.events qua
# API quản trị của RabbitMQ, với phong bì đầy đủ (EventEnvelope) và eventId mới mỗi lần chạy.

# Ngày ra X = hôm nay (giờ Việt Nam). Các phép tính dưới đây chỉ dựa vào X, nên đặt X là một ngày khác trong tháng này
# (không trước ngày đọc) cũng đúng; ngày lập biên bản, ngày chốt và ngày xử lý cọc vẫn là hôm nay.
MOVE_OUT="$TODAY"; MOVE_OUT_DAY=$((10#${MOVE_OUT##*-}))
AFTER_MOVE_OUT="$(date -u -d "$MOVE_OUT +1 day" +%Y-%m-%d)"   # ngày đầu phòng trống sau khi chốt
NEXT_YEAR="$YEAR"; NEXT_MONTH="$MONTH"            # tháng sau (tính ở trên, trước bước 14)
DIM_NEXT="$(days_in_month "$NEXT_YEAR" "$NEXT_MONTH")"
ELEC_OUT=1250; WATER_OUT=514; DAMAGE=350000
prorate() { echo $(( ($1 * $2 * 2 + $3) / (2 * $3) )); }   # chia ngày, làm tròn nửa lên (Q-11)

# UUID ngẫu nhiên (dạng phiên bản 4) chỉ bằng od, có sẵn trên Linux lẫn Git Bash (không cần uuidgen).
new_uuid() {
    local h
    h="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
    printf '%s-%s-4%s-%x%s-%s' "${h:0:8}" "${h:8:4}" "${h:13:3}" $(( (16#${h:16:1} & 3) | 8 )) "${h:17:3}" "${h:20:12}"
}
# Gửi một sự kiện như Tài chính sẽ gửi: phong bì EventEnvelope đầy đủ lên exchange bmy.events, routing key = type,
# messageId = eventId; đòi RabbitMQ trả "routed":true (có hàng đợi nhận). $1 type, $2 aggregateId, $3 thân payload (JSON).
publish_event() {
    local type="$1" aggregate="$2" payload="$3" event_id envelope escaped code
    event_id="$(new_uuid)"
    envelope="{\"eventId\":\"$event_id\",\"type\":\"$type\",\"version\":1,\"occurredAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\",\"aggregateId\":\"$aggregate\",\"aggregateVersion\":1,\"payload\":$payload}"
    escaped="$(printf '%s' "$envelope" | sed 's/\\/\\\\/g; s/"/\\"/g')"
    code="$(rabbit POST "/exchanges/%2F/bmy.events/publish" "{\"properties\":{\"content_type\":\"application/json\",\"content_encoding\":\"UTF-8\",\"message_id\":\"$event_id\",\"delivery_mode\":2},\"routing_key\":\"$type\",\"payload\":\"$escaped\",\"payload_encoding\":\"string\"}")"
    [ "$code" = 200 ] || fail "gửi tin $type: HTTP $code $(cat "$TMP/rabbit")"
    grep -q '"routed" *: *true' "$TMP/rabbit" || fail "gửi tin $type: không hàng đợi nào nhận (leasing-service chưa gắn khóa này?): $(cat "$TMP/rabbit")"
}
# Số tin đang nằm ở hàng đợi lỗi $1 (để in khi một bước chờ tin bị quá hạn).
dlq_depth() {
    local code
    code="$(rabbit GET "/queues/%2F/$1")"
    if [ "$code" = 200 ]; then
        { grep -o '"messages" *: *[0-9]*' "$TMP/rabbit" || true; } | head -n 1 | sed 's/.*: *//'
    else
        echo "không đọc được (HTTP $code)"
    fi
}
contract_status() {
    http GET "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID" "$ADMIN_TOKEN"
    expect_status 200 "$1 (đọc lại hợp đồng P.102)"
}

step "24. Báo trả phòng P.102, ngày ra $MOVE_OUT (hôm nay): NOTICE_GIVEN, sự kiện mang moveOutDate, bản tính kỳ tự tính lại"
contract_status "bước 24"
CONTRACT3_VERSION="$(json_last_number version)"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/notice" "$ADMIN_TOKEN" \
    "{\"moveOutDate\":\"$MOVE_OUT\",\"version\":$CONTRACT3_VERSION}"
expect_status 200 "bước 24 (báo trả)"
[ "$(json_string status)" = NOTICE_GIVEN ] || fail "bước 24: mong status NOTICE_GIVEN: $(body)"
[ "$(json_string moveOutDate)" = "$MOVE_OUT" ] && [ "$(json_string noticeGivenOn)" = "$TODAY" ] \
    || fail "bước 24: mong moveOutDate $MOVE_OUT và noticeGivenOn $TODAY: $(body)"
CONTRACT3_VERSION="$(json_last_number version)"
# Phí tháng này của bản tính kỳ (chưa phát hành) chia lại đến X; tiền thuê tháng sau đã tính giữ nguyên (phán quyết R3).
FEE_X=$(prorate "$FEE_PRICE" $((MOVE_OUT_DAY - READING_DAY + 1)) "$DIM_CUR")
EXPECT_TOTAL3=$((EXPECT_TOTAL2 - EXPECT_FEE + FEE_X))
if [ "$FEE_X" = "$EXPECT_FEE" ]; then EXPECT_CALC_NO=2; RECALC_EVENTS=0; else EXPECT_CALC_NO=3; RECALC_EVENTS=1; fi
expect_messages $((1 + RECALC_EVENTS)) "bước 24 (sự kiện báo trả)" \
    leasing.contract.upserted.v1=1 leasing.receivable.calculated.v1="$RECALC_EVENTS"
grep -qE '\\"status\\": *\\"NOTICE_GIVEN\\"' "$TMP/payloads" || fail "bước 24: không có ContractUpserted mang status NOTICE_GIVEN: $(head -c 800 "$TMP/payloads")"
grep -qE "\\\\\"moveOutDate\\\\\": *\\\\\"$MOVE_OUT\\\\\"" "$TMP/payloads" || fail "bước 24: ContractUpserted không mang moveOutDate $MOVE_OUT: $(head -c 800 "$TMP/payloads")"
http GET "$GATEWAY/api/leasing/v1/periods/$PERIOD_ID/receivables" "$ADMIN_TOKEN"
expect_status 200 "bước 24 (bản tính kỳ sau khi báo trả)"
[ "$(json_number calcNo)" = "$EXPECT_CALC_NO" ] || fail "bước 24: mong calcNo $EXPECT_CALC_NO (phí chia đến ngày ra $FEE_X, trước $EXPECT_FEE): $(body)"
[ "$(json_number totalVnd)" = "$EXPECT_TOTAL3" ] || fail "bước 24: mong totalVnd $EXPECT_TOTAL3 (phí $FEE_X = $FEE_PRICE×$((MOVE_OUT_DAY - READING_DAY + 1))/$DIM_CUR ngày): $(body)"
[ "$(count_type RENT)" = 1 ] && [ "$(sum_type RENT)" = "$RENT2" ] || fail "bước 24: tiền thuê tháng sau đã tính phải giữ nguyên $RENT2: $(body)"
PERIOD_RECEIVABLE_ID="$(json_string receivableId)"; PERIOD_CALC_NO="$(json_number calcNo)"
[ -n "$PERIOD_RECEIVABLE_ID" ] || fail "bước 24: thiếu receivableId của bản tính kỳ: $(body)"

step "25. Biên bản trả phòng: chỉ số thấp hơn chỉ số kỳ bị từ chối, rồi điện $ELEC_OUT, nước $WATER_OUT; khóa với ghi chú \"Khách không ký\""
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/handovers" "$ADMIN_TOKEN" '{"kind":"CHECK_OUT"}'
expect_status 201 "bước 25 (lập biên bản trả phòng)"
HANDOVER_ID="$(json_string id)"; HANDOVER_VERSION="$(json_number version)"
[ -n "$HANDOVER_ID" ] && [ -n "$HANDOVER_VERSION" ] || fail "bước 25: thiếu id hay version của biên bản: $(body)"
[ "$(json_string status)" = DRAFT ] && [ "$(json_string performedOn)" = "$TODAY" ] || fail "bước 25: mong biên bản DRAFT lập ngày $TODAY: $(body)"
http PUT "$GATEWAY/api/leasing/v1/handovers/$HANDOVER_ID/readings" "$ADMIN_TOKEN" \
    "{\"readings\":[{\"meterId\":\"$ELEC_METER_ID\",\"value\":$((ELEC_FIXED - 1))},{\"meterId\":\"$WATER_METER_ID\",\"value\":$WATER_OUT}],\"version\":$HANDOVER_VERSION}"
expect_status 400 "bước 25 (chỉ số điện trả phòng thấp hơn chỉ số kỳ $ELEC_FIXED)"
[ "$(json_string code)" = READING_DECREASED ] || fail "bước 25: mong code READING_DECREASED: $(body)"
http PUT "$GATEWAY/api/leasing/v1/handovers/$HANDOVER_ID/readings" "$ADMIN_TOKEN" \
    "{\"readings\":[{\"meterId\":\"$ELEC_METER_ID\",\"value\":$ELEC_OUT},{\"meterId\":\"$WATER_METER_ID\",\"value\":$WATER_OUT}],\"version\":$HANDOVER_VERSION}"
expect_status 200 "bước 25 (chỉ số trả phòng)"
[ "$(grep -o '"readingDate" *: *"'"$TODAY"'"' "$TMP/body" | wc -l | tr -d ' ')" = 2 ] || fail "bước 25: mong 2 lần đọc trả phòng ngày $TODAY: $(body)"
HANDOVER_VERSION="$(json_number version)"
http POST "$GATEWAY/api/leasing/v1/handovers/$HANDOVER_ID/lock" "$ADMIN_TOKEN" \
    "{\"lockNote\":\"Khách không ký\",\"version\":$HANDOVER_VERSION}"
expect_status 200 "bước 25 (khóa biên bản)"
[ "$(json_string status)" = LOCKED ] || fail "bước 25: mong biên bản LOCKED: $(body)"
[ "$(json_string lockNote)" = "Khách không ký" ] || fail "bước 25: ghi chú khóa không về nguyên dấu: $(body)"

step "26. Xem trước quyết toán: chặn vì bản tính kỳ chưa phát hành; Tài chính báo ISSUED; hết chặn, tổng và gợi ý hoàn đúng số"
http GET "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/settlement" "$ADMIN_TOKEN"
expect_status 200 "bước 26 (xem trước khi bản tính kỳ chưa phát hành)"
grep -q '"code" *: *"PERIOD_RECEIVABLE_NOT_ISSUED"' "$TMP/body" || fail "bước 26: mong điều kiện chặn PERIOD_RECEIVABLE_NOT_ISSUED: $(body)"
[ "$(grep -o '"code"' "$TMP/body" | wc -l | tr -d ' ')" = 1 ] || fail "bước 26: mong đúng một điều kiện chặn (biên bản đã khóa, đủ chỉ số): $(body)"
# Trước khi chốt, hợp đồng không thời hạn còn giữ phòng: từ ngày sau ngày ra phòng chưa trống.
http GET "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/availability?from=$AFTER_MOVE_OUT" "$ADMIN_TOKEN"
expect_status 200 "bước 26 (tình trạng trống từ $AFTER_MOVE_OUT, trước khi chốt)"
body | tr -d ' ' | grep -qF '"available":false' || fail "bước 26: trước khi chốt phòng chưa được trống từ $AFTER_MOVE_OUT: $(body)"
publish_event finance.invoice.upserted.v1 "$(new_uuid)" \
    "{\"invoiceId\":\"$(new_uuid)\",\"receivableId\":\"$PERIOD_RECEIVABLE_ID\",\"calcNo\":$PERIOD_CALC_NO,\"status\":\"ISSUED\"}"
deadline=$((SECONDS + WAIT_SECONDS))
while :; do
    http GET "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/settlement" "$ADMIN_TOKEN"
    expect_status 200 "bước 26 (xem trước sau khi Tài chính báo ISSUED)"
    body | tr -d ' ' | grep -qF '"blockers":[]' && break
    [ "$SECONDS" -ge "$deadline" ] && fail "bước 26: sau ${WAIT_SECONDS}s vẫn còn điều kiện chặn (leasing-service không nhận tin ISSUED? hàng đợi lỗi leasing.finance-invoice.dlq: $(dlq_depth leasing.finance-invoice.dlq) tin): $(body)"
    sleep 0.5
done
EXPECT_SETTLE_ELEC="$(electricity_cost $((ELEC_OUT - ELEC_FIXED)))"
EXPECT_SETTLE_WATER=$(( (WATER_OUT - WATER_READ) * 17000 ))
EXPECT_SETTLE=$((EXPECT_SETTLE_ELEC + EXPECT_SETTLE_WATER))
[ "$(json_number totalVnd)" = "$EXPECT_SETTLE" ] || fail "bước 26: mong totalVnd $EXPECT_SETTLE (điện $EXPECT_SETTLE_ELEC + nước $EXPECT_SETTLE_WATER), nhận: $(body)"
[ "$(sum_type ELECTRICITY)" = "$EXPECT_SETTLE_ELEC" ] && [ "$(sum_type WATER)" = "$EXPECT_SETTLE_WATER" ] \
    || fail "bước 26: mong điện $EXPECT_SETTLE_ELEC, nước $EXPECT_SETTLE_WATER: $(body)"
[ "$(count_type RENT)" = 0 ] && [ "$(count_type FIXED_FEE)" = 0 ] || fail "bước 26: tiền thuê đã tính qua ngày ra và phí đã tính đến tháng này: không được có dòng tiền thuê hay phí: $(body)"
[ "$(json_number depositVnd)" = "$RENT2" ] || fail "bước 26: mong depositVnd $RENT2: $(body)"
# Gợi ý hoàn: dòng hóa đơn đầu (đến cuối tháng này) có DIM_CUR - MOVE_OUT_DAY ngày sau X, dòng tháng sau trọn tháng.
EXPECT_UNUSED=$((DIM_CUR - MOVE_OUT_DAY + DIM_NEXT))
EXPECT_REFUND=$(( $(prorate "$RENT2" $((DIM_CUR - MOVE_OUT_DAY)) "$DIM_CUR") + RENT2 ))
EXPECT_PAID_THROUGH="$(printf '%04d-%02d-%02d' "$NEXT_YEAR" "$NEXT_MONTH" "$DIM_NEXT")"
[ "$(json_string paidThrough)" = "$EXPECT_PAID_THROUGH" ] && [ "$(json_number unusedDays)" = "$EXPECT_UNUSED" ] \
    && [ "$(json_number suggestedRefundVnd)" = "$EXPECT_REFUND" ] \
    || fail "bước 26: mong gợi ý hoàn đến $EXPECT_PAID_THROUGH, $EXPECT_UNUSED ngày, $EXPECT_REFUND: $(body)"

step "27. Thêm dòng bồi thường $DAMAGE, chốt quyết toán: DEPOSIT_PENDING, tin ReceivableCalculated SETTLEMENT, phòng trống từ $AFTER_MOVE_OUT"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/settlement/lines" "$ADMIN_TOKEN" \
    "{\"type\":\"DAMAGE\",\"description\":\"Rèm cửa rách\",\"amountVnd\":$DAMAGE}"
expect_status 201 "bước 27 (dòng bồi thường)"
[ "$(json_string description)" = "Rèm cửa rách" ] || fail "bước 27: diễn giải không về nguyên dấu: $(body)"
http POST "$GATEWAY/api/leasing/v1/contracts/$CONTRACT3_ID/settlement/close" "$ADMIN_TOKEN" "{\"version\":$CONTRACT3_VERSION}"
expect_status 200 "bước 27 (chốt quyết toán)"
[ "$(json_string status)" = DEPOSIT_PENDING ] || fail "bước 27: mong status DEPOSIT_PENDING: $(body)"
[ "$(json_number totalVnd)" = "$((EXPECT_SETTLE + DAMAGE))" ] || fail "bước 27: mong quyết toán totalVnd $((EXPECT_SETTLE + DAMAGE)) (điện nước $EXPECT_SETTLE + bồi thường $DAMAGE): $(body)"
[ "$(json_string issueDate)" = "$TODAY" ] && [ "$(json_string dueDate)" = "$TODAY" ] || fail "bước 27: quyết toán phát hành và đến hạn ngày chốt $TODAY: $(body)"
grep -qF '"Rèm cửa rách"' "$TMP/body" || fail "bước 27: quyết toán thiếu dòng \"Rèm cửa rách\": $(body)"
expect_messages 2 "bước 27 (sự kiện chốt quyết toán)" leasing.contract.upserted.v1=1 leasing.receivable.calculated.v1=1
grep -qE '\\"status\\": *\\"DEPOSIT_PENDING\\"' "$TMP/payloads" || fail "bước 27: không có ContractUpserted mang status DEPOSIT_PENDING: $(head -c 800 "$TMP/payloads")"
grep -qE '\\"kind\\": *\\"SETTLEMENT\\"' "$TMP/payloads" || fail "bước 27: không có ReceivableCalculated mang kind SETTLEMENT: $(head -c 800 "$TMP/payloads")"
# Dòng lịch thu ngắn về [ngày bắt đầu, X]: ngày ra còn bận, từ ngày sau đó trống.
http GET "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/availability?from=$AFTER_MOVE_OUT" "$ADMIN_TOKEN"
expect_status 200 "bước 27 (tình trạng trống từ $AFTER_MOVE_OUT)"
body | tr -d ' ' | grep -qF '"available":true' || fail "bước 27: sau khi chốt phòng phải trống từ $AFTER_MOVE_OUT: $(body)"
http GET "$GATEWAY/api/leasing/v1/units/$UNIT3_ID/availability?from=$MOVE_OUT" "$ADMIN_TOKEN"
expect_status 200 "bước 27 (tình trạng trống từ $MOVE_OUT)"
body | tr -d ' ' | grep -qF '"available":false' || fail "bước 27: ngày ra $MOVE_OUT vẫn thuộc hợp đồng, phòng chưa trống: $(body)"

step "28. Tài chính báo cọc đã xử lý xong: hợp đồng ENDED (chờ tối đa ${WAIT_SECONDS}s); ngừng dùng phòng P.102 ở property-service được"
publish_event finance.deposit.settled.v1 "$CONTRACT3_ID" "{\"contractId\":\"$CONTRACT3_ID\",\"settledOn\":\"$TODAY\"}"
deadline=$((SECONDS + WAIT_SECONDS))
while :; do
    contract_status "bước 28"
    [ "$(json_string status)" = ENDED ] && break
    if [ "$SECONDS" -ge "$deadline" ]; then
        echo "   hàng đợi lỗi leasing.finance-invoice.dlq: $(dlq_depth leasing.finance-invoice.dlq) tin" >&2
        echo "   log của leasing-service về tin của Tài chính:" >&2
        compose logs --no-color --tail 300 leasing-service 2>&1 | { grep -E "cọc|finance-invoice|$CONTRACT3_ID" || true; } | tail -n 20 >&2 || true
        fail "bước 28: sau ${WAIT_SECONDS}s hợp đồng vẫn $(json_string status), mong ENDED"
    fi
    sleep 0.5
done
[ "$(json_string endedOn)" = "$TODAY" ] || fail "bước 28: mong endedOn $TODAY: $(body)"
expect_messages 1 "bước 28 (sự kiện kết thúc)" leasing.contract.upserted.v1=1
grep -qE '\\"status\\": *\\"ENDED\\"' "$TMP/payloads" || fail "bước 28: không có ContractUpserted mang status ENDED: $(head -c 800 "$TMP/payloads")"
# Bản sao hợp đồng ở property-service đến bất đồng bộ: còn 409 HAS_ACTIVE_CONTRACT thì thử lại tới hạn chờ.
deadline=$((SECONDS + WAIT_SECONDS))
while :; do
    http POST "$GATEWAY/api/property/v1/units/$UNIT3_ID/deactivate" "$ADMIN_TOKEN"
    [ "$STATUS" = 409 ] && [ "$(json_string code)" = HAS_ACTIVE_CONTRACT ] || break
    [ "$SECONDS" -ge "$deadline" ] && fail "bước 28: sau ${WAIT_SECONDS}s property-service vẫn chặn ngừng dùng P.102 (HAS_ACTIVE_CONTRACT)"
    sleep 1
done
expect_status 200 "bước 28 (ngừng dùng phòng P.102 sau khi hợp đồng kết thúc)"
body | tr -d ' ' | grep -qF '"active":false' || fail "bước 28: phòng P.102 phải ngừng dùng: $(body)"

# ---------------------------------------------------------------------------------------------------
# Bước 29 đến 32: nhập hợp đồng đang chạy và mẫu hợp đồng (kế hoạch 2e), trên phòng P.201 của cơ sở thứ hai (bước 12, 13).
# Cơ sở này mới mỗi lần chạy, chưa có kỳ nào và phòng không có đồng hồ: không cần chỉ số mở đầu (phán quyết R4 không chạm),
# con trỏ phí mặc định là tháng trước, và sửa, hủy chạy khi hợp đồng chưa có bản tính nào (có thì 409 OPENING_BALANCE_LOCKED).
# Hợp đồng nhập bắt đầu ngày 1 tháng trước (không bao giờ sau hôm nay), lịch mặc định của cơ sở (hạn ngày 5, trả trước: tháng
# tiền thuê là tháng lịch), tiền thuê đã trả đến cuối tháng này (ngày cuối một tháng tiền thuê, Q-31), cọc đang giữ 6.000.000,
# nợ mở đầu là tiền điện nước, không phải tiền thuê (phán quyết R8: tiền thuê thu từ ngày sau mốc, nên tiền thuê không được nằm
# thêm trong nợ). Phiên bản của số dư mở đầu bắt đầu từ 0 (phán quyết R1): nhập 0, sửa 1, hủy 2.
if [ "$CUR_MONTH" = 1 ]; then PREV_YEAR=$((CUR_YEAR - 1)); PREV_MONTH=12; else PREV_YEAR=$CUR_YEAR; PREV_MONTH=$((CUR_MONTH - 1)); fi
PREV_PERIOD="$(printf '%04d-%02d' "$PREV_YEAR" "$PREV_MONTH")"
IMPORT_START="$PREV_PERIOD-01"
PAID_THROUGH="$(printf '%s-%02d' "$CUR_PERIOD" "$DIM_CUR")"
IMPORT_RENT=6000000; DEPOSIT_HELD=6000000; OPENING_DEBT=1500000; OPENING_DEBT2=2000000
DEBT_NOTE="Tiền điện nước tháng $PREV_MONTH/$PREV_YEAR chưa trả"
TENANT2_NAME="Trần Thị Ánh Nguyệt"
DOCX_TYPE="application/vnd.openxmlformats-officedocument.wordprocessingml.document"

# Trường $1 của khối "openingBalance" (khối phẳng) trong thân phản hồi; không có thì in rỗng.
ob_field() {
    { grep -o '"openingBalance" *: *{[^}]*}' "$TMP/body" || true; } > "$TMP/ob"
    { grep -oE "\"$1\" *: *(\"[^\"]*\"|-?[0-9]+)" "$TMP/ob" || true; } | head -n 1 | sed -E 's/^[^:]*: *"?([^"]*)"?$/\1/'
}
# Phiên bản của chính hợp đồng (trường "version" mức ngoài cùng), không lẫn với "version" của khối "openingBalance": bỏ khối đó
# (khối phẳng, không có } bên trong) rồi đòi còn đúng một trường "version". Không đúng một thì in rỗng (phép so sau đó hỏng).
contract_version() {
    tr -d '\r\n' < "$TMP/body" | sed -E 's/"openingBalance" *: *\{[^}]*\}//' > "$TMP/contract-only"
    { grep -oE '"version" *: *[0-9]+' "$TMP/contract-only" || true; } > "$TMP/contract-versions"
    [ "$(wc -l < "$TMP/contract-versions" | tr -d ' ')" = 1 ] && sed -E 's/.*: *//' "$TMP/contract-versions" || true
}
# Không có tin nào trên hàng đợi tạm trong $2 giây: rút hàng đợi mỗi nửa giây suốt khoảng đó. Tiến trình đẩy (outbox) chạy mỗi
# giây, nên $2 giây là $2 lượt đẩy. Chỉ chứng minh không có tin nào tới trong khoảng đó; không chứng minh được là về sau cũng không
# có (một tin kẹt lại lâu hơn vẫn lọt), và chỉ thấy tin có khóa đã gắn vào hàng đợi tạm (property.#, leasing.#).
expect_no_messages() {
    local label="$1" seconds="$2" deadline
    : > "$TMP/keys"; : > "$TMP/payloads"
    deadline=$((SECONDS + seconds))
    while [ "$SECONDS" -lt "$deadline" ]; do
        drain_queue
        sleep 0.5
    done
    drain_queue
    [ "$(key_count)" = 0 ] || fail "$label: mong không có tin nào trong ${seconds}s, nhận $(key_count): $(sort "$TMP/keys" | uniq -c | tr '\n' ';')"
}
# Phong bì của từng tin khóa $1 trong $TMP/payloads (các tin vừa lấy ở expect_messages; JSON nằm trong chuỗi nên dấu nháy là \"),
# mỗi tin một dòng.
envelopes_of() {
    { grep -oE '"payload":"([^"\\]|\\.)*"' "$TMP/payloads" || true; } | { grep -E "\\\\\"type\\\\\": *\\\\\"$1\\\\\"" || true; }
}
# Biểu thức (grep -E) cho một trường số / chuỗi trong phong bì đã thoát dấu nháy.
ev_num() { printf '\\\\"%s\\\\": *%s[,}]' "$1" "$2"; }
ev_str() { printf '\\\\"%s\\\\": *\\\\"%s\\\\"' "$1" "$2"; }
# expect_envelope KHÓA NHÃN BIỂU_THỨC...: trong các tin vừa lấy có đúng một tin khóa KHÓA, và phong bì của nó khớp mọi biểu thức.
expect_envelope() {
    local key="$1" label="$2" re; shift 2
    envelopes_of "$key" > "$TMP/envelopes"
    [ "$(wc -l < "$TMP/envelopes" | tr -d ' ')" = 1 ] || fail "$label: mong đúng một tin $key: $(head -c 1200 "$TMP/envelopes")"
    for re in "$@"; do
        grep -qE "$re" "$TMP/envelopes" || fail "$label: tin $key không khớp /$re/: $(head -c 1500 "$TMP/envelopes")"
    done
}

# Viết số nguyên không dấu dạng little-endian 2 / 4 byte (cho đầu mục zip).
le16() { printf "\\$(printf '%03o' $(( $1 & 255 )))\\$(printf '%03o' $(( ($1 >> 8) & 255 )))"; }
le32() { le16 $(( $1 & 65535 )); le16 $(( ($1 >> 16) & 65535 )); }
# zip_deflate TỆP_RA THƯ_MỤC TÊN...: tệp zip (nén DEFLATE) gồm các tệp TÊN trong THƯ_MỤC, đúng thứ tự truyền vào, không mục thư
# mục, không trường thêm, không data descriptor. Dữ liệu nén và CRC-32 lấy từ gzip (gzip -n: đầu 10 byte, cuối là CRC-32 và cỡ
# gốc, cả hai little-endian như zip), nên chỉ cần gzip, có sẵn trong Git Bash lẫn trên máy CI (zip và python3 thì không chắc).
zip_deflate() {
    local out="$1" dir="$2"; shift 2
    local gz="$TMP/zip-entry.gz" cd="$TMP/zip-cd" offset=0 count=0 name size csize cdsize
    : > "$out"; : > "$cd"
    for name in "$@"; do
        gzip -n -c "$dir/$name" > "$gz"
        size="$(wc -c < "$dir/$name" | tr -d ' ')"
        csize=$(( $(wc -c < "$gz" | tr -d ' ') - 18 ))
        # Cắt bằng tệp tạm, không bằng ống "tail | head": head thôi đọc sớm thì tail nhận SIGPIPE, và dưới set -o pipefail
        # cả ống (và script) thất bại tùy lúc.
        tail -c 8 "$gz" > "$TMP/zip-tail"
        head -c 4 "$TMP/zip-tail" > "$TMP/zip-crc"
        tail -c +11 "$gz" > "$TMP/zip-body"
        head -c "$csize" "$TMP/zip-body" > "$TMP/zip-data"
        # Đầu mục cục bộ: chữ ký, cần bản 2.0, không cờ, DEFLATE, giờ 00:00 ngày 01/01/1980, CRC, cỡ nén, cỡ gốc, độ dài tên, 0.
        { printf 'PK\003\004\024\000\000\000\010\000\000\000\041\000'; cat "$TMP/zip-crc"; le32 "$csize"; le32 "$size"
          le16 "${#name}"; le16 0; printf '%s' "$name"; cat "$TMP/zip-data"; } >> "$out"
        # Mục thư mục trung tâm: như trên, thêm độ dài chú thích, đĩa, thuộc tính (đều 0) và vị trí đầu mục cục bộ.
        { printf 'PK\001\002\024\000\024\000\000\000\010\000\000\000\041\000'; cat "$TMP/zip-crc"; le32 "$csize"; le32 "$size"
          le16 "${#name}"; le16 0; le16 0; le16 0; le16 0; le32 0; le32 "$offset"; printf '%s' "$name"; } >> "$cd"
        offset="$(wc -c < "$out" | tr -d ' ')"; count=$((count + 1))
    done
    cdsize="$(wc -c < "$cd" | tr -d ' ')"
    cat "$cd" >> "$out"
    { printf 'PK\005\006\000\000\000\000'; le16 "$count"; le16 "$count"; le32 "$cdsize"; le32 "$offset"; le16 0; } >> "$out"
}
# make_docx TỆP_RA CHỮ: tài liệu Word tối thiểu (ba phần, [Content_Types].xml đứng đầu); mỗi dòng của CHỮ là một đoạn văn trong
# đúng một <w:t>, nên chỗ điền {{...}} không bị tách. CHỮ không chứa &, < hay >.
make_docx() {
    local out="$1" text="$2" dir="$TMP/docx-src" line
    rm -rf "$dir"; mkdir -p "$dir/_rels" "$dir/word"
    printf '%s' '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>' > "$dir/[Content_Types].xml"
    printf '%s' '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>' > "$dir/_rels/.rels"
    { printf '%s' '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>'
      while IFS= read -r line; do printf '<w:p><w:r><w:t xml:space="preserve">%s</w:t></w:r></w:p>' "$line"; done <<< "$text"
      printf '%s' '<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="709" w:footer="709" w:gutter="0"/></w:sectPr></w:body></w:document>'
    } > "$dir/word/document.xml"
    zip_deflate "$out" "$dir" '[Content_Types].xml' _rels/.rels word/document.xml
    unzip -tq "$out" >/dev/null 2>&1 || fail "bước 31: lỗi kịch bản, tệp mẫu thử dựng ra không phải zip hợp lệ (unzip -t)"
}
# upload_template TỆP TÊN_TỆP NHÃN: xin vé tải mẫu hợp đồng của cơ sở thứ hai lên (đúng cỡ, kiểu DOCX), PUT lên kho, báo xong;
# mã HTTP của lần báo xong để lại ở STATUS, thân ở $TMP/body.
upload_template() {
    local file="$1" name="$2" label="$3" size
    size="$(wc -c < "$file" | tr -d ' ')"
    http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY2_ID/contract-template" "$ADMIN_TOKEN" \
        "{\"fileName\":\"$name\",\"contentType\":\"$DOCX_TYPE\",\"sizeBytes\":$size}"
    expect_status 201 "$label (xin đường tải mẫu lên)"
    TEMPLATE_FILE_ID="$(json_string fileId)"
    put_upload "$file" "$label"
    http POST "$GATEWAY/api/leasing/v1/files/$TEMPLATE_FILE_ID/complete" "$ADMIN_TOKEN"
}

IMPORT_BODY="{\"unitId\":\"$UNIT2_ID\",\"tenantId\":\"__TENANT__\",\"startDate\":\"$IMPORT_START\",\"rentPeriods\":[{\"effectiveFrom\":\"$IMPORT_START\",\"rentVnd\":$IMPORT_RENT}],\"openingBalance\":{\"depositHeldVnd\":$DEPOSIT_HELD,\"openingDebtVnd\":$OPENING_DEBT,\"debtDescription\":\"$DEBT_NOTE\",\"rentPaidThrough\":\"$PAID_THROUGH\"}}"
step "29. Nhập hợp đồng đang chạy P.201 (từ $IMPORT_START, đã trả đến $PAID_THROUGH, cọc $DEPOSIT_HELD, nợ $OPENING_DEBT): staff 403, quản trị 201, hai tin phiên bản 0"
# Lấy hết tin của property-service do bước 28 sinh ra (phòng P.102 ngừng dùng: đúng một property.unit.upserted.v1), chờ tới khi
# nó tới (tối đa ${WAIT_SECONDS}s) rồi thêm 3 giây bắt tin thừa, thay cho "ngủ 3 giây rồi rút": các phép đếm tin từ đây chỉ thấy
# tin của leasing.
expect_messages 1 "bước 29 (tin ngừng dùng phòng P.102 của bước 28)" property.unit.upserted.v1=1
http POST "$GATEWAY/api/leasing/v1/tenants" "$ADMIN_TOKEN" "{\"fullName\":\"$TENANT2_NAME\",\"phone\":\"0912345678\"}"
expect_status 201 "bước 29 (tạo khách)"
TENANT2_ID="$(json_string id)"
[ -n "$TENANT2_ID" ] || fail "bước 29: phản hồi không có id: $(body)"
IMPORT_BODY="${IMPORT_BODY/__TENANT__/$TENANT2_ID}"
# Một khoản phí của cơ sở thứ hai, để dòng phí của tệp hợp đồng ở bước 31 có nội dung (nhập không tính tiền).
http POST "$GATEWAY/api/leasing/v1/properties/$PROPERTY2_ID/fees" "$ADMIN_TOKEN" \
    "{\"name\":\"Phí dịch vụ\",\"kind\":\"FIXED\",\"defaultQuantity\":1,\"rate\":{\"effectiveFrom\":\"$FEE_FROM\",\"unitPriceVnd\":$FEE_PRICE}}"
expect_status 201 "bước 29 (phí dịch vụ của cơ sở thứ hai)"
http POST "$GATEWAY/api/leasing/v1/contracts/import" "$STAFF_TOKEN" "$IMPORT_BODY"
expect_status 403 "bước 29 (nhân viên nhập hợp đồng)"
http POST "$GATEWAY/api/leasing/v1/contracts/import" "$ADMIN_TOKEN" "$IMPORT_BODY"
expect_status 201 "bước 29 (nhập hợp đồng)"
IMPORT_ID="$(json_string id)"
[ -n "$IMPORT_ID" ] || fail "bước 29: phản hồi không có id: $(body)"
[ "$(json_string status)" = ACTIVE ] && body | tr -d ' ' | grep -qF '"imported":true' || fail "bước 29: mong hợp đồng ACTIVE, imported true: $(body)"
[ "$(contract_version)" = 0 ] || fail "bước 29: mong phiên bản hợp đồng 0: $(body)"
[ "$(ob_field version)" = 0 ] && [ "$(ob_field status)" = ACTIVE ] && [ "$(ob_field depositHeldVnd)" = "$DEPOSIT_HELD" ] \
    && [ "$(ob_field openingDebtVnd)" = "$OPENING_DEBT" ] && [ "$(ob_field rentPaidThrough)" = "$PAID_THROUGH" ] \
    && [ "$(ob_field debtDescription)" = "$DEBT_NOTE" ] \
    || fail "bước 29: mong số dư mở đầu phiên bản 0, ACTIVE, cọc $DEPOSIT_HELD, nợ $OPENING_DEBT \"$DEBT_NOTE\", mốc $PAID_THROUGH: $(body)"
[ "$(json_string feesChargedThrough)" = "$PREV_PERIOD" ] || fail "bước 29: mong con trỏ phí mặc định $PREV_PERIOD (cơ sở chưa có kỳ nào): $(body)"
expect_messages 2 "bước 29 (sự kiện nhập)" leasing.contract.upserted.v1=1 leasing.opening-balance.upserted.v1=1
expect_envelope leasing.opening-balance.upserted.v1 "bước 29" "$(ev_num aggregateVersion 0)" "$(ev_str contractId "$IMPORT_ID")" \
    "$(ev_num depositHeldVnd "$DEPOSIT_HELD")" "$(ev_num openingDebtVnd "$OPENING_DEBT")" \
    "$(ev_str rentPaidThrough "$PAID_THROUGH")" "$(ev_str status ACTIVE)" "$(ev_str tenantName "$TENANT2_NAME")"
expect_envelope leasing.contract.upserted.v1 "bước 29" "$(ev_num aggregateVersion 0)" "$(ev_str status ACTIVE)"

step "30. Sửa số dư mở đầu (nợ $OPENING_DEBT -> $OPENING_DEBT2): 200, một tin phiên bản 1; gửi lại y hệt: 200, không tin nào"
edit_body() { echo "{\"depositHeldVnd\":$DEPOSIT_HELD,\"openingDebtVnd\":$OPENING_DEBT2,\"debtDescription\":\"$DEBT_NOTE\",\"rentPaidThrough\":\"$PAID_THROUGH\",\"version\":$1}"; }
http PUT "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID/opening-balance" "$ADMIN_TOKEN" "$(edit_body 0)"
expect_status 200 "bước 30 (sửa số dư mở đầu)"
[ "$(ob_field version)" = 1 ] && [ "$(ob_field openingDebtVnd)" = "$OPENING_DEBT2" ] \
    || fail "bước 30: mong số dư mở đầu phiên bản 1, nợ $OPENING_DEBT2: $(body)"
[ "$(contract_version)" = 0 ] || fail "bước 30: cọc không đổi nên hợp đồng giữ phiên bản 0: $(body)"
# Cọc không đổi: không có ContractUpserted, chỉ một OpeningBalanceUpserted.
expect_messages 1 "bước 30 (sự kiện sửa)" leasing.opening-balance.upserted.v1=1
expect_envelope leasing.opening-balance.upserted.v1 "bước 30" "$(ev_num aggregateVersion 1)" \
    "$(ev_num openingDebtVnd "$OPENING_DEBT2")" "$(ev_str status ACTIVE)"
http PUT "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID/opening-balance" "$ADMIN_TOKEN" "$(edit_body 1)"
expect_status 200 "bước 30 (gửi lại y hệt)"
[ "$(ob_field version)" = 1 ] && [ "$(contract_version)" = 0 ] || fail "bước 30: gửi lại y hệt không được tăng phiên bản: $(body)"
# 8 giây (8 lượt đẩy của outbox): xem chú thích của expect_no_messages về những gì phép này không chứng minh được.
expect_no_messages "bước 30 (gửi lại y hệt không phát gì)" 8

step "31. Mẫu hợp đồng của cơ sở thứ hai: mẫu có trường lạ 422 TEMPLATE_INVALID; mẫu thử được nhận; sinh hợp đồng P.201 (DOCX đủ chữ)"
# Mẫu dùng các trường thật của danh sách (GET /v1/contract-template/fields); mỗi chỗ điền nằm trọn trong một <w:t>.
TEMPLATE_TEXT="HỢP ĐỒNG THUÊ PHÒNG (mẫu thử của smoke.sh)
Bên cho thuê: {{ten_chu_nha}}
Cơ sở: {{ten_co_so}}, {{dia_chi_co_so}}
Phòng: {{ma_phong}} ({{ten_phong}})
Bên thuê: {{ten_khach}}, điện thoại {{dien_thoai}}
Thời hạn: từ {{ngay_bat_dau}} đến {{ngay_ket_thuc}}
Giá thuê: {{tien_thue}} đồng ({{tien_thue_bang_chu}})
Tiền cọc: {{tien_coc}} đồng ({{tien_coc_bang_chu}})
Lịch đóng tiền: {{lich_dong_tien}}
Các khoản phí: {{cac_khoan_phi}}
Lập {{ngay_lap_chu}} ({{ngay_lap}})"
BAD_TEMPLATE="$TMP/mau-sai.docx"; TEMPLATE="$TMP/mau-hop-dong-thu.docx"; DOCUMENT="$TMP/hop-dong.docx"
make_docx "$BAD_TEMPLATE" "Bên thuê: {{ten_khach}}
Ghi chú: {{truong_khong_co}}"
upload_template "$BAD_TEMPLATE" "mau-sai.docx" "bước 31 (mẫu có trường lạ)"
expect_status 422 "bước 31 (báo xong mẫu có trường lạ)"
[ "$(json_string code)" = TEMPLATE_INVALID ] && [ "$(json_string reason)" = UNKNOWN_FIELD ] && grep -qF truong_khong_co "$TMP/body" \
    || fail "bước 31: mong TEMPLATE_INVALID, reason UNKNOWN_FIELD nêu truong_khong_co: $(body)"
make_docx "$TEMPLATE" "$TEMPLATE_TEXT"
TEMPLATE_NAME="Mẫu hợp đồng thử.docx"
upload_template "$TEMPLATE" "$TEMPLATE_NAME" "bước 31 (mẫu thử)"
expect_status 200 "bước 31 (báo xong mẫu thử)"
http GET "$GATEWAY/api/leasing/v1/properties/$PROPERTY2_ID/contract-template" "$ADMIN_TOKEN"
expect_status 200 "bước 31 (xem mẫu của cơ sở)"
[ "$(json_string fileId)" = "$TEMPLATE_FILE_ID" ] && [ "$(json_string fileName)" = "$TEMPLATE_NAME" ] \
    && grep -qF '"ten_khach"' "$TMP/body" && grep -qF '"tien_thue_bang_chu"' "$TMP/body" \
    || fail "bước 31: mong mẫu hiện hành $TEMPLATE_FILE_ID \"$TEMPLATE_NAME\" dùng ten_khach, tien_thue_bang_chu: $(body)"
# Sinh tệp với Accept mặc định của curl (*/*); thân là tệp DOCX, tiêu đề ghi riêng.
code="$(curl -s -D "$TMP/doc-headers" -o "$DOCUMENT" -w '%{http_code}' -X POST -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID/document")" || code="000"
[ "$code" = 200 ] || fail "bước 31 (sinh hợp đồng): mong HTTP 200, nhận $code. Thân: $(head -c 800 "$DOCUMENT" 2>/dev/null)"
tr -d '\r' < "$TMP/doc-headers" > "$TMP/doc-headers.txt"
DOC_NAME="hop-dong-P.201-$(printf '%04d%02d01' "$PREV_YEAR" "$PREV_MONTH").docx"
grep -qiE '^cache-control: *no-store' "$TMP/doc-headers.txt" || fail "bước 31: mong Cache-Control: no-store: $(cat "$TMP/doc-headers.txt")"
grep -qiF "content-type: $DOCX_TYPE" "$TMP/doc-headers.txt" || fail "bước 31: mong Content-Type $DOCX_TYPE: $(cat "$TMP/doc-headers.txt")"
grep -qiE "^content-disposition: *attachment;.*filename\\*=UTF-8''$DOC_NAME" "$TMP/doc-headers.txt" \
    || fail "bước 31: mong Content-Disposition attachment với filename*=UTF-8''$DOC_NAME: $(cat "$TMP/doc-headers.txt")"
unzip -tq "$DOCUMENT" >/dev/null 2>&1 || fail "bước 31: tệp hợp đồng sinh ra không phải zip hợp lệ (unzip -t)"
unzip -p "$DOCUMENT" word/document.xml > "$TMP/hop-dong.xml" 2>/dev/null || fail "bước 31: tệp hợp đồng không có word/document.xml"
for want in "Bên thuê: $TENANT2_NAME, điện thoại 0912345678" "Phòng: P.201 (Phòng 201)" \
    "Giá thuê: 6.000.000 đồng (Sáu triệu đồng)" "Tiền cọc: 6.000.000 đồng (Sáu triệu đồng)" \
    "Thời hạn: từ 01/$(printf '%02d' "$PREV_MONTH")/$PREV_YEAR đến không thời hạn" \
    "Lịch đóng tiền: Trả trước, hạn đóng ngày 5 hằng tháng" "Các khoản phí: Phí dịch vụ: 300.000 đồng/tháng" \
    "Bên cho thuê: $OWNER_NAME"; do
    grep -qF "$want" "$TMP/hop-dong.xml" || fail "bước 31: word/document.xml thiếu \"$want\": $(head -c 3000 "$TMP/hop-dong.xml")"
done
! grep -qF '{{' "$TMP/hop-dong.xml" || fail "bước 31: word/document.xml còn chỗ điền {{: $(head -c 3000 "$TMP/hop-dong.xml")"
if [ -n "${BMY_SMOKE_SAVE_DIR:-}" ]; then
    cp "$TEMPLATE" "$BMY_SMOKE_SAVE_DIR/mau-hop-dong-thu.docx" && cp "$DOCUMENT" "$BMY_SMOKE_SAVE_DIR/hop-dong-mau-thu.docx" \
        || fail "bước 31: không chép được mẫu thử và tệp hợp đồng vào $BMY_SMOKE_SAVE_DIR"
    echo "   (đã giữ mẫu thử và tệp hợp đồng sinh ra ở $BMY_SMOKE_SAVE_DIR)"
fi

step "32. Hủy hợp đồng nhập: 200, CANCELLED, tin số dư mở đầu CANCELLED phiên bản 2; sinh hợp đồng đã hủy 409; nhập lại P.201: 201"
http GET "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID" "$ADMIN_TOKEN"
expect_status 200 "bước 32 (đọc lại hợp đồng nhập)"
IMPORT_VERSION="$(contract_version)"
[ -n "$IMPORT_VERSION" ] || fail "bước 32: không đọc được phiên bản hợp đồng (trường version mức ngoài cùng): $(body)"
http POST "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID/import/cancel" "$ADMIN_TOKEN" "{\"version\":$IMPORT_VERSION}"
expect_status 200 "bước 32 (hủy hợp đồng nhập)"
[ "$(json_string status)" = CANCELLED ] && [ "$(ob_field status)" = CANCELLED ] && [ "$(ob_field version)" = 2 ] \
    || fail "bước 32: mong hợp đồng CANCELLED, số dư mở đầu CANCELLED phiên bản 2: $(body)"
expect_messages 2 "bước 32 (sự kiện hủy)" leasing.contract.upserted.v1=1 leasing.opening-balance.upserted.v1=1
expect_envelope leasing.opening-balance.upserted.v1 "bước 32" "$(ev_num aggregateVersion 2)" "$(ev_str status CANCELLED)"
expect_envelope leasing.contract.upserted.v1 "bước 32" "$(ev_num aggregateVersion $((IMPORT_VERSION + 1)))" "$(ev_str status CANCELLED)"
http POST "$GATEWAY/api/leasing/v1/contracts/$IMPORT_ID/document" "$ADMIN_TOKEN"
expect_status 409 "bước 32 (sinh hợp đồng đã hủy)"
[ "$(json_string code)" = CONTRACT_CANCELLED ] || fail "bước 32: mong code CONTRACT_CANCELLED: $(body)"
http POST "$GATEWAY/api/leasing/v1/contracts/import" "$ADMIN_TOKEN" "$IMPORT_BODY"
expect_status 201 "bước 32 (nhập lại cùng phòng)"
REIMPORT_ID="$(json_string id)"
[ -n "$REIMPORT_ID" ] && [ "$REIMPORT_ID" != "$IMPORT_ID" ] && [ "$(ob_field version)" = 0 ] \
    || fail "bước 32: mong hợp đồng nhập mới, số dư phiên bản 0: $(body)"
expect_messages 2 "bước 32 (sự kiện nhập lại)" leasing.contract.upserted.v1=1 leasing.opening-balance.upserted.v1=1

# Mọi bước so ngày với TODAY chốt lúc đầu; qua nửa đêm giữa chừng thì kết quả không chắc: chạy lại.
[ "$(vn_today)" = "$TODAY" ] || fail "lần chạy bắt đầu ngày $TODAY nhưng kết thúc ngày $(vn_today) (giờ Việt Nam): chạy lại smoke.sh"

echo "OK"
