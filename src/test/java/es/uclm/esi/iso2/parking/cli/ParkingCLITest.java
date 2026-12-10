package es.uclm.esi.iso2.parking.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ParkingCLI}.
 */
@DisplayName("ParkingCLI")
class ParkingCLITest {

    private String runCli(String input) {
        ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        try (Scanner scanner = new Scanner(input);
             PrintStream out = new PrintStream(outputBuffer, true, StandardCharsets.UTF_8)) {
            ParkingCLI.run(scanner, out);
        }
        return outputBuffer.toString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("Valid Sessions and Receipts")
    class ValidSessions {

        @Test
        @DisplayName("prints 0.00 EUR receipt for a stay within free 30 minutes")
        void freeStayPrintsZeroTotal() {
            String output = runCli("2026-12-10 10:00\n2026-12-10 10:20\n");

            assertTrue(output.contains("=== Parking Fee Calculator ==="));
            assertTrue(output.contains("Duration: 20 min (0 d 00 h 20 min)"));
            assertTrue(output.contains("Full 24h blocks: 0 x 20.00 EUR = 0.00 EUR"));
            assertTrue(output.contains("Remaining time: 20 min (20 min free, 0 min at 0.05 EUR/min)"));
            assertTrue(output.contains("Remaining charge: 0.00 EUR"));
            assertFalse(output.contains("(daily maximum)"));
            assertTrue(output.contains("Total: 0.00 EUR"));
        }

        @Test
        @DisplayName("prints linear partial-day receipt without daily maximum tag")
        void linearStayPrintsCalculatedCharge() {
            String output = runCli("2026-12-10 10:00\n2026-12-10 11:40\n");

            assertTrue(output.contains("Duration: 100 min (0 d 01 h 40 min)"));
            assertTrue(output.contains("Full 24h blocks: 0 x 20.00 EUR = 0.00 EUR"));
            assertTrue(output.contains("Remaining time: 100 min (30 min free, 70 min at 0.05 EUR/min)"));
            assertTrue(output.contains("Remaining charge: 3.50 EUR"));
            assertFalse(output.contains("(daily maximum)"));
            assertTrue(output.contains("Total: 3.50 EUR"));
        }

        @Test
        @DisplayName("prints daily maximum label when remaining charge reaches 20.00 EUR cap")
        void cappedPartialDayPrintsDailyMaximumLabel() {
            String output = runCli("2026-12-10 10:00\n2026-12-10 18:20\n");

            assertTrue(output.contains("Duration: 500 min (0 d 08 h 20 min)"));
            assertTrue(output.contains("Remaining time: 500 min (30 min free, 470 min at 0.05 EUR/min)"));
            assertTrue(output.contains("Remaining charge: 20.00 EUR (daily maximum)"));
            assertTrue(output.contains("Total: 20.00 EUR"));
        }

        @Test
        @DisplayName("prints multi-day breakdown with full 24h blocks and remainder")
        void multiDayStayPrintsFullBlocksAndRemainder() {
            String output = runCli("2026-12-10 10:00\n2026-12-11 11:40\n");

            assertTrue(output.contains("Duration: 1540 min (1 d 01 h 40 min)"));
            assertTrue(output.contains("Full 24h blocks: 1 x 20.00 EUR = 20.00 EUR"));
            assertTrue(output.contains("Remaining time: 100 min (30 min free, 70 min at 0.05 EUR/min)"));
            assertTrue(output.contains("Remaining charge: 3.50 EUR"));
            assertTrue(output.contains("Total: 23.50 EUR"));
        }

        @Test
        @DisplayName("trims surrounding whitespace on valid date inputs")
        void trimsWhitespaceAroundInputs() {
            String output = runCli("   2026-12-10 10:00   \n   2026-12-10 10:30   \n");

            assertTrue(output.contains("Duration: 30 min (0 d 00 h 30 min)"));
            assertTrue(output.contains("Total: 0.00 EUR"));
        }
    }

    @Nested
    @DisplayName("Error Handling")
    class ErrorHandling {

        @Test
        @DisplayName("handles EOF on entry prompt as missing entryTime")
        void eofOnEntryPrintsMissingDateError() {
            String output = runCli("");
            assertTrue(output.contains("Error: missing date and time (entryTime must not be null)."));
        }

        @Test
        @DisplayName("handles blank entry line as missing entryTime")
        void blankEntryPrintsMissingDateError() {
            String output = runCli("   \n2026-12-10 12:00\n");
            assertTrue(output.contains("Error: missing date and time (entryTime must not be null)."));
        }

        @Test
        @DisplayName("handles EOF on exit prompt as missing exitTime")
        void eofOnExitPrintsMissingDateError() {
            String output = runCli("2026-12-10 10:00\n");
            assertTrue(output.contains("Error: missing date and time (exitTime must not be null)."));
        }

        @Test
        @DisplayName("handles blank exit line as missing exitTime")
        void blankExitPrintsMissingDateError() {
            String output = runCli("2026-12-10 10:00\n   \n");
            assertTrue(output.contains("Error: missing date and time (exitTime must not be null)."));
        }

        @Test
        @DisplayName("handles exit time earlier than entry time")
        void exitBeforeEntryPrintsInvalidStayError() {
            String output = runCli("2026-12-10 12:00\n2026-12-10 11:00\n");
            assertTrue(output.contains("Error: invalid parking stay (exitTime must not be before entryTime)."));
        }

        @Test
        @DisplayName("handles malformed entry date format")
        void malformedEntryPrintsParseError() {
            String output = runCli("not-a-date\n2026-12-10 12:00\n");
            assertTrue(output.contains("Error: 'not-a-date' is not a valid date and time (yyyy-MM-dd HH:mm)."));
        }

        @Test
        @DisplayName("handles malformed exit date format")
        void malformedExitPrintsParseError() {
            String output = runCli("2026-12-10 10:00\n10/12/2026 12:00\n");
            assertTrue(output.contains("Error: '10/12/2026 12:00' is not a valid date and time (yyyy-MM-dd HH:mm)."));
        }

        @Test
        @DisplayName("rejects non-existent calendar date under STRICT resolver")
        void nonExistentCalendarDatePrintsParseError() {
            String output = runCli("2026-02-29 10:00\n2026-03-01 10:00\n");
            assertTrue(output.contains("Error: '2026-02-29 10:00' is not a valid date and time (yyyy-MM-dd HH:mm)."));
        }
    }

    @Nested
    @DisplayName("Main Entry Point")
    class MainEntryPoint {

        @Test
        @DisplayName("main delegates to run using System.in and System.out")
        void mainProcessesStandardStreams() {
            InputStream originalIn = System.in;
            PrintStream originalOut = System.out;
            ByteArrayOutputStream captured = new ByteArrayOutputStream();

            try {
                String input = "2026-12-10 10:00\n2026-12-10 11:00\n";
                System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
                System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));

                ParkingCLI.main(new String[0]);
            } finally {
                System.setIn(originalIn);
                System.setOut(originalOut);
            }

            String output = captured.toString(StandardCharsets.UTF_8);
            assertTrue(output.contains("=== Parking Fee Calculator ==="));
            assertTrue(output.contains("Total: 1.50 EUR"));
        }
    }
}