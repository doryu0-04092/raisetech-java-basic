# syntax=docker/dockerfile:1

# ===== ビルド段 =====
# jarを作るためだけの段。この段の中身は完成イメージに含まれない。
FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

# 依存の定義を先にコピーする。src より変更頻度が低いため、
# ここまでの層がキャッシュされ、ソースだけ直したときのビルドが速くなる。
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src src

# --no-daemon: コンテナは使い捨てなので常駐プロセスを残さない。
# bootJar は実行可能なjarを1つだけ作る（`build` と違い -plain.jar は作られない）。
# 名前にバージョンが入るため、ここで app.jar に固定して実行段から参照しやすくする。
RUN ./gradlew bootJar --no-daemon && mv build/libs/*.jar /app/app.jar

# ===== 実行段 =====
# JREのみ。JDKもGradleもソースコードも入らない。
FROM eclipse-temurin:21-jre

WORKDIR /app

# ビルド段からjarだけを持ってくる
COPY --from=build /app/app.jar app.jar

# rootで動かさない。コンテナを破られたときの影響を抑えるため。
RUN useradd --system --create-home --shell /usr/sbin/nologin appuser
USER appuser

EXPOSE 8080

# DB接続は環境変数で渡す（ADR-0038・0039）。イメージには焼き込まない。
ENTRYPOINT ["java", "-jar", "app.jar"]
