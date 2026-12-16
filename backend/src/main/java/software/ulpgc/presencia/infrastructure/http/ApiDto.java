package software.ulpgc.presencia.infrastructure.http;

import software.ulpgc.presencia.application.port.in.AttendanceQueryUseCase.PersonPresence;
import software.ulpgc.presencia.application.security.Principal;
import software.ulpgc.presencia.domain.account.Role;
import software.ulpgc.presencia.domain.account.UserAccount;
import software.ulpgc.presencia.domain.assignment.ScheduleAssignment;
import software.ulpgc.presencia.domain.assignment.TargetType;
import software.ulpgc.presencia.domain.attendance.DailyAttendance;
import software.ulpgc.presencia.domain.attendance.DayStatus;
import software.ulpgc.presencia.domain.attendance.Incident;
import software.ulpgc.presencia.domain.attendance.IncidentType;
import software.ulpgc.presencia.domain.attendance.PeriodResult;
import software.ulpgc.presencia.domain.attendance.PresenceState;
import software.ulpgc.presencia.domain.attendance.PresenceStatus;
import software.ulpgc.presencia.domain.audit.AuditEntry;
import software.ulpgc.presencia.domain.calendar.Holiday;
import software.ulpgc.presencia.domain.clocking.ClockEvent;
import software.ulpgc.presencia.domain.clocking.ClockEventType;
import software.ulpgc.presencia.domain.clocking.ClockSource;
import software.ulpgc.presencia.domain.person.Person;
import software.ulpgc.presencia.domain.workplace.Workplace;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Tipos del contrato HTTP (JSON). Son solo la forma de los datos que viajan: se traducen
 * desde y hacia el dominio aqui, para que el dominio no dependa del formato JSON. Se agrupan
 * en un unico fichero porque no tienen comportamiento propio.
 */
public final class ApiDto {
    private ApiDto() { }

    /** Cuerpo uniforme de error: codigo estable, mensaje legible y estado HTTP. */
    public record ErrorDto(String error, String message, int status) { }

    /** Los instantes se devuelven como fecha-hora con desplazamiento en la zona configurada. */
    public record Times(ZoneId zone) {
        public OffsetDateTime of(Instant instant) {
            return instant == null ? null : instant.atZone(zone).toOffsetDateTime();
        }
    }

    public record LoginRequest(String username, String password) { }

    public record LoginResponse(String token, OffsetDateTime expiresAt, UserDto user) { }

    /** Usuario con sesion iniciada. */
    public record UserDto(String username, Role role, String personId, String displayName) {
        public static UserDto from(Principal p) {
            return new UserDto(p.username(), p.role(), p.personId(), p.displayName());
        }
    }

    /** personId es obligatorio para EMPLOYEE. */
    public record AccountRequest(String username, String password, Role role, String personId) { }

    public record PasswordRequest(String password) { }

    /** Cuenta sin datos de la clave. */
    public record AccountDto(String username, Role role, String personId, OffsetDateTime createdAt) {
        public static AccountDto from(UserAccount a, Times t) {
            return new AccountDto(a.username(), a.role(), a.personId(), t.of(a.createdAt()));
        }
    }

    public record PersonDto(String id, String displayName, String team) {
        public static PersonDto from(Person person) {
            return new PersonDto(person.id(), person.displayName(), person.team());
        }
    }

    public record WorkplaceDto(String id, String name, String address) {
        public static WorkplaceDto from(Workplace w) {
            return w == null ? null : new WorkplaceDto(w.id(), w.name(), w.address());
        }
    }

    /** Se indica personId o team (exactamente uno). validTo y workplaceId son opcionales. */
    public record AssignmentRequest(String scheduleId, String personId, String team, LocalDate validFrom,
                                    LocalDate validTo, String workplaceId) { }

    public record AssignmentDto(String id, String scheduleId, TargetType targetType, String targetId,
                                LocalDate validFrom, LocalDate validTo, String workplaceId) {
        public static AssignmentDto from(ScheduleAssignment a) {
            return new AssignmentDto(a.id(), a.scheduleId(), a.targetType(), a.targetId(), a.validFrom(), a.validTo(),
                    a.workplaceId());
        }
    }

