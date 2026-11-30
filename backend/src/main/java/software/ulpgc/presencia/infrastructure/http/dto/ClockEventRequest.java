package software.ulpgc.presencia.infrastructure.http.dto;

import software.ulpgc.presencia.domain.clocking.ClockEventType;

import java.time.OffsetDateTime;

/** personId y timestamp son opcionales; el origen no se envia: lo decide el servidor. */
public record ClockEventRequest(String personId, ClockEventType type, OffsetDateTime timestamp, String note) { }
