# ---------- build stage ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# 의존성 레이어 캐시: 빌드 스크립트가 바뀌지 않으면 재사용
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew resolveDependencies --no-daemon

# 의존성은 위 레이어에 모두 받아두었으므로 오프라인으로 빌드
# (소스만 바뀐 경우 Maven Central 에 요청하지 않음 → 429 Too Many Requests 방지)
COPY src src
RUN ./gradlew bootJar -x test --offline --no-daemon

# ---------- runtime stage ----------
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app app
COPY --from=build /workspace/build/libs/*.jar app.jar
USER app

# 설정 파일은 이미지에 포함하지 않고, 실행 시 /app/config 에 마운트한다.
# (Spring Boot는 file:./config/ 를 기본 설정 경로로 읽는다)
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
