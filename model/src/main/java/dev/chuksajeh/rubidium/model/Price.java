package dev.chuksajeh.rubidium.model;

import dev.chuksajeh.rubidium.model.enums.ErrorCode;

public final class Price {
    private static final int SCALE_DIGITS = 4;
    private static final int[] SCALE_TABLE = {1, 10, 100, 1000, 10000};
    public static final int REJECT_CODE = -1;
    public static final long BOUNDED_MAX = 1_000_000_000L;

    private Price() {
    }

    /**
     * Reads text bytes from a buffer and a returns a long - the scaled price,
     * or a negative reject code
     **/
    public static long parse(byte[] buf, int off, int len) {
        // no data to read even if buffer is not empty.
        if (len == 0 && off == 0) {
            return REJECT_CODE;
        }
        // empty buffer so no data to parse.
        if (buf == null || buf.length == 0) {
            return REJECT_CODE;
        }

        if (off + len > buf.length) {
            return REJECT_CODE;
        }

        if (off < 0 || len < 0) {
            return REJECT_CODE;
        }

        long result = 0;
        int decimals = 0;
        boolean decimalFound = false;
        for (int i = off; i < off + len; i++) {
            if (buf[i] == '-') {
                return ErrorCode.NEGATIVE_OR_ZERO.getValue();
            }
            boolean isDigit = buf[i] >= '0' && buf[i] <= '9';
            boolean isLetter = buf[i] >= 'a' && buf[i] <= 'z';
            if (isDigit && !isLetter) {
                int digit = buf[i] - '0';
                if (!(result > (BOUNDED_MAX - digit) / 10)) {
                    result = result * 10 + digit;
                } else {
                    return REJECT_CODE;
                }

            } else if (buf[i] == '.' && !decimalFound) {
                decimalFound = true;
                continue;
            } else if (buf[i] == '.' && decimalFound) { // we must have
                return REJECT_CODE;
            } else {
                return REJECT_CODE;
            }
            if (decimalFound) {
                decimals++;
            }
        }
        if (decimals > SCALE_DIGITS) {
            return REJECT_CODE;
        }
        //we need to scale pad depending on number of decimals. e.g. 100 = no decimals needs 4 for 1000000.

        int requiredPad = SCALE_DIGITS - decimals;
        long scaledResult = Math.multiplyExact(result, SCALE_TABLE[requiredPad]);
        if (scaledResult > BOUNDED_MAX) {
            return REJECT_CODE;
        }
        return scaledResult == 0 ? REJECT_CODE : scaledResult;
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
