package com.example.pointcard;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Test;

public class PointCardAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x01, 0x01};

    private final Simulator sim = new Simulator();

    @Test
    public void pointCard() {
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, PointCardApplet.class, params, (short) 0, (byte) params.length);

        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
        assertEquals("90 00", send(0x00, 0x10, 0x00, 0x00, 0x01, 0x64));   // 100ポイント足す
        assertEquals("90 00", send(0x00, 0x20, 0x00, 0x00, 0x01, 0x1E));   // 30ポイント使う
        assertEquals("00 46 90 00", send(0x00, 0x30, 0x00, 0x00, 0x02));   // 残高を見る
        assertEquals("69 85", send(0x00, 0x20, 0x00, 0x00, 0x01, 0xC8));   // 200ポイント使う
        assertEquals("6D 00", send(0x00, 0x77, 0x00, 0x00));               // 対応していないINS
    }

    private String send(int... apdu) {
        byte[] command = new byte[apdu.length];
        for (int i = 0; i < apdu.length; i++) {
            command[i] = (byte) apdu[i];
        }
        String response = hex(sim.transmitCommand(command));
        System.out.println(">> " + hex(command) + "  << " + response);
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
