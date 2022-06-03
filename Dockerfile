FROM alpine:3.15
RUN apk update && apk upgrade
RUN apk add util-linux

RUN apk add openjdk17-jre-headless

ARG LIB_DIR
ADD ${LIB_DIR} /app/lib
ARG JAR_FILE
COPY ${JAR_FILE} /app/

WORKDIR /app
ENTRYPOINT ["java", "-ea", "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED", "-cp", "/app/almson-s3.jar:/app/lib"]
