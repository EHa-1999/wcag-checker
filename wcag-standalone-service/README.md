# WCAG Standalone Service

Zelfstandige REST API + web dashboard voor WCAG 2.1 AA documentcontrole.
Dezelfde 18 checks als de NiFi-processor, maar als onafhankelijke Spring Boot
applicatie — geen Apache NiFi vereist.

## Snel starten

```bash
# Met Docker
docker compose up -d
# Open http://localhost:8080

# Of met Maven
mvn package -DskipTests
java -jar target/wcag-standalone-service-4.0.0-SNAPSHOT.jar
```

## Endpoints

| Endpoint | Methode | Beschrijving |
|---|---|---|
| `/` | GET | Web dashboard (drag-and-drop upload) |
| `/api/check` | POST | JSON-rapport (multipart/form-data) |
| `/api/check/annotate` | POST | Geannoteerd .docx (multipart/form-data) |
| `/api/health` | GET | Service status |
| `/api/docs` | GET | OpenAPI/Swagger documentatie |

## Configuratie

Via `application.properties` of environment variabelen:

| Property | Default | Beschrijving |
|---|---|---|
| `server.port` | 8080 | HTTP port |
| `spring.servlet.multipart.max-file-size` | 50MB | Max bestandsgrootte |

## Verschil met NiFi-variant

| Aspect | NiFi Processor | Standalone Service |
|---|---|---|
| **Deployment** | Vereist Apache NiFi | Zelfstandig (JAR/Docker) |
| **API** | NiFi ListenHTTP | Spring Boot REST |
| **Routing** | NiFi FlowFile routing | Directe HTTP response |
| **Monitoring** | NiFi UI | Actuator + web dashboard |
| **Checks** | Identiek (18) | Identiek (18) |
