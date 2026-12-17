# ---- Build: package the jar and unpack it ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Dependencies first, so they stay cached while only the code changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
RUN ./mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/tvattid.jar extract --destination /app

# ---- Run: a JRE, not root ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home tvattid
COPY --from=build /app ./

# Class data sharing: start the app once during the build and keep the loaded
# classes in an archive. Real starts read it and take about half the time.
RUN java -XX:ArchiveClassesAtExit=tvattid.jsa -Dspring.context.exit=onRefresh \
         -Dspring.profiles.active=demo -jar tvattid.jar > /dev/null

USER tvattid
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"
ENTRYPOINT ["java", "-XX:SharedArchiveFile=tvattid.jsa", "-jar", "tvattid.jar"]
