package es.uclm.esi.iso2.parking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Unit tests for {@link ParkingTicket} and its validation exceptions.
 */
@DisplayName("ParkingTicket")
class ParkingTicketTest {

    private static final LocalDateTime ENTRY = LocalDateTime.of(2026, 12, 10, 10, 0, 0);

    @Nested
    @DisplayName("Constructor Validation")
    class ConstructorValidation {

        @Test
        @DisplayName("throws NullArgumentException when entryTime is null")
        void nullEntryTimeThrowsException() {
            NullArgumentException ex = assertThrows(NullArgumentException.class,
                    () -> new ParkingTicket(null, ENTRY.plusMinutes(30)));
            assertEquals("entryTime must not be null", ex.getMessage());
            assertInstanceOf(IllegalArgumentException.class, ex);
        }

        @Test
        @DisplayName("throws NullArgumentException when exitTime is null")
        void nullExitTimeThrowsException() {
            NullArgumentException ex = assertThrows(NullArgumentException.class,
                    () -> new ParkingTicket(ENTRY, null));
            assertEquals("exitTime must not be null", ex.getMessage());
            assertInstanceOf(IllegalArgumentException.class, ex);
        }

        @Test
        @DisplayName("reports entryTime first when both timestamps are null")
        void bothNullReportsEntryTimeFirst() {
            NullArgumentException ex = assertThrows(NullArgumentException.class,
                    () -> new ParkingTicket(null, null));
            assertEquals("entryTime must not be null", ex.getMessage());
        }

        @Test
        @DisplayName("throws InvalidParkingStayException when exitTime is 1 second before entryTime")
        void exitOneSecondBeforeEntryThrowsException() {
            InvalidParkingStayException ex = assertThrows(InvalidParkingStayException.class,
                    () -> new ParkingTicket(ENTRY, ENTRY.minusSeconds(1)));
            assertEquals("exitTime must not be before entryTime", ex.getMessage());
            assertInstanceOf(IllegalArgumentException.class, ex);
        }

        @Test
        @DisplayName("throws InvalidParkingStayException when exitTime is 1 day before entryTime")
        void exitOneDayBeforeEntryThrowsException() {
            assertThrows(InvalidParkingStayException.class,
                    () -> new ParkingTicket(ENTRY, ENTRY.minusDays(1)));
        }
    }

    @Nested
    @DisplayName("Duration Calculation")
    class DurationCalculation {

        @ParameterizedTest(name = "{0} min + {1} s -> {2} min")
        @CsvSource({
            "0,    0,    0",
            "0,   59,    0",
            "1,    0,    1",
            "30,  59,   30",
            "90,   0,   90",
            "1440, 0, 1440"
        })
        void truncatesSecondsToFullMinutes(long minutes, long extraSeconds, long expectedMinutes) {
            ParkingTicket ticket = new ParkingTicket(ENTRY, ENTRY.plusMinutes(minutes).plusSeconds(extraSeconds));
            assertEquals(expectedMinutes, ticket.getDurationInMinutes());
        }

        @Test
        @DisplayName("computes duration accurately across leap day 2028-02-29")
        void durationAcrossLeapDay() {
            LocalDateTime entry = LocalDateTime.of(2028, 2, 28, 23, 0);
            LocalDateTime exit = LocalDateTime.of(2028, 3, 1, 1, 0);
            assertEquals(1560L, new ParkingTicket(entry, exit).getDurationInMinutes());
        }

        @Test
        @DisplayName("computes duration accurately across year boundary")
        void durationAcrossYearBoundary() {
            LocalDateTime entry = LocalDateTime.of(2026, 12, 31, 23, 0);
            LocalDateTime exit = LocalDateTime.of(2027, 1, 1, 1, 0);
            assertEquals(120L, new ParkingTicket(entry, exit).getDurationInMinutes());
        }
    }

    @Nested
    @DisplayName("Object Contract (equals, hashCode, toString)")
    class ObjectContract {

        @Test
        @DisplayName("toString formats entryTime and exitTime cleanly")
        void toStringReturnsExpectedFormat() {
            LocalDateTime exit = LocalDateTime.of(2026, 12, 10, 12, 30);
            ParkingTicket ticket = new ParkingTicket(ENTRY, exit);
            assertEquals("ParkingTicket{entryTime=2026-12-10T10:00, exitTime=2026-12-10T12:30}",
                    ticket.toString());
        }

        @Test
        @DisplayName("equals is reflexive, symmetric, and consistent with hashCode")
        void equalsAndHashCodeForIdenticalTickets() {
            LocalDateTime exit = ENTRY.plusHours(2);
            ParkingTicket first = new ParkingTicket(ENTRY, exit);
            ParkingTicket second = new ParkingTicket(ENTRY, exit);

            assertTrue(first.equals(first));
            assertTrue(first.equals(second));
            assertTrue(second.equals(first));
            assertEquals(first.hashCode(), second.hashCode());
        }

        @Test
        @DisplayName("equals returns false for null, non-ticket objects, and differing timestamps")
        void equalsReturnsFalseForDifferentValues() {
            LocalDateTime exit = ENTRY.plusHours(2);
            ParkingTicket base = new ParkingTicket(ENTRY, exit);
            ParkingTicket differentEntry = new ParkingTicket(ENTRY.plusMinutes(5), exit);
            ParkingTicket differentExit = new ParkingTicket(ENTRY, exit.plusMinutes(5));
            ParkingTicket bothDifferent = new ParkingTicket(ENTRY.plusMinutes(5), exit.plusMinutes(10));

            assertFalse(base.equals(null));
            assertFalse(base.equals("not a ticket"));
            assertFalse(base.equals(differentEntry));
            assertFalse(base.equals(differentExit));
            assertFalse(base.equals(bothDifferent));
        }
    }
}