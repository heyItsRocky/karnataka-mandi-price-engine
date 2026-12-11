# syntax=docker/dockerfile:1

# ---- build the Java classes -------------------------------------------------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY src ./src
COPY lib ./lib
RUN mkdir -p out \
    && find src -name '*.java' -print > out/sources.txt \
    && javac -encoding UTF-8 -Xlint:all -d out @out/sources.txt

# ---- fetch the 69 MB SQLite dataset from a public GitHub Release ------------
FROM curlimages/curl:latest AS database
ARG DB_URL=https://github.com/heyItsRocky/karnataka-mandi-price-engine/releases/download/data-v1/karnataka.db
ARG DB_SHA256=511757fdaeab64eb4485ebc21c9750ead4bd240602fdcb4ac597977ba3c0dd21
# The curl image runs as an unprivileged user, so download into /tmp.
RUN curl -fsSL --retry 3 "$DB_URL" -o /tmp/karnataka.db \
    && echo "$DB_SHA256  /tmp/karnataka.db" | sha256sum -c -

# ---- runtime ----------------------------------------------------------------
FROM eclipse-temurin:25-jre
WORKDIR /app
ENV LANG=C.UTF-8
ENV JAVA_TOOL_OPTIONS="-Xmx300m -XX:MaxMetaspaceSize=96m"

COPY --from=build /app/out ./out
COPY --from=build /app/lib ./lib
COPY web ./web
COPY --from=database /tmp/karnataka.db ./agmarknet/karnataka.db

EXPOSE 8080
# Platforms set $PORT; WebMain falls back to 8080 when it is absent.
CMD ["java", "--enable-native-access=ALL-UNNAMED", "-cp", "out:lib/*", "cropprice.WebMain", "--mandi-db", "agmarknet/karnataka.db", "--web", "web"]
