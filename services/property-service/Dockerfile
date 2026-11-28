# syntax=docker/dockerfile:1
# Ngữ cảnh dựng là thư mục gốc kho mã (cần pom gốc và libs/):
#   docker build -f services/property-service/Dockerfile .
# Không có bí mật nào trong ảnh; mật khẩu và địa chỉ đi vào bằng biến môi trường lúc chạy.

# --- Giai đoạn 1: dựng tệp jar (biên dịch cả mã test, không chạy test; test chạy ở CI) ---
FROM eclipse-temurin:25.0.5.1_2-jdk-alpine AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY libs/ libs/
COPY services/ services/
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B --no-transfer-progress -pl services/property-service -am package -DskipTests \
    && cp services/property-service/target/property-service-*.jar /app.jar \
    && java -Djarmode=tools -jar /app.jar extract --layers --destination /extracted

# --- Giai đoạn 2: ảnh chạy, chỉ có JRE ---
FROM eclipse-temurin:25.0.5.1_2-jre-alpine
RUN addgroup -S -g 10001 bmy && adduser -S -D -H -u 10001 -G bmy bmy
WORKDIR /app
# Thư viện ít đổi nằm ở lớp dưới, mã ứng dụng ở lớp trên cùng.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
# stdout.encoding, stderr.encoding: log tiếng Việt luôn ra UTF-8, không phụ thuộc locale của ảnh.
ENV TZ=Asia/Ho_Chi_Minh
USER 10001:10001
EXPOSE 8101
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-jar", "app.jar"]
