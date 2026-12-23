package com.example.pointcard;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class PointCardAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x04, 0x00};

    private static final byte[] ADD_100 = {0x00, 0x10, 0x00, 0x00, 0x01, 0x64};
    private static final byte[] USE_30 = {0x00, 0x40, 0x00, 0x00, 0x01, 0x1E};
    private static final byte[] VERIFY_1234 = {0x00, 0x20, 0x00, 0x00, 0x04, 0x31, 0x32, 0x33, 0x34};
    private static final byte[] VERIFY_0000 = {0x00, 0x20, 0x00, 0x00, 0x04, 0x30, 0x30, 0x30, 0x30};

    private Simulator sim;
    private AID aid;

    @Before
    public void setUp() {
        sim = new Simulator();
        aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, PointCardApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
        assertEquals("90 00", send("100ポイントを足す", ADD_100));
    }

    @Test
    public void useNeedsPin() {
        System.out.println("--- PINを照合する前と後 ---");
        assertEquals("69 82", send("30ポイントを使う", USE_30));
        assertEquals("90 00", send("PIN 1234を照合する", VERIFY_1234));
        assertEquals("90 00", send("30ポイントを使う", USE_30));
    }

    @Test
    public void wrongPin() {
        System.out.println("--- PINを間違える ---");
        assertEquals("63 C2", send("PIN 0000を照合する", VERIFY_0000));
        assertEquals("63 C1", send("PIN 0000を照合する", VERIFY_0000));
        assertEquals("90 00", send("PIN 1234を照合する", VERIFY_1234));
        assertEquals("63 C2", send("PIN 0000を照合する", VERIFY_0000));
    }

    @Test
    public void blocked() {
        System.out.println("--- 回数を使い切る ---");
        assertEquals("63 C2", send("PIN 0000を照合する", VERIFY_0000));
        assertEquals("63 C1", send("PIN 0000を照合する", VERIFY_0000));
        assertEquals("63 C0", send("PIN 0000を照合する", VERIFY_0000));
        assertEquals("69 83", send("PIN 1234を照合する", VERIFY_1234));
        assertEquals("69 82", send("30ポイントを使う", USE_30));
    }

    @Test
    public void deselectResetsPin() {
        System.out.println("--- 選び直す ---");
        assertEquals("90 00", send("PIN 1234を照合する", VERIFY_1234));
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
        System.out.println("（アプレットを選び直した）");
        assertEquals("69 82", send("30ポイントを使う", USE_30));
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
