package software.ulpgc.presencia.application.port.out;

import java.time.Instant;
import java.util.Optional;

/** Sesiones abiertas (tokens de acceso). */
public interface SessionRepository {
    /** Sesion iniciada: token opaco aleatorio, usuario y caducidad. */
    record Session(String token, String username, Instant expiresAt) { }

    void save(Session session);

    Optional<Session> find(String token);

    void delete(String token);

    void deleteByUsername(String username);
}
