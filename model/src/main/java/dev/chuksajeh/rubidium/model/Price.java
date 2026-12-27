package dev.chuksajeh.rubidium.model;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;

public final class Price {
    private static final int SCALE_DIGITS = 4;
    private static final int SCALE = 10_000;
    private static final int[] SCALE_TABLE = {1, 10, 100, 1000, 10000};
    public static final long BOUNDED_MAX = 1_000_000_000L;

    private Price() {
    }

    /**
     * Reads text bytes from a buffer and a returns a long - the scaled price,
     * or a negative reject code (an ErrorCode value).
     * A null buffer or a slice outside it is a bug in the caller, not bad client input, so it throws.
     **/
    public static long parse(byte[] buf, int off, int len) {
        if (buf == null) {
            throw new NullPointerException("buf is null");
        }

        // off > buf.length - len is the overflow-safe form of off + len > buf.length.
        if (off < 0 || len < 0 || off > buf.length - len) {
            throw new IndexOutOfBoundsException("off " + off + ", len " + len + " is outside buf of length " + buf.length);
        }

        // no data to read, wherever the offset is.
        if (len == 0) {
            return ErrorCode.EMPTY.value();
        }

        int end = off + len;
        int dot = indexOfDot(buf, off, end);
        long whole = parseIntegerPart(buf, off, dot);
        if (whole < 0) {
            return whole;
        }

        // with no decimal point, dot == end and the fraction is empty.
        int fractionStart = Math.min(dot + 1, end);
        long unscaled = parseFractionPart(buf, fractionStart, end, whole);
        if (unscaled < 0) {
            return unscaled;
        }
        return scaleAndCheckBound(unscaled, end - fractionStart);
    }

    /**
     * Takes a long and writes text bytes into the shared buffer returning how many
     * were written. Trailing zeros are trimmed, but one digit is always kept after the point.
     * The caller checks there is room (11 bytes is always enough). A price outside 0 to BOUNDED_MAX
     * can only come from our own code, so it throws, before anything is written.
     */
    public static int format(long scaled, byte[] out, int off) {
        if (scaled < 0 || scaled > BOUNDED_MAX) {
            throw new IllegalStateException("price " + scaled + " is outside 0 to " + BOUNDED_MAX);
        }
        int whole = (int) (scaled / SCALE);
        int fraction = (int) (scaled % SCALE);

        int pos = off;
        pos += writeDigits(whole, countDigits(whole), out, pos);
        out[pos++] = '.';

        // e.g. 2500 becomes 25 in 2 digits, and 0200 becomes 02, so the leading zero is kept.
        int digits = SCALE_DIGITS;
        while (digits > 1 && fraction % 10 == 0) {
            fraction /= 10;
            digits--;
        }
        pos += writeDigits(fraction, digits, out, pos);
        return pos - off;
    }

    /**
     * Negative if a is below b, 0 if they are equal, positive if a is above b.
     */
    public static int compare(long a, long b) {
        return Long.compare(a, b);
    }

    /**
     * Price x quantity, still at the price scale. With both inside their bounds (BOUNDED_MAX and Quantity.MAX)
     * the most it can be is 10^18, which fits in a long. If it ever overflows a bound was skipped, which is
     * our bug, so it throws an ArithmeticException.
     */
    public static long multiply(long price, long qty) {
        return Math.multiplyExact(price, qty);
    }

    /**
     * Index of the first decimal point in [from, end), or end if there is none.
     */
    private static int indexOfDot(byte[] buf, int from, int end) {
        int i = from;
        while (i < end && buf[i] != '.') {
            i++;
        }
        return i;
    }

    /**
     * Reads the digits before the decimal point. Returns their value, or a negative reject code.
     */
    private static long parseIntegerPart(byte[] buf, int from, int end) {
        if (from < end && buf[from] == '-') {
            return ErrorCode.NEGATIVE_OR_ZERO.value();
        }
        long result = 0;
        for (int i = from; i < end; i++) {
            result = appendDigit(result, buf[i]);
            if (result < 0) {
                return result;
            }
        }
        return result;
    }

    /**
     * Carries on from the integer part with the digits after the decimal point, so 101 then "25" gives 10125.
     * Returns the unscaled value, or a negative reject code.
     */
    private static long parseFractionPart(byte[] buf, int from, int end, long whole) {
        long result = whole;
        for (int i = from; i < end; i++) {
            if (i - from == SCALE_DIGITS && isDigit(buf[i])) {
                return ErrorCode.TOO_MANY_DECIMALS.value();
            }
            result = appendDigit(result, buf[i]);
            if (result < 0) {
                return result;
            }
        }
        return result;
    }

    /**
     * Adds one digit to the end of result. Returns a negative reject code if b is not a digit
     * or the value would pass the bound.
     */
    private static long appendDigit(long result, byte b) {
        if (!isDigit(b)) {
            return ErrorCode.JUNK.value();
        }
        int digit = b - '0';
        if (result > (BOUNDED_MAX - digit) / 10) {
            return ErrorCode.OVER_BOUND.value();
        }
        return result * 10 + digit;
    }

    private static boolean isDigit(byte b) {
        return b >= '0' && b <= '9';
    }

    /**
     * Pads the value to 4 decimals, e.g. 100 has no decimals so needs 4 more digits: 1000000.
     * Returns the scaled price, or a negative reject code if it is zero or over the bound.
     */
    private static long scaleAndCheckBound(long unscaled, int decimals) {
        int requiredPad = SCALE_DIGITS - decimals;
        int scale = SCALE_TABLE[requiredPad];
        // checked before multiplying, so it can never overflow and never throws.
        if (unscaled > BOUNDED_MAX / scale) {
            return ErrorCode.OVER_BOUND.value();
        }
        long scaledResult = unscaled * scale;
        return scaledResult == 0 ? ErrorCode.NEGATIVE_OR_ZERO.value() : scaledResult;
    }

    private static int countDigits(int value) {
        int digits = 1;
        for (int rest = value / 10; rest > 0; rest /= 10) {
            digits++;
        }
        return digits;
    }

    /**
     * Writes value as exactly the given number of digits, from the right, so short values get leading zeros.
     */
    private static int writeDigits(int value, int digits, byte[] out, int off) {
        int rest = value;
        for (int i = off + digits - 1; i >= off; i--) {
            out[i] = (byte) ('0' + rest % 10);
            rest /= 10;
        }
        return digits;
    }
}
