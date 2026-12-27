package dev.chuksajeh.rubidium.model;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceTest {


    public static final int PARSE_EXPECTED = 1012500;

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
        assertEquals(ErrorCode.EMPTY.value(), result);
    }

    @Test
    void parseRejectsNegativeValue() {
        String data = "-5";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 2);
        assertEquals(ErrorCode.NEGATIVE_OR_ZERO.value(), result);
    }

    @Test
    void parseRejectsJunkValue() {
        String data = "1a1";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 3);
        assertEquals(ErrorCode.JUNK.value(), result);
    }

    @Test
    void parseRejectsMultiDecimalPtValue() {
        String data = "1.2.3";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 5);
        assertEquals(ErrorCode.JUNK.value(), result);
    }

    @Test
    void parseRejectsZero() {
        String data = "0.00";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 3);
        assertEquals(ErrorCode.NEGATIVE_OR_ZERO.value(), result);
    }

    @Test
    void parseRejectsDecimalPtValueGreaterThanFour() {
        String data = "101.23456";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, 9);
        assertEquals(ErrorCode.TOO_MANY_DECIMALS.value(), result);
    }

    @Test
    void parseRejectsValueOneTickAboveLongLimit() {
        String data = "922337203685477.5808";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.OVER_BOUND.value(), result);
    }

    @Test
    void parseRejectsWholeValueExceedingLongLimit() {
        String data = "922337203685478";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.OVER_BOUND.value(), result);
    }

    @Test
    void parseRejectsValueWithTooManyDigitsForLong() {
        String data = "99999999999999999999";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.OVER_BOUND.value(), result);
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
        assertEquals(ErrorCode.OVER_BOUND.value(), result);
    }

    @Test
    void parseRejectsWholeValueOneAboveBound() {
        String data = "100001";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.OVER_BOUND.value(), result);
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
        assertEquals(ErrorCode.EMPTY.value(), result);
    }

    @Test
    void parseRejectsDashInsideValueAsJunk() {
        String data = "1-2";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.JUNK.value(), result);
    }

    @Test
    void parseRejectsTrailingDashAsJunk() {
        String data = "5-";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.JUNK.value(), result);
    }

    @Test
    void parseRejectsLongDecimalTailAsTooManyDecimals() {
        String data = "1.000000000000";
        byte[] buf = data.getBytes();
        long result = Price.parse(buf, 0, buf.length);
        assertEquals(ErrorCode.TOO_MANY_DECIMALS.value(), result);
    }

    @Test
    void parseRejectsEmptyBuffer() {
        byte[] buf = new byte[0];
        long result = Price.parse(buf, 0, 0);
        assertEquals(ErrorCode.EMPTY.value(), result);
    }

    @Test
    void parseThrowsOnNullBuffer() {
        assertThrows(NullPointerException.class, () -> Price.parse(null, 0, 0));
    }

    @Test
    void parseThrowsOnNegativeOffset() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        assertThrows(IndexOutOfBoundsException.class, () -> Price.parse(buf, -1, 6));
    }

    @Test
    void parseThrowsOnNegativeLength() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        assertThrows(IndexOutOfBoundsException.class, () -> Price.parse(buf, 0, -1));
    }

    @Test
    void parseThrowsWhenSliceRunsPastBufferEnd() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        assertThrows(IndexOutOfBoundsException.class, () -> Price.parse(buf, 3, 4));
    }

    @Test
    void parseThrowsWhenOffsetPlusLengthWouldOverflowInt() {
        String data = "101.25";
        byte[] buf = data.getBytes();
        assertThrows(IndexOutOfBoundsException.class, () -> Price.parse(buf, Integer.MAX_VALUE, 1));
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

    @Test
    void formatKeepsOneFractionDigitForWholeValue() {
        byte[] out = new byte[11];
        int len = Price.format(1000000, out, 0);
        assertEquals("100.0", new String(out, 0, len));
    }

    @Test
    void formatKeepsZeroInsideFraction() {
        byte[] out = new byte[11];
        int len = Price.format(1000200, out, 0);
        assertEquals("100.02", new String(out, 0, len));
    }

    @Test
    void formatTrimsTrailingZeros() {
        byte[] out = new byte[11];
        int len = Price.format(1012500, out, 0);
        assertEquals("101.25", new String(out, 0, len));
    }

    @Test
    void formatPadsSmallestValueWithLeadingZeros() {
        byte[] out = new byte[11];
        int len = Price.format(1, out, 0);
        assertEquals("0.0001", new String(out, 0, len));
    }

    @Test
    void formatAcceptsValueAtBound() {
        byte[] out = new byte[11];
        int len = Price.format(1_000_000_000, out, 0);
        assertEquals("100000.0", new String(out, 0, len));
    }

    @Test
    void formatThrowsOnValueOneTickAboveBound() {
        byte[] out = new byte[11];
        assertThrows(IllegalStateException.class, () -> Price.format(1_000_000_001, out, 0));
    }

    @Test
    void formatKeepsOneFractionDigitForZero() {
        byte[] out = new byte[11];
        int len = Price.format(0, out, 0);
        assertEquals("0.0", new String(out, 0, len));
    }

    @Test
    void formatThrowsOnNegativeValue() {
        byte[] out = new byte[11];
        assertThrows(IllegalStateException.class, () -> Price.format(-1, out, 0));
    }

    @Test
    void formatStartsWritingAtOffset() {
        String data = "44=XXXXXXXXXXX";
        byte[] out = data.getBytes();
        int len = Price.format(1012500, out, 3);
        // the "44=" before the offset must still be there
        assertEquals("44=101.25", new String(out, 0, 3 + len));
    }

    @Test
    void formatReturnsNumberOfBytesWritten() {
        String data = "XXXXXXXXXXX";
        byte[] out = data.getBytes();
        int len = Price.format(1012500, out, 0);
        assertEquals(6, len);
        // everything after the returned length must be untouched
        assertEquals("101.25XXXXX", new String(out));
    }

    @Test
    void formatThrowsOnNullBuffer() {
        assertThrows(NullPointerException.class, () -> Price.format(1012500, null, 0));
    }

    @Test
    void formatThenParseGivesSameValue() {
        byte[] out = new byte[11];
        // a prime step, so every pattern of trailing and leading zeros turns up
        for (long scaled = 1; scaled <= Price.BOUNDED_MAX; scaled += 997) {
            int len = Price.format(scaled, out, 0);
            assertEquals(scaled, Price.parse(out, 0, len));
        }
    }

    @Test
    void compareOrdersPrices() {
        assertTrue(Price.compare(1000000, 1000200) < 0);
        assertTrue(Price.compare(1000200, 1000000) > 0);
        assertEquals(0, Price.compare(1000200, 1000200));
    }

    @Test
    void multiplyKeepsPriceScale() {
        // 100.02 x 500 = 50,010
        assertEquals(500100000, Price.multiply(1000200, 500));
    }

    @Test
    void multiplyAtBothBoundsDoesNotOverflow() {
        assertEquals(1_000_000_000_000_000_000L, Price.multiply(Price.BOUNDED_MAX, Quantity.MAX));
    }

    @Test
    void multiplyThrowsOnOverflowThatWrapsPositive() {
        // 500.00 x 4 trillion shares wraps to a positive number, so a sign check would miss it
        long price = 5000000;
        long qty = 4_000_000_000_000L;
        assertTrue(price * qty > 0);
        assertThrows(ArithmeticException.class, () -> Price.multiply(price, qty));
    }

    @Test
    void quantityCheckRejectsOutsideBounds() {
        assertEquals(1, Quantity.check(1));
        assertEquals(Quantity.MAX, Quantity.check(Quantity.MAX));
        assertEquals(ErrorCode.QTY_OUT_OF_RANGE.value(), Quantity.check(0));
        assertEquals(ErrorCode.QTY_OUT_OF_RANGE.value(), Quantity.check(-1));
        assertEquals(ErrorCode.QTY_OUT_OF_RANGE.value(), Quantity.check(Quantity.MAX + 1));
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
