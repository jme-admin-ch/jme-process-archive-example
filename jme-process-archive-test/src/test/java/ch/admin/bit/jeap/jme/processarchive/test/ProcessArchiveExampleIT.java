package ch.admin.bit.jeap.jme.processarchive.test;

import ch.admin.bit.jeap.jme.test.BootServiceSpringIntegrationTestBase;
import io.restassured.RestAssured;
import io.restassured.common.mapper.TypeRef;
import io.restassured.config.EncoderConfig;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

/**
 * Starts the real, packaged jme-process-archive-auth-scs, jme-process-archive-resource-service,
 * jme-process-archive-service (the PAS instance) and jme-process-archive-inspection-service against the
 * docker-compose infrastructure (real Kafka, PostgreSQL, RustFS S3 and Vault), issues a decree through the
 * resource service's REST API, and verifies that the process archive service archived it by reading it back
 * through the inspection service. Also verifies the archive types reported by the PAS to its artifact archived
 * listeners at startup.
 */
class ProcessArchiveExampleIT extends BootServiceSpringIntegrationTestBase {

    private static final String AUTH_BASE_URL = "http://localhost:8081/jme-process-archive-auth-scs";
    private static final String RESOURCE_BASE_URL = "http://localhost:8082/jme-process-archive-resource-service";
    private static final String PAS_BASE_URL = "http://localhost:8080/process-archive";
    private static final String INSPECTION_BASE_URL = "http://localhost:8083/jme-process-archive-inspection-service";
    private static final String AUTH_TOKEN_URL = AUTH_BASE_URL + "/oauth2/token";

    private static final String ARCHIVE_BUCKET = "bit-jme-processarchive-lockable-obs-local";

    @BeforeAll
    static void startServices() throws Exception {
        startService("jme-process-archive-auth-scs", AUTH_BASE_URL);
        startService("jme-process-archive-resource-service", RESOURCE_BASE_URL);
        startService("jme-process-archive-service", PAS_BASE_URL);
        startService("jme-process-archive-inspection-service", INSPECTION_BASE_URL);

        // The health checks above only confirm the HTTP servers and databases are up - not that the PAS's Kafka
        // consumer group has finished its initial rebalance. Since it uses the default auto.offset.reset=latest
        // on a fresh consumer group, a decree issued before the rebalance completes would be silently skipped.
        KafkaConsumerGroupAwaiter.waitForAssignment("jme-process-archive-service", "jme-process-archive-decreecreated");
    }

    @Test
    void decreeIssuedByResourceServiceIsArchivedAndReadableViaInspectionService() {
        String title = "it-test-decree-" + UUID.randomUUID();

        Map<String, Object> decree = given()
                .baseUri(RESOURCE_BASE_URL)
                .contentType("application/json")
                .body(Map.of("title", title, "someDecreeData", "example data"))
                .when()
                .post("/api/decrees")
                .then()
                .statusCode(200)
                .extract().jsonPath().getMap("$");

        assertThat(decree).containsKeys("decreeId", "decreeDocumentId");
        String decreeId = (String) decree.get("decreeId");

        await().untilAsserted(() -> {
            List<Map<String, String>> objects = listArchivedObjects();
            assertThat(objects)
                    .anySatisfy(object -> assertThat(object.get("reference-id")).isEqualTo(decreeId));
        });
    }

    /**
     * The PAS reports all archive types known to the instance to the artifact archived listeners at startup, before
     * any message is consumed: the Avro archive types of the archive type providers (Decree v1-v3, DecreeDocument,
     * DecreeSummary, Diagram) and the archive types of the configuration (JsonExample). The ExampleArtifactArchivedListener
     * exposes them.
     */
    @Test
    void declaredArchivedArtifactTypes() {
        // ArchivedArtifactType is a value class without JSON creator, compare the attributes of the returned JSON objects
        List<Map<String, Object>> declaredTypes = given()
                .baseUri(PAS_BASE_URL)
                .auth().oauth2(retrieveAccessToken())
                .when()
                .get("/api/example-archived-artifact-types")
                .then()
                .statusCode(200)
                .extract().as(new TypeRef<>() {});

        assertThat(declaredTypes)
                .extracting(type -> type.get("system"), type -> type.get("name"), type -> type.get("version"),
                        type -> type.get("referenceIdType"))
                .containsExactlyInAnyOrder(
                        tuple("JME", "Decree", 1, "ch.admin.bit.jeap.audit.type.JmeDecreeArtifact"),
                        tuple("JME", "Decree", 2, "ch.admin.bit.jeap.audit.type.JmeDecreeArtifact"),
                        tuple("JME", "Decree", 3, "ch.admin.bit.jeap.audit.type.JmeDecreeArtifact"),
                        tuple("JME", "DecreeDocument", 1, "ch.admin.bit.jeap.audit.type.JmeDecreeDocumentArtifact"),
                        tuple("JME", "DecreeSummary", 1, "ch.admin.bit.jeap.audit.type.JmeDecreeSummaryArtifact"),
                        tuple("JME", "Diagram", 1, "ch.admin.bit.jeap.audit.type.JmeDiagramArtifact"),
                        tuple("JME", "JsonExample", 1, "ch.admin.bit.jeap.jme.JsonExampleReferenceId"));
    }

    @Test
    void declaredArchivedArtifactTypes_withoutToken_isRejected() {
        given()
                .baseUri(PAS_BASE_URL)
                .when()
                .get("/api/example-archived-artifact-types")
                .then()
                .statusCode(401);
    }

    private String retrieveAccessToken() {
        // The client is granted the role "jme_@archivedartifacttype_#read" in jme-process-archive-auth-scs
        return RestAssured.given()
                .config(RestAssured.config().encoderConfig(
                        EncoderConfig.encoderConfig().encodeContentTypeAs("x-www-form-urlencoded", ContentType.URLENC)))
                .contentType("application/x-www-form-urlencoded; charset=UTF-8")
                .formParam("grant_type", "client_credentials")
                .formParam("client_id", "jme-process-archive-it-client")
                .formParam("client_secret", "secret")
                .post(AUTH_TOKEN_URL)
                .jsonPath().get("access_token");
    }

    private List<Map<String, String>> listArchivedObjects() {
        return given()
                .baseUri(INSPECTION_BASE_URL)
                .when()
                .get("/api/archived-data/{bucket}/list", ARCHIVE_BUCKET)
                .then()
                .statusCode(200)
                .extract().as(new TypeRef<>() {});
    }
}
