package dev.chuksajeh.rubidium.model;

public final class Price {
    public static final long SCALE = 10_000L;
    private static final int SCALE_DIGITS = 4;
    private static final int[] SCALE_TABLE = {1, 10, 100, 1000, 10000};

    private Price() {
    }

    /**
     * Reads text bytes from a buffer and a returns a long - the scaled price,
     * or a negative reject code
     **/
    public static long parse(byte[] buf, int off, int len) {
        // no data to read even if buffer is not empty.
        if (len == 0 && off == 0) {
            return -1;
        }
        // empty buffer so no data to parse.
        if (buf == null || buf.length == 0) {
            return -1;
        }

        if(off+len > buf.length) {
            return -1;
        }

        if (off< 0 || len < 0) {
            return -1;
        }

        long result = 0;
        int decimals = 0;
        boolean decimalFound = false;
        for (int i = off; i < off + len; i++) {
            if (buf[i] >= '0' && buf[i] <= '9') {
                int digit = buf[i] - '0';
                result = result * 10 + digit;
            }else if (buf[i] == '.') {
                decimalFound = true;
                continue;
            }
            if (decimalFound) {
                decimals++;
            }
        }
        if (decimals > SCALE_DIGITS) {
            return -1;
        }
        //we need to scale pad depending on number of decimals. e.g 100 = no decimals needs 4 for 1000000.
        int requiredPad = SCALE_DIGITS - decimals;
        return result * SCALE_TABLE[requiredPad];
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