    public record HolidayDto(LocalDate date, String description) {
        public static HolidayDto from(Holiday holiday) {
            return new HolidayDto(holiday.date(), holiday.description());
        }
    }

    /** personId y timestamp son opcionales; el origen no se envia: lo decide el servidor. */
    public record ClockEventRequest(String personId, ClockEventType type, OffsetDateTime timestamp, String note) { }

    public record ClockEventDto(String id, String personId, ClockEventType type, OffsetDateTime occurredAt,
                                OffsetDateTime recordedAt, ClockSource source, String note, String workplaceId) {
        public static ClockEventDto from(ClockEvent e, Times times) {
            return new ClockEventDto(e.id(), e.personId(), e.type(), times.of(e.occurredAt()), times.of(e.recordedAt()),
                    e.source(), e.note(), e.workplaceId());
        }
    }

    /** Respuesta al fichar: el fichaje registrado y el estado de presencia resultante. */
    public record ClockEventResponse(ClockEventDto event, PresenceDto presence) { }

    public record PresenceDto(String personId, String displayName, PresenceStatus status, boolean inside,
                              OffsetDateTime since, String currentPeriod, OffsetDateTime currentPeriodStart,
                              OffsetDateTime currentPeriodEnd, DayStatus todayStatus, WorkplaceDto workplace) {
        public static PresenceDto from(PersonPresence p, String displayName, Times t) {
            PresenceState s = p.state();
            return new PresenceDto(s.personId(), displayName, s.status(), s.inside(), t.of(s.since()), s.currentPeriod(),
                    t.of(s.currentPeriodStart()), t.of(s.currentPeriodEnd()), s.todayStatus(),
                    WorkplaceDto.from(p.workplace()));
        }
    }

    public record IncidentDto(String personId, LocalDate date, IncidentType type, String periodLabel,
                              OffsetDateTime expectedAt, OffsetDateTime actualAt, long minutes, String description) {
        public static IncidentDto from(Incident i, Times t) {
            return new IncidentDto(i.personId(), i.date(), i.type(), i.periodLabel(), t.of(i.expectedAt()),
                    t.of(i.actualAt()), i.minutes(), i.description());
        }
    }

    public record DailyAttendanceDto(String personId, LocalDate date, String scheduleId, String scheduleName,
                                     String holiday, DayStatus status, long expectedMinutes, long workedMinutes,
                                     Long deviationMinutes, boolean openSession, List<PeriodDto> periods,
                                     List<IncidentDto> incidents) {

        public record PeriodDto(String label, OffsetDateTime expectedStart, OffsetDateTime expectedEnd,
                                boolean presenceRequired, OffsetDateTime firstEntry, OffsetDateTime lastExit,
                                long workedMinutes, boolean open) {
            static PeriodDto from(PeriodResult p, Times t) {
                return new PeriodDto(p.label(), t.of(p.expectedStart()), t.of(p.expectedEnd()), p.presenceRequired(),
                        t.of(p.firstEntry()), t.of(p.lastExit()), p.workedMinutes(), p.open());
            }
        }

        public static DailyAttendanceDto from(DailyAttendance d, Times t) {
            return new DailyAttendanceDto(d.personId(), d.date(), d.scheduleId(), d.scheduleName(), d.holiday(),
                    d.status(), d.expectedMinutes(), d.workedMinutes(), d.deviationMinutes(), d.openSession(),
                    d.periods().stream().map(p -> PeriodDto.from(p, t)).toList(),
                    d.incidents().stream().map(i -> IncidentDto.from(i, t)).toList());
        }
    }

    /** Informe de una persona en un periodo con totales. */
    public record ReportDto(String personId, String displayName, LocalDate from, LocalDate to, long expectedMinutes,
                            long workedMinutes, long deviationMinutes, int incidents, List<DailyAttendanceDto> days) { }

    public record AuditDto(long sequence, OffsetDateTime at, String actor, String action, String entityType,
                           String entityId, String detail) {
        public static AuditDto from(AuditEntry e, Times t) {
            return new AuditDto(e.sequence(), t.of(e.at()), e.actor(), e.action(), e.entityType(), e.entityId(),
                    e.detail());
        }
    }
}
