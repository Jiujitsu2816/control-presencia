package software.ulpgc.presencia.domain;

import org.junit.jupiter.api.Test;
import software.ulpgc.presencia.domain.error.ErrorCode;
import software.ulpgc.presencia.domain.schedule.ContinuousSchedule;
import software.ulpgc.presencia.domain.schedule.CycleDay;
import software.ulpgc.presencia.domain.schedule.OnCallMode;
import software.ulpgc.presencia.domain.schedule.OnCallSchedule;
import software.ulpgc.presencia.domain.schedule.RotatingShiftSchedule;
import software.ulpgc.presencia.domain.schedule.Schedule;
import software.ulpgc.presencia.domain.schedule.ScheduleKind;
import software.ulpgc.presencia.domain.schedule.Shift;
import software.ulpgc.presencia.domain.schedule.SplitSchedule;
import software.ulpgc.presencia.domain.schedule.TimeSlot;
import software.ulpgc.presencia.domain.schedule.WorkPeriod;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;
import static software.ulpgc.presencia.domain.Fixtures.*;
import static software.ulpgc.presencia.support.Errors.assertError;

class ScheduleTypesTest {

    @Test
    void continuousScheduleHasOneSlotOnWorkDaysOnly() {
        List<WorkPeriod> monday = office().periodsStartingOn(MONDAY);
        assertEquals(1, monday.size());
        assertEquals(Duration.ofHours(7), monday.getFirst().duration());
        assertTrue(office().periodsStartingOn(MONDAY.plusDays(5)).isEmpty(), "sabado sin jornada");
        assertTrue(office().exemptOnHolidays());
    }

    @Test
    void splitScheduleHasTwoSlotsAndRequiresABreak() {
        assertEquals(2, restaurant().periodsStartingOn(MONDAY.plusDays(1)).size());
        assertTrue(restaurant().periodsStartingOn(MONDAY).isEmpty(), "el lunes cierra");
        assertError(ErrorCode.INVALID_DATA, () -> new SplitSchedule("x", "x", Duration.ZERO, WEEKDAYS,
                List.of(new TimeSlot(LocalTime.of(9, 0), LocalTime.of(14, 0)),
                        new TimeSlot(LocalTime.of(14, 0), LocalTime.of(18, 0)))));
        assertError(ErrorCode.INVALID_DATA, () -> new SplitSchedule("x", "x", Duration.ZERO, WEEKDAYS,
                List.of(new TimeSlot(LocalTime.of(9, 0), LocalTime.of(14, 0)))));
    }

    @Test
    void slotMustEndAfterItStarts() {
        assertError(ErrorCode.INVALID_DATA, () -> new TimeSlot(LocalTime.of(15, 0), LocalTime.of(8, 0)));
    }

    @Test
    void rotatingShiftsRepeatTheCycleAlsoBeforeItsStart() {
        RotatingShiftSchedule shifts = hospitalShifts();
        assertEquals("Manana", shifts.periodsStartingOn(MONDAY).getFirst().label());
        assertEquals("Noche", shifts.periodsStartingOn(MONDAY.plusDays(2)).getFirst().label());
        assertTrue(shifts.periodsStartingOn(MONDAY.plusDays(3)).isEmpty());
        assertEquals("Manana", shifts.periodsStartingOn(MONDAY.plusDays(5)).getFirst().label());
        assertTrue(shifts.periodsStartingOn(MONDAY.minusDays(1)).isEmpty(), "el dia anterior es descanso");
        assertEquals("Noche", shifts.periodsStartingOn(MONDAY.minusDays(3)).getFirst().label());
        assertFalse(shifts.exemptOnHolidays(), "los turnos mantienen la cobertura en festivos");
    }

    @Test
    void rotatingShiftsCannotOverlapTheNextDay() {
        var night = new CycleDay.Work(new Shift("Noche", LocalTime.of(23, 0), Duration.ofHours(9)));
        var morning = new CycleDay.Work(new Shift("Manana", LocalTime.of(7, 0), Duration.ofHours(8)));
        assertError(ErrorCode.INVALID_DATA, () -> new RotatingShiftSchedule("x", "x", Duration.ZERO,
                MONDAY, List.of(night, morning)));
    }

    @Test
    void onCallOnlyOnItsDatesAndLocalizedDoesNotRequirePresence() {
        var physical = onCall(OnCallMode.PHYSICAL, MONDAY);
        assertTrue(physical.periodsStartingOn(MONDAY).getFirst().presenceRequired());
        assertTrue(physical.periodsStartingOn(MONDAY.plusDays(1)).isEmpty());
        assertFalse(onCall(OnCallMode.LOCALIZED, MONDAY).periodsStartingOn(MONDAY).getFirst().presenceRequired());
    }

    @Test
    void toleranceIsBounded() {
        assertError(ErrorCode.INVALID_DATA, () -> new SplitSchedule("x", "x", Duration.ofMinutes(-1),
                WEEKDAYS, restaurant().slots()));
    }

    // ---- Factory Method: Schedule.create -------------------------------------------------

    private static Schedule.Definition definition(ScheduleKind kind) {
        return new Schedule.Definition(kind, "Prueba", Duration.ofMinutes(10), WEEKDAYS,
                List.of(new TimeSlot(LocalTime.of(8, 0), LocalTime.of(15, 0))),
                MONDAY, List.of(new CycleDay.Work(new Shift("Manana", LocalTime.of(7, 0), Duration.ofHours(8)))),
                LocalTime.of(8, 0), Duration.ofHours(24), OnCallMode.PHYSICAL, new TreeSet<>(List.of(MONDAY)));
    }

    @Test
    void createReturnsTheConcreteTypeOfEachKindBehindTheInterface() {
        assertInstanceOf(ContinuousSchedule.class, Schedule.create("a", definition(ScheduleKind.CONTINUOUS)));
        assertInstanceOf(RotatingShiftSchedule.class, Schedule.create("b", definition(ScheduleKind.ROTATING_SHIFT)));
        assertInstanceOf(OnCallSchedule.class, Schedule.create("c", definition(ScheduleKind.ON_CALL)));
        Schedule split = Schedule.create("d", new Schedule.Definition(ScheduleKind.SPLIT, "Partido", Duration.ZERO,
                WEEKDAYS, restaurant().slots(), null, null, null, null, null, null));
        assertInstanceOf(SplitSchedule.class, split);
        assertEquals(ScheduleKind.SPLIT, split.kind());
        assertEquals("d", split.id());
    }

    @Test
    void createValidatesBeforeReturningAnything() {
        assertError(ErrorCode.INVALID_DATA, () -> Schedule.create("x",
                new Schedule.Definition(null, "x", Duration.ZERO, null, null, null, null, null, null, null, null)));
        var twoSlots = new Schedule.Definition(ScheduleKind.CONTINUOUS, "x", Duration.ZERO, WEEKDAYS,
                restaurant().slots(), null, null, null, null, null, null);
        assertError(ErrorCode.INVALID_DATA, () -> Schedule.create("x", twoSlots), "corrido = un unico tramo");
        var incomplete = new Schedule.Definition(ScheduleKind.ON_CALL, "x", Duration.ZERO, null, null, null, null,
                LocalTime.of(8, 0), null, OnCallMode.PHYSICAL, new TreeSet<>(List.of(MONDAY)));
        assertError(ErrorCode.INVALID_DATA, () -> Schedule.create("x", incomplete), "falta la duracion");
    }
}
