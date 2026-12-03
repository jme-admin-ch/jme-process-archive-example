package ch.admin.bit.jeap.jme.processarchive.service.listener;

import ch.admin.bit.jeap.processarchive.plugin.api.archivedartifact.ArchivedArtifact;
import ch.admin.bit.jeap.processarchive.plugin.api.archivedartifact.ArchivedArtifactType;
import ch.admin.bit.jeap.processarchive.plugin.api.archivedartifact.ArtifactArchivedListener;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Example {@link ArtifactArchivedListener}: logs the archived artifacts, and the archive types reported by the PAS at
 * startup ({@link #archivedArtifactTypesDeclared(Set)}), which it exposes at
 * {@code GET /process-archive/api/example-archived-artifact-types}. A real listener would use the startup callback to
 * validate the archive types, e.g. their reference ID types against an external registry, and abort the startup by
 * throwing an exception.
 * <p>
 * Registered via the module's {@code AutoConfiguration.imports}, as the component scan of the PAS application doesn't
 * cover this module's packages.
 */
@RestController
@RequestMapping("/api/example-archived-artifact-types")
@Slf4j
public class ExampleArtifactArchivedListener implements ArtifactArchivedListener {

    private final Set<ArchivedArtifactType> declaredArchivedArtifactTypes = ConcurrentHashMap.newKeySet();

    @Override
    public void onArtifactArchived(ArchivedArtifact archivedArtifact) {
        log.info("Artifact archived: {} {} v{} with reference ID type {}",
                archivedArtifact.getArchiveData().getSystem(), archivedArtifact.getArchiveData().getSchema(),
                archivedArtifact.getArchiveData().getSchemaVersion(), archivedArtifact.getReferenceIdType());
    }

    @Override
    public void archivedArtifactTypesDeclared(Set<ArchivedArtifactType> archivedArtifactTypes) {
        archivedArtifactTypes.forEach(archivedArtifactType -> {
            declaredArchivedArtifactTypes.add(archivedArtifactType);
            log.info("Declared archived artifact type: {}", archivedArtifactType);
        });
    }

    @GetMapping
    @PreAuthorize("hasRole('archivedartifacttype', 'read')")
    public Set<ArchivedArtifactType> getDeclaredArchivedArtifactTypes() {
        return declaredArchivedArtifactTypes;
    }
}
