# Eclipse Temurin 25 JRE plus the tested shadow JAR.
# Gradle does not run in this image. A GraalVM native binary can replace the
# process later by occupying /opt/erechnung/erechnung; see entrypoint.sh.
FROM docker.io/library/eclipse-temurin:25-jre

ARG VERSION=dev
ARG REVISION=unknown

LABEL org.opencontainers.image.title="E-Rechnung" \
      org.opencontainers.image.source="https://github.com/rbe/erechnung" \
      org.opencontainers.image.description="ZUGFeRD and Factur-X invoices" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${REVISION}"

RUN apt-get update -qq > /dev/null \
    && apt-get install -y -qq --no-install-recommends fontconfig fonts-dejavu-core > /dev/null \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /opt/erechnung /data

COPY erechnung.jar /opt/erechnung/erechnung.jar
COPY entrypoint.sh /opt/erechnung/entrypoint.sh
RUN chmod 755 /opt/erechnung/entrypoint.sh

WORKDIR /data
ENTRYPOINT ["/opt/erechnung/entrypoint.sh"]
CMD ["--help"]
