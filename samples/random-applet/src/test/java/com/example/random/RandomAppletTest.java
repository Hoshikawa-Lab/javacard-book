package com.example.random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class RandomAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x06, 0x00};

    private Simulator sim;

    @Before
    public void setUp() {
        sim = new Simulator();
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, RandomApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
    }

    @Test
    public void differentEachTime() {
        String first = send(new byte[] {0x00, 0x10, 0x10, 0x00, 0x10});
        String second = send(new byte[] {0x00, 0x10, 0x10, 0x00, 0x10});
        // 16バイトの乱数とステータスワード
        assertEquals(16 * 3 + 5, first.length());
        assertNotEquals(first, second);
    }

    @Test
    public void zeroLength() {
        assertEquals("6A 86", send(new byte[] {0x00, 0x10, 0x00, 0x00}));
    }

    private String send(byte[] command) {
        String response = hex(sim.transmitCommand(command));
        System.out.println(">> " + hex(command));
        System.out.println("<< " + response);
        return response;
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
