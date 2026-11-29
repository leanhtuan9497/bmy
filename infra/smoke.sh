#!/usr/bin/env bash
# Kiểm tra từ đầu đến cuối trên cụm Docker Compose đang chạy:
#   Keycloak -> gateway (8080) -> property-service -> bảng chờ gửi -> RabbitMQ -> leasing-service (bản sao);
#   rồi khách thuê, ảnh giấy tờ (MinIO), hợp đồng nháp, hóa đơn đầu, kích hoạt, và property-service chặn ngừng dùng
#   phòng đang có hợp đồng (bước 14 đến 18).
# Chạy: bash infra/smoke.sh   (từ thư mục gốc kho mã hay bất kỳ đâu; cần bash và curl, không cần jq).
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

fail() { echo "SAI: $*" >&2; exit 1; }
step() { echo "== $*"; }

command -v curl >/dev/null 2>&1 || fail "cần curl"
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
FILE_ID="$(json_string fileId)"; UPLOAD_URL="$(json_string url)"
[ -n "$FILE_ID" ] && [ -n "$UPLOAD_URL" ] || fail "bước 15: thiếu fileId hay url: $(body)"
# Mọi tiêu đề trả về trừ content-length (curl tự đặt theo thân gửi đi).
{ grep -o '"headers" *: *{[^}]*}' "$TMP/body" || true; } | sed 's/^"headers" *: *{//; s/}$//; s/","/"\n"/g' > "$TMP/hdr-lines"
UPLOAD_HEADERS=()
while IFS= read -r line; do
    [ -n "$line" ] || continue
    hname="$(printf '%s' "$line" | sed 's/^"\([^"]*\)" *: *".*/\1/')"
    hvalue="$(printf '%s' "$line" | sed 's/^"[^"]*" *: *"\(.*\)"$/\1/')"
    [ "$(printf '%s' "$hname" | tr 'A-Z' 'a-z')" = content-length ] || UPLOAD_HEADERS+=(-H "$hname: $hvalue")
done < "$TMP/hdr-lines"
[ "${#UPLOAD_HEADERS[@]}" -gt 0 ] || fail "bước 15: phản hồi không có tiêu đề để gửi kèm: $(body)"
code="$(curl -s -o "$TMP/put-body" -w '%{http_code}' -X PUT "${UPLOAD_HEADERS[@]}" --data-binary "@$PHOTO" "$UPLOAD_URL")" || code="000"
[ "$code" = 200 ] || fail "bước 15: PUT lên kho tệp mong HTTP 200, nhận $code. Thân: $(head -c 500 "$TMP/put-body" 2>/dev/null)"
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

echo "OK"
