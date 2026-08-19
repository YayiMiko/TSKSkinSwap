package io.github.yayimiko.tskskinswap.updater;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.junit.Test;

public final class StreamsTest {
    @Test
    public void copiesWithinLimit() throws Exception {
        byte[] input = new byte[] {1, 2, 3, 4};
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        assertEquals(4, Streams.copyLimited(
                new ByteArrayInputStream(input), output, input.length));
        assertArrayEquals(input, output.toByteArray());
    }

    @Test
    public void rejectsInputLargerThanLimit() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        assertThrows(IOException.class, () -> Streams.copyLimited(
                new ByteArrayInputStream(new byte[] {1, 2, 3}), output, 2));
    }
}
