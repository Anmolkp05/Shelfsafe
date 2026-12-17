# Builds ShelfSafe and runs it with the prod settings. It is made for a small server with 512 MB of memory.

# Step 1: build the app with the full JDK. Nothing from this step except the app itself is kept.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
# The libraries are downloaded first, so a change in the code alone does not download them again.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sh mvnw -B -ntp dependency:go-offline
COPY src/main src/main
# The tests need MySQL, so run them before pushing: .\mvnw.cmd clean test
RUN sh mvnw -B -ntp package -Dmaven.test.skip=true \
	&& java -Djarmode=tools -jar target/shelfsafe-*.jar extract --destination /app --application-filename app.jar

# Step 2: the smaller image that runs.
FROM eclipse-temurin:25-jre
WORKDIR /app
# The app files belong to root, so the running app cannot change them.
COPY --from=build /app/lib lib
COPY --from=build /app/app.jar app.jar
RUN useradd --system --uid 10001 --no-create-home --shell /usr/sbin/nologin shelfsafe
USER 10001

ENV SPRING_PROFILES_ACTIVE=prod
# Limits that stay under 512 MB together: 192 heap + 144 classes + 40 compiled code + 16 buffers + threads.
# If memory still runs out, the app stops, and the host starts it again.
ENV JAVA_TOOL_OPTIONS="-Xmx192m -Xss512k -XX:MaxMetaspaceSize=144m -XX:ReservedCodeCacheSize=40m \
-XX:MaxDirectMemorySize=16m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"

# The app listens on PORT, or on 8080 when PORT is not set.
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
