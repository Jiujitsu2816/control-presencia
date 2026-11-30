package software.ulpgc.presencia.application.service;

import software.ulpgc.presencia.application.port.in.AttendanceQueryUseCase;
import software.ulpgc.presencia.application.port.in.AuditQueryUseCase;
import software.ulpgc.presencia.application.port.out.AssignmentRepository;
import software.ulpgc.presencia.application.port.out.AuditTrail;
import software.ulpgc.presencia.application.port.out.ClockEventRepository;
import software.ulpgc.presencia.application.port.out.HolidayRepository;
import software.ulpgc.presencia.application.port.out.PersonRepository;
import software.ulpgc.presencia.application.port.out.ScheduleRepository;
import software.ulpgc.presencia.application.port.out.WorkplaceRepository;
import software.ulpgc.presencia.domain.Require;
import software.ulpgc.presencia.domain.assignment.ScheduleAssignment;
import software.ulpgc.presencia.domain.assignment.ScheduleAssignments;
import software.ulpgc.presencia.domain.attendance.AttendanceEvaluator;
import software.ulpgc.presencia.domain.attendance.DailyAttendance;
import software.ulpgc.presencia.domain.attendance.Incident;
import software.ulpgc.presencia.domain.attendance.IncidentType;
import software.ulpgc.presencia.domain.attendance.PresenceState;
import software.ulpgc.presencia.domain.audit.AuditEntry;
import software.ulpgc.presencia.domain.calendar.HolidayCalendar;
import software.ulpgc.presencia.domain.clocking.ClockEvent;
import software.ulpgc.presencia.domain.error.DomainException;
import software.ulpgc.presencia.domain.error.ErrorCode;
import software.ulpgc.presencia.domain.person.Person;
import software.ulpgc.presencia.domain.schedule.Schedule;
import software.ulpgc.presencia.domain.workplace.Workplace;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Servicio de consultas (solo lectura): presencia, informes, incidencias y auditoria. Expone
 * cada grupo con su propia interfaz (ISP) y delega las reglas de computo en {@link AttendanceEvaluator}.
 */
public final class AttendanceQueryService implements AttendanceQueryUseCase, AuditQueryUseCase {
    private final PersonRepository people;
    private final ScheduleRepository schedules;
    private final AssignmentRepository assignments;
    private final HolidayRepository holidays;
    private final ClockEventRepository events;
    private final WorkplaceRepository workplaces;
    private final AuditTrail audit;
    private final AttendanceEvaluator evaluator;
    private final Clock clock;
    private final ZoneId zone;

    public AttendanceQueryService(PersonRepository people, ScheduleRepository schedules,
                                  AssignmentRepository assignments, HolidayRepository holidays,
                                  ClockEventRepository events, WorkplaceRepository workplaces, AuditTrail audit,
                                  Clock clock, ZoneId zone) {
        this.people = people;
        this.schedules = schedules;
        this.assignments = assignments;
        this.holidays = holidays;
        this.events = events;
        this.workplaces = workplaces;
        this.audit = audit;
        this.evaluator = new AttendanceEvaluator(zone);
        this.clock = clock;
        this.zone = zone;
    }

    @Override
    public List<PersonPresence> currentPresence() {
        return people.findAll().stream().sorted(Comparator.comparing(Person::id)).map(this::presence).toList();
    }

    @Override
    public PersonPresence presenceOf(String personId) {
        return presence(person(personId));
    }

    @Override
    public List<ClockEvent> clockEvents(String personId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        String id = personId == null || personId.isBlank() ? null : person(personId).id();
        return events.find(id, startOf(from), startOf(to.plusDays(1)));
    }

    @Override
    public List<DailyAttendance> dailyReport(String personId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        return evaluator.evaluate(input(person(personId), from, to), from, to, clock.instant());
    }

    @Override
    public List<Incident> incidents(String personId, LocalDate from, LocalDate to, IncidentType type) {
        validateRange(from, to);
        List<Person> selected = personId == null || personId.isBlank() ? people.findAll() : List.of(person(personId));
        Instant now = clock.instant();
        return selected.stream()
                .flatMap(p -> evaluator.incidents(input(p, from, to), from, to, now).stream())
                .filter(i -> type == null || i.type() == type)
                .sorted(Comparator.comparing(Incident::date).thenComparing(Incident::personId))
                .toList();
    }

    @Override
    public List<AuditEntry> recentChanges(int limit) {
        Require.that(limit > 0 && limit <= 500, "El limite debe estar entre 1 y 500");
        return audit.recent(limit);
    }

    // ---- Datos para el evaluador ---------------------------------------------------------

    private PersonPresence presence(Person person) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        PresenceState state = evaluator.presence(input(person, today.minusDays(1), today.plusDays(1)), now);
        Workplace workplace = assignmentsOf(person).on(today)
                .map(ScheduleAssignment::workplaceId)
                .flatMap(workplaces::findById)
                .orElse(null);
        return new PersonPresence(state, workplace);
    }

    private AttendanceEvaluator.Input input(Person person, LocalDate from, LocalDate to) {
        ScheduleAssignments resolved = assignmentsOf(person);
        Map<String, Schedule> byId = schedules.findAll().stream()
                .collect(Collectors.toMap(Schedule::id, Function.identity()));
        return new AttendanceEvaluator.Input(person.id(),
                date -> resolved.on(date).map(a -> byId.get(a.scheduleId())),
                new HolidayCalendar(holidays.findAll()),
                events.find(person.id(), startOf(AttendanceEvaluator.eventsFrom(from)),
                        startOf(AttendanceEvaluator.eventsToExclusive(to))));
    }

    private ScheduleAssignments assignmentsOf(Person person) {
        return new ScheduleAssignments(person, assignments.findAll());
    }

    private Person person(String personId) {
        Require.text(personId, "personId", 32);
        return people.findById(personId.strip()).orElseThrow(() -> new DomainException(ErrorCode.PERSON_NOT_FOUND,
                "No existe ninguna persona con id '" + personId + "'"));
    }

    private Instant startOf(LocalDate date) {
        return date.atStartOfDay(zone).toInstant();
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        Require.present(from, "from");
        Require.present(to, "to");
        Require.that(!to.isBefore(from), "La fecha 'to' (" + to + ") es anterior a 'from' (" + from + ")");
        Require.that(ChronoUnit.DAYS.between(from, to) < MAX_RANGE_DAYS,
                "El periodo consultado no puede superar " + MAX_RANGE_DAYS + " dias");
    }
}
