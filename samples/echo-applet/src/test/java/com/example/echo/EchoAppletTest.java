package com.example.echo;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class EchoAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x02, 0x00};

    private Simulator sim;

    @Before
    public void setUp() {
        sim = new Simulator();
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, EchoApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
    }

    @Test
    public void bufferLength() {
        byte[] response = sim.transmitCommand(new byte[] {0x00, 0x20, 0x00, 0x00, 0x02});
        System.out.println("APDUバッファの長さ << " + hex(response));
    }

    @Test
    public void echoShort() {
        byte[] command = {0x00, 0x10, 0x00, 0x00, 0x03, 0x01, 0x02, 0x03, 0x00};
        byte[] response = sim.transmitCommand(command);
        System.out.println(">> " + hex(command));
        System.out.println("<< " + hex(response));
        assertEquals("01 02 03 90 00", hex(response));
    }

    @Test
    public void echoLong() {
        int length = 200;
        byte[] command = new byte[5 + length + 1];
        command[1] = 0x10;
        command[4] = (byte) length;
        for (int i = 0; i < length; i++) {
            command[5 + i] = (byte) i;
        }
        byte[] response = sim.transmitCommand(command);
        System.out.println("200バイト << 長さ " + (response.length - 2) + "、最後 "
                + hex(new byte[] {response[response.length - 3], response[response.length - 2], response[response.length - 1]}));
        assertEquals(length + 2, response.length);
        for (int i = 0; i < length; i++) {
            assertEquals((byte) i, response[i]);
        }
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
