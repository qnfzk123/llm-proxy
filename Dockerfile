# 1단계: 빌드 (JDK 21)
FROM eclipse-temurin:21-jdk-jammy AS builder
WORKDIR /app
COPY . .
RUN sed -i 's/\r$//' ./gradlew \
    && chmod +x ./gradlew \
    && ./gradlew bootJar -x test --no-daemon \
    && cp $(ls build/libs/*.jar | grep -v plain | head -n 1) /app/app.jar

# 2단계: 실행 (경량 JRE 21)
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
ENV TZ=Asia/Seoul
ENV JAVA_OPTS="-Xmx384m -Xms128m"
COPY --from=builder /app/app.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java -Duser.timezone=Asia/Seoul $JAVA_OPTS -jar /app/app.jar"]