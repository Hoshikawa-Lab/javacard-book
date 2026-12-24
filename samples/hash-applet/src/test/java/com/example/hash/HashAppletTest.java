package com.example.hash;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import java.security.MessageDigest;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class HashAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x07, 0x00};

    private Simulator sim;

    @Before
    public void setUp() {
        sim = new Simulator();
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, HashApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
    }

    @Test
    public void hashAbc() throws Exception {
        byte[] response = sim.transmitCommand(new byte[] {0x00, 0x10, 0x00, 0x00, 0x03, 'a', 'b', 'c', 0x00});
        assertEquals(hex(sha256("abc".getBytes("US-ASCII"))) + " 90 00", hex(response));
    }

    @Test
    public void hashLongData() throws Exception {
        // 600バイトのデータを、200バイトずつ3回に分けて送る
        byte[] data = new byte[600];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) i;
        }
        assertEquals("90 00", hex(sim.transmitCommand(command(0x20, data, 0))));
        assertEquals("90 00", hex(sim.transmitCommand(command(0x20, data, 200))));
        byte[] response = sim.transmitCommand(command(0x30, data, 400));
        assertEquals(hex(sha256(data)) + " 90 00", hex(response));
    }

    private static byte[] command(int ins, byte[] data, int offset) {
        byte[] c = new byte[5 + 200 + 1];
        c[1] = (byte) ins;
        c[4] = (byte) 200;
        System.arraycopy(data, offset, c, 5, 200);
        return c;
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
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
