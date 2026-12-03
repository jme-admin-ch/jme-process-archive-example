package ch.admin.bit.jeap.jme.processarchive.service.listener;

import ch.admin.bit.jeap.processarchive.plugin.api.archivedartifact.ArchivedArtifactType;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ExampleArtifactArchivedListenerTest {

    private static final ArchivedArtifactType DECREE_V3 = ArchivedArtifactType.builder()
            .system("JME").name("Decree").version(3).referenceIdType("ch.admin.bit.jeap.audit.type.JmeDecreeArtifact")
            .build();
    private static final ArchivedArtifactType JSON_EXAMPLE = ArchivedArtifactType.builder()
            .system("JME").name("JsonExample").version(1).referenceIdType("ch.admin.bit.jeap.jme.JsonExampleReferenceId")
            .build();

    @Test
    void archivedArtifactTypesDeclared_areExposed() {
        var listener = new ExampleArtifactArchivedListener();

        listener.archivedArtifactTypesDeclared(Set.of(DECREE_V3, JSON_EXAMPLE));

        assertThat(listener.getDeclaredArchivedArtifactTypes()).containsExactlyInAnyOrder(DECREE_V3, JSON_EXAMPLE);
    }

    @Test
    void noArchivedArtifactTypesDeclared_nothingIsExposed() {
        assertThat(new ExampleArtifactArchivedListener().getDeclaredArchivedArtifactTypes()).isEmpty();
    }
}
