#!/usr/bin/env bash
# Kiểm tra từ đầu đến cuối trên cụm Docker Compose đang chạy:
#   Keycloak -> gateway (8080) -> property-service -> bảng chờ gửi -> RabbitMQ.
# Chạy: bash infra/smoke.sh   (từ thư mục gốc kho mã hay bất kỳ đâu; cần bash và curl, không cần jq).
# In "OK" và thoát mã 0 khi mọi bước đạt; bước nào sai thì in lý do và thoát mã khác 0.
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
cleanup() {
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
        code="$(rabbit POST "/queues/%2F/$QUEUE/get" '{"count":200,"ackmode":"ack_requeue_false","encoding":"auto","truncate":1000}')"
        [ "$code" = 200 ] || fail "đọc hàng đợi tạm $QUEUE: HTTP $code $(cat "$TMP/rabbit")"
        grep -o '"routing_key":"[^"]*"' "$TMP/rabbit" | sed 's/.*:"\(.*\)"/\1/' >> "$TMP/keys" || true
        grep -q '"routing_key"' "$TMP/rabbit" || break
    done
}
key_count() { [ -f "$TMP/keys" ] && wc -l < "$TMP/keys" | tr -d ' ' || echo 0; }

# Chờ (có hạn) đến khi đủ $1 tin, chờ thêm 3 giây (tiến trình đẩy chạy mỗi giây) để bắt tin thừa,
# rồi so số tin theo từng khóa với danh sách mong đợi "khóa=số" truyền vào sau $2 (tên của lần kiểm).
expect_messages() {
    local total="$1" label="$2"; shift 2
    : > "$TMP/keys"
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

echo "OK"
