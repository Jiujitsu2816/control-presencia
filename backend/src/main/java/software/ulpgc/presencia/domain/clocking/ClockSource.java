package software.ulpgc.presencia.domain.clocking;

/**
 * Origen del fichaje, guardado para la trazabilidad (requisito 9). No lo elige el usuario: lo
 * decide el sistema segun quien registra el fichaje.
 */
public enum ClockSource {
    /** El propio empleado, desde la aplicacion web (movil, ordenador o terminal de entrada). */
    WEB,
    /** Un responsable en nombre de otra persona (p. ej. para corregir un olvido). */
    ADMIN,
    /** Carga de datos iniciales. */
    IMPORT
}
