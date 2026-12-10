package es.uclm.esi.iso2.parking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Unit tests for {@link ParkingCalculator}.
 *
 * <p>Documented rules under test:
 * <ul>
 *   <li>A1: EUR 20.00 cap per 24h block (1440 min); the cap is reached at 430 min (30 free + 400 x 0.05).</li>
 *   <li>A2: the remainder after full 24h blocks restarts the 30 free minutes.</li>
 *   <li>A3: seconds are truncated ({@code Duration.toMinutes()}).</li>
 *   <li>A4: exit == entry costs EUR 0.00; exit 1 s before entry throws {@link InvalidParkingStayException}.</li>
 *   <li>A5: when both times are null, entryTime is reported first.</li>
 * </ul>
 */
@DisplayName("ParkingCalculator")
class ParkingCalculatorTest {

    /** Fixed reference entry time so every case is deterministic. */
    private static final LocalDateTime ENTRY = LocalDateTime.of(2026, 12, 10, 10, 0, 0);

    private ParkingCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new ParkingCalculator();
    }

    private BigDecimal costForStay(long minutes, long extraSeconds) {
        LocalDateTime exit = ENTRY.plusMinutes(minutes).plusSeconds(extraSeconds);
        return calculator.calculateTotalCost(new ParkingTicket(ENTRY, exit));
    }

    // ---------------------------------------------------------------------------------------------
    // Boundary Value Analysis (19 cases)
    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Boundary Value Analysis")
    class BoundaryValueAnalysis {

        @ParameterizedTest(name = "{0}: {1} min -> {2} EUR")
        @CsvSource({
            // id,    minutes, expected
            "BVA01,       0,    0.00",   // exit == entry (lower bound of the domain)
            "BVA02,       1,    0.00",
            "BVA03,      29,    0.00",
            "BVA04,      30,    0.00",   // last free minute
            "BVA05,      31,    0.05",   // first charged minute
            "BVA06,      32,    0.10",
            "BVA07,     429,   19.95",   // just below the daily cap
            "BVA08,     430,   20.00",   // cap reached exactly
            "BVA09,     431,   20.00",   // above the cap, still capped
            "BVA10,    1439,   20.00",   // last minute of the first 24h block
            "BVA11,    1440,   20.00",   // exactly one full block
            "BVA12,    1441,   20.00",   // new block, remainder inside free minutes
            "BVA13,    1470,   20.00",   // 1 block + 30 free minutes
            "BVA14,    1471,   20.05",   // 1 block + first charged minute
            "BVA15,    1869,   39.95",   // 1 block + just below the cap
            "BVA16,    1870,   40.00",   // 1 block + cap reached exactly
            "BVA17,    1871,   40.00",   // 1 block + above the cap
            "BVA18,    2879,   40.00",   // last minute of the second block
            "BVA19,    2880,   40.00"    // exactly two full blocks
        })
        void boundaryValues(String id, long minutes, String expected) {
            assertEquals(new BigDecimal(expected), costForStay(minutes, 0), id);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Each Choice and Pairwise
    // Parameters: D = full 24h blocks {0, 1, 3}
    //             R = remainder minutes {15 (free), 100 (linear), 600 (capped)}
    //             S = extra seconds {0, 45}
    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Each Choice and Pairwise")
    class EachChoiceAndPairwise {

        @ParameterizedTest(name = "{0}: D={1}, R={2}, S={3} -> {4} EUR")
        @CsvSource({
            // id,  days, remainder, seconds, expected
            "EC1,     0,        15,       0,    0.00",
            "EC2,     1,       100,      45,   23.50",
            "EC3,     3,       600,       0,   80.00"
        })
        void eachChoice(String id, long days, long remainder, long seconds, String expected) {
            assertEquals(new BigDecimal(expected), costForStay(days * 1440 + remainder, seconds), id);
        }

        @ParameterizedTest(name = "{0}: D={1}, R={2}, S={3} -> {4} EUR")
        @CsvSource({
            // id,  days, remainder, seconds, expected
            "PW1,     0,        15,       0,    0.00",
            "PW2,     0,       100,      45,    3.50",
            "PW3,     0,       600,       0,   20.00",
            "PW4,     1,        15,      45,   20.00",
            "PW5,     1,       100,       0,   23.50",
            "PW6,     1,       600,      45,   40.00",
            "PW7,     3,        15,       0,   60.00",
            "PW8,     3,       100,      45,   63.50",
            "PW9,     3,       600,      45,   80.00"
        })
        void pairwise(String id, long days, long remainder, long seconds, String expected) {
            assertEquals(new BigDecimal(expected), costForStay(days * 1440 + remainder, seconds), id);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Decision Coverage (7) and MC/DC (7)
    // Decisions: entryTime == null, exitTime == null, exitTime.isBefore(entryTime),
    //            ticket == null, minutes <= FREE_MINUTES, cost.min(DAILY_MAXIMUM)
    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Decision Coverage")
    class DecisionCoverage {

        @Test
        @DisplayName("DC1: entryTime == null is true -> NullArgumentException")
        void dc1EntryNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost(null, ENTRY.plusMinutes(60)));
            assertTrue(e.getMessage().contains("entryTime"));
        }

        @Test
        @DisplayName("DC2: exitTime == null is true -> NullArgumentException")
        void dc2ExitNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost(ENTRY, null));
            assertTrue(e.getMessage().contains("exitTime"));
        }

        @Test
        @DisplayName("DC3: exitTime.isBefore(entryTime) is true -> InvalidParkingStayException")
        void dc3ExitBeforeEntry() {
            assertThrows(InvalidParkingStayException.class,
                    () -> calculator.calculateTotalCost(ENTRY, ENTRY.minusMinutes(1)));
        }

        @Test
        @DisplayName("DC4: ticket == null is true -> NullArgumentException")
        void dc4TicketNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost((ParkingTicket) null));
            assertEquals("ticket must not be null", e.getMessage());
        }

        @Test
        @DisplayName("DC5: minutes <= FREE_MINUTES is true -> 0.00")
        void dc5FreeMinutes() {
            assertEquals(new BigDecimal("0.00"), costForStay(20, 0));
        }

        @Test
        @DisplayName("DC6: minutes <= FREE_MINUTES is false, cost below cap -> linear charge")
        void dc6LinearCharge() {
            assertEquals(new BigDecimal("6.00"), costForStay(150, 0));
        }

        @Test
        @DisplayName("DC7: minutes <= FREE_MINUTES is false, cost above cap -> 20.00")
        void dc7CappedCharge() {
            assertEquals(new BigDecimal("20.00"), costForStay(800, 0));
        }
    }

    @Nested
    @DisplayName("MC/DC")
    class ModifiedConditionDecisionCoverage {

        @Test
        @DisplayName("MC1: only entryTime null (exitTime valid) -> entryTime decides the outcome")
        void mc1OnlyEntryNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost(null, ENTRY));
            assertEquals("entryTime must not be null", e.getMessage());
        }

        @Test
        @DisplayName("MC2: only exitTime null (entryTime valid) -> exitTime decides the outcome")
        void mc2OnlyExitNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost(ENTRY, null));
            assertEquals("exitTime must not be null", e.getMessage());
        }

        @Test
        @DisplayName("MC3: both non-null, exit 1 min before entry -> isBefore decides the outcome")
        void mc3ExitBeforeEntry() {
            InvalidParkingStayException e = assertThrows(InvalidParkingStayException.class,
                    () -> calculator.calculateTotalCost(ENTRY, ENTRY.minusMinutes(1)));
            assertEquals("exitTime must not be before entryTime", e.getMessage());
        }

        @Test
        @DisplayName("MC4: ticket null vs. valid ticket -> ticket == null decides the outcome")
        void mc4TicketNull() {
            assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost((ParkingTicket) null));
            assertEquals(new BigDecimal("0.00"),
                    calculator.calculateTotalCost(new ParkingTicket(ENTRY, ENTRY)));
        }

        @Test
        @DisplayName("MC5: remainder = 30 (condition true) -> 0.00")
        void mc5RemainderAtFreeLimit() {
            assertEquals(new BigDecimal("0.00"), costForStay(30, 0));
        }

        @Test
        @DisplayName("MC6: remainder = 31 (condition false, below cap) -> 0.05")
        void mc6RemainderJustAboveFreeLimit() {
            assertEquals(new BigDecimal("0.05"), costForStay(31, 0));
        }

        @Test
        @DisplayName("MC7: remainder = 431 (condition false, cap applies) -> 20.00")
        void mc7RemainderAboveCap() {
            assertEquals(new BigDecimal("20.00"), costForStay(431, 0));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Error Guessing (EG1-EG7)
    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Error Guessing")
    class ErrorGuessing {

        @Test
        @DisplayName("EG1: 30 min 59 s is truncated to 30 min -> 0.00")
        void eg1SecondsAreTruncated() {
            assertEquals(new BigDecimal("0.00"), costForStay(30, 59));
        }

        @Test
        @DisplayName("EG2: exit 1 s before entry -> InvalidParkingStayException")
        void eg2OneSecondEarly() {
            assertThrows(InvalidParkingStayException.class,
                    () -> calculator.calculateTotalCost(ENTRY, ENTRY.minusSeconds(1)));
        }

        @Test
        @DisplayName("EG3: stay across leap day 2028-02-29 (26 h) -> 24.50")
        void eg3LeapDay() {
            LocalDateTime entry = LocalDateTime.of(2028, 2, 28, 23, 0);
            LocalDateTime exit = LocalDateTime.of(2028, 3, 1, 1, 0);
            assertEquals(new BigDecimal("24.50"), calculator.calculateTotalCost(entry, exit));
        }

        @Test
        @DisplayName("EG4: stay across the year boundary 2026-12-31 -> 2027-01-01 (2 h) -> 4.50")
        void eg4YearBoundary() {
            LocalDateTime entry = LocalDateTime.of(2026, 12, 31, 23, 0);
            LocalDateTime exit = LocalDateTime.of(2027, 1, 1, 1, 0);
            assertEquals(new BigDecimal("4.50"), calculator.calculateTotalCost(entry, exit));
        }

        @Test
        @DisplayName("EG5: 365-day stay -> 365 x 20.00 = 7300.00")
        void eg5LongStay() {
            assertEquals(new BigDecimal("7300.00"), costForStay(365L * 1440, 0));
        }

        @Test
        @DisplayName("EG6: exit == entry -> 0.00")
        void eg6ExitEqualsEntry() {
            assertEquals(new BigDecimal("0.00"), calculator.calculateTotalCost(ENTRY, ENTRY));
        }

        @Test
        @DisplayName("EG7: both times null -> entryTime is reported first")
        void eg7DualNull() {
            NullArgumentException e = assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost(null, null));
            assertEquals("entryTime must not be null", e.getMessage());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Overloads
    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("Overloads")
    class Overloads {

        @Test
        @DisplayName("calculateTotalCost((ParkingTicket) null) -> NullArgumentException")
        void nullTicketOverload() {
            assertThrows(NullArgumentException.class,
                    () -> calculator.calculateTotalCost((ParkingTicket) null));
        }

        @Test
        @DisplayName("(entry, exit) overload returns the same result as the ticket overload")
        void dateTimeOverloadMatchesTicketOverload() {
            LocalDateTime exit = ENTRY.plusMinutes(1500);
            assertEquals(calculator.calculateTotalCost(new ParkingTicket(ENTRY, exit)),
                    calculator.calculateTotalCost(ENTRY, exit));
        }
    }
}
