package com.example.pointcard;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class PointCardAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x05, 0x00};

    private Simulator sim;

    @Before
    public void setUp() {
        sim = new Simulator();
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, PointCardApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
    }

    @Test
    public void claAndP1P2() {
        assertEquals("90 00", send("残高を読む", new byte[] {0x00, 0x30, 0x00, 0x00, 0x02}).substring(6));
        assertEquals("6E 00", send("CLAを80にする", new byte[] {(byte) 0x80, 0x30, 0x00, 0x00, 0x02}));
        assertEquals("6A 86", send("P1を01にする", new byte[] {0x00, 0x30, 0x01, 0x00, 0x02}));
        assertEquals("6D 00", send("対応していないINS", new byte[] {0x00, 0x77, 0x00, 0x00}));
    }

    @Test
    public void nickname() {
        assertEquals("90 00", send("4バイトのニックネーム",
                new byte[] {0x00, 0x50, 0x00, 0x00, 0x04, 0x41, 0x42, 0x43, 0x44}));
        assertEquals("67 00", send("9バイトのニックネーム",
                new byte[] {0x00, 0x50, 0x00, 0x00, 0x09, 0x41, 0x42, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49}));
    }

    private String send(String label, byte[] command) {
        String response = hex(sim.transmitCommand(command));
        System.out.println(">> " + hex(command) + "  ← " + label);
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
