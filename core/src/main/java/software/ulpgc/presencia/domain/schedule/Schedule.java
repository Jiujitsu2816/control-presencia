package software.ulpgc.presencia.domain.schedule;

import software.ulpgc.presencia.domain.Require;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;

/**
 * Horario. Cada tipo implementa de forma explicita sus reglas en su propia clase, en lugar
 * de repartir condicionales por la aplicacion. Para anadir un tipo nuevo basta con una
 * nueva implementacion y un caso mas en {@link #create}.
 *
 * <p><b>Patron Factory Method</b>: {@link #create} encapsula la creacion. El cliente describe
 * el horario con una {@link Definition} y recibe un {@code Schedule}, sin conocer que clase
 * concreta se ha instanciado ni repetir sus validaciones.
 */
public sealed interface Schedule
        permits ContinuousSchedule, SplitSchedule, RotatingShiftSchedule, OnCallSchedule {

    String id();

    String name();

    ScheduleKind kind();

    /** Margen de cortesia para retrasos, salidas anticipadas y salidas pendientes. */
    Duration tolerance();

    /** Periodos de trabajo que comienzan en la fecha indicada. */
    List<WorkPeriod> periodsStartingOn(LocalDate date);

    /**
     * Si es true, un festivo del calendario anula los periodos de ese dia. Las oficinas y
     * tiendas cierran en festivo; los turnos y guardias mantienen la cobertura continua.
     */
    boolean exemptOnHolidays();

    /** Descripcion breve para listados. */
    String summary();

    /**
     * Datos de un horario con tipos propios de Java (sin JSON ni HTTP). Solo se usan los campos
     * del tipo indicado en {@code kind}; el resto puede ser null.
     */
    record Definition(ScheduleKind kind, String name, Duration tolerance,
                      Set<DayOfWeek> workDays, List<TimeSlot> slots,
                      LocalDate cycleStart, List<CycleDay> cycle,
                      LocalTime start, Duration duration, OnCallMode mode, SortedSet<LocalDate> dates) { }

    /**
     * Factory Method: crea el horario concreto que corresponde al tipo de la definicion. Cada
     * constructor valida las reglas de su tipo, por lo que nunca se devuelve un horario invalido.
     */
    static Schedule create(String id, Definition d) {
        Require.present(d.kind(), "kind");
        return switch (d.kind()) {
            case CONTINUOUS -> {
                Require.present(d.slots(), "slots");
                Require.that(d.slots().size() == 1, "Un horario corrido tiene exactamente un tramo");
                yield new ContinuousSchedule(id, d.name(), d.tolerance(), d.workDays(), d.slots().getFirst());
            }
            case SPLIT -> new SplitSchedule(id, d.name(), d.tolerance(), d.workDays(), d.slots());
            case ROTATING_SHIFT -> new RotatingShiftSchedule(id, d.name(), d.tolerance(), d.cycleStart(), d.cycle());
            case ON_CALL -> new OnCallSchedule(id, d.name(), d.tolerance(), d.start(), d.duration(), d.mode(), d.dates());
        };
    }

    static Duration validTolerance(Duration tolerance) {
        Require.present(tolerance, "toleranceMinutes");
        Require.that(!tolerance.isNegative() && tolerance.toMinutes() <= 120,
                "La tolerancia debe estar entre 0 y 120 minutos");
        return tolerance;
    }
}
