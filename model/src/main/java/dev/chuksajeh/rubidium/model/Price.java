package dev.chuksajeh.rubidium.model;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;

public final class Price {
    private static final int SCALE_DIGITS = 4;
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

        long result = 0;
        int decimals = 0;
        boolean decimalFound = false;
        for (int i = off; i < off + len; i++) {
            if (buf[i] == '-') {
                return i == off ? ErrorCode.NEGATIVE_OR_ZERO.value() : ErrorCode.JUNK.value();
            }
            boolean isDigit = buf[i] >= '0' && buf[i] <= '9';
            if (isDigit) {
                if (decimals == SCALE_DIGITS) {
                    return ErrorCode.TOO_MANY_DECIMALS.value();
                }
                int digit = buf[i] - '0';
                if (!(result > (BOUNDED_MAX - digit) / 10)) {
                    result = result * 10 + digit;
                } else {
                    return ErrorCode.OVER_BOUND.value();
                }

            } else if (buf[i] == '.' && !decimalFound) {
                decimalFound = true;
                continue;
            } else {
                return ErrorCode.JUNK.value();
            }
            if (decimalFound) {
                decimals++;
            }
        }
        //we need to scale pad depending on number of decimals. e.g. 100 = no decimals needs 4 for 1000000.
        int requiredPad = SCALE_DIGITS - decimals;
        long scaledResult = Math.multiplyExact(result, SCALE_TABLE[requiredPad]);
        if (scaledResult > BOUNDED_MAX) {
            return ErrorCode.OVER_BOUND.value();
        }
        return scaledResult == 0 ? ErrorCode.NEGATIVE_OR_ZERO.value() : scaledResult;
    }

    /**
     * Takes a long and writes text bytes into the shared buffer returning how many
     * were written.
     *
     */
    public static int format(long scaled, byte[] out, int off) { /* you */
        return 0;
    }
}
