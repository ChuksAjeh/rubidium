package dev.chuksajeh.rubidium.model;

import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PriceTest {


    public static final int PARSE_EXPECTED = 1012500;
    public static final int REJECTED_EXPECTED = -1;

    @Test
    void parseNoOffset() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(PARSE_EXPECTED, result);
    }

    @Test
    void parseStartsReadingAtOffset() {
        String data = "44=101.25";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 3, 6);
        assertEquals(PARSE_EXPECTED, result);
    }

    @Test
    void ParseStopsAtLengthNotBufferEnd() {
        String data = "101.25|10=128|";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 6);
        assertEquals(PARSE_EXPECTED, result);
    }

    @Test
    void parseIgnoresDigitBeyondLength() {
        String data = "101.259";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 6);
        assertEquals(PARSE_EXPECTED, result);
    }


    @Test
    void parseReadsValueWithJunkOnBothSides() {
        String data = "XX101.25YY";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 2, 6);
        assertEquals(PARSE_EXPECTED, result);
    }

    @Test
    void parseTreatsLengthAsCountFromOffset() {
        String data = "12345";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 1, 2);
        assertEquals(230000, result);
    }

    @Test
    void parseReadsPriceFromWithinFullMessage() {
        String data = "8=FIX.4.4|9=148|35=D|34=2|49=CLIENT1|56=RUBIDIUM|52=20261218-01:30:00.000|11=ORD-001|55=VOD.L|54=1|60=20261218-01:30:00.000|38=500|40=2|44=101.25|59=0|10=128|";
        int offset = data.indexOf("44=") + 3;
        int len = data.indexOf("|", offset) - offset;
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, offset, len);
        assertEquals(PARSE_EXPECTED, result);
    }

    @Test
    void parseRejectsEmptyValue() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 0);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsNegativeValue() {
        String data = "-5";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 2);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsJunkValue() {
        String data = "1a1";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 3);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsMultiDecimalPtValue() {
        String data = "1.2.3";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 5);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsZero() {
        String data = "0.00";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 3);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsDecimalPtValueGreaterThanFour() {
        String data = "101.23456";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 9);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsValueOneTickAboveLongLimit() {
        String data = "922337203685477.5808";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsWholeValueExceedingLongLimit() {
        String data = "922337203685478";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsValueWithTooManyDigitsForLong() {
        String data = "99999999999999999999";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseAcceptsWholeValueAtBound() {
        String data = "100000";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(1000000000, result);
    }

    @Test
    void parseAcceptsValueAtBoundWithFourDecimals() {
        String data = "100000.0000";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(1000000000, result);
    }

    @Test
    void parseRejectsValueOneTickAboveBound() {
        String data = "100000.0001";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseRejectsWholeValueOneAboveBound() {
        String data = "100001";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseGivesSameValueRegardlessOfTrailingZeros() {
        String data = "99999.9";
        String paddedData = "99999.9000";
        byte[] buf = data.getBytes();
        byte[] paddedBuf = paddedData.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        long paddedResult = Price.parse(paddedBuf, 0, paddedBuf.length);
        assertEquals(999999000, result);
        assertEquals(result, paddedResult);
    }

    @Test
    void parseRejectsZeroLengthAtOffset() {
        String data = "44=101.25";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 3, 0);
        assertEquals(REJECTED_EXPECTED, result);
    }

    @Test
    void parseAllocatedBytesCountDoesNotChange() {
        // built before measuring, so its allocation is not counted
        byte[] buf = "101.25".getBytes();

        // warm up: class loading and JIT compilation
        bytesAllocatedByParsing(buf, 100_000);

        // The JIT can charge a few one-off bytes to this thread when it swaps in compiled code.
        // Keep the lowest of several rounds: if parse itself allocated, every round would be above 0.
        long lowest = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            lowest = Math.min(lowest, bytesAllocatedByParsing(buf, 1_000_000));
        }
        assertEquals(0, lowest);
    }

    private static long bytesAllocatedByParsing(byte[] buf, int iterations) {
        var mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long sink = 0;
        long before = mx.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < iterations; i++) {
            sink += Price.parse(buf, 0, buf.length);
        }
        long after = mx.getCurrentThreadAllocatedBytes();
        // using every result stops the JIT removing the parse calls
        assertNotEquals(0, sink);
        return after - before;
    }
}
