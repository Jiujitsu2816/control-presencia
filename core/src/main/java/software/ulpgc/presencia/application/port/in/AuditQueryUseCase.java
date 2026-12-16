package software.ulpgc.presencia.application.port.in;

import software.ulpgc.presencia.domain.audit.AuditEntry;

import java.util.List;

/** Consulta de la auditoria de modificaciones (separada de las consultas de asistencia: ISP). */
public interface AuditQueryUseCase {
    /** Ultimos cambios, del mas reciente al mas antiguo (limit entre 1 y 500). */
    List<AuditEntry> recentChanges(int limit);
}
