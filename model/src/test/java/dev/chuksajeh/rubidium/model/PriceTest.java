package dev.chuksajeh.rubidium.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PriceTest {


    public static final int PARSE_EXPECTED = 1012500;
    public static final int REJECTED_EXPECTED = -1;

    @Test
    void parseNoOffset() {
        String data = "101.25";
        String[] splitData = data.split("\\|");
        String inputData = splitData[0].trim();
        byte[] bytes = inputData.getBytes();
        long result = Price.parse(bytes, 0, bytes.length);
        assertEquals(PARSE_EXPECTED, result);
    }


}
