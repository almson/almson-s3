FROM amazoncorretto:17
RUN yum install -y util-linux

ARG LIB_DIR
ADD ${LIB_DIR} /app/lib
ARG JAR_FILE
COPY ${JAR_FILE} /app/

WORKDIR /app
ENTRYPOINT ["java", "-ea", "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED", "-cp", "/app/almson-s3.jar:/app/lib"]
