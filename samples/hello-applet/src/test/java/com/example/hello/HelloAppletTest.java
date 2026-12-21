package com.example.hello;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Test;

public class HelloAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x01, 0x00};

    @Test
    public void hello() {
        Simulator sim = new Simulator();

        // アプレットをインストールする
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, HelloApplet.class, params, (short) 0, (byte) params.length);

        // アプレットを選ぶ
        byte[] selectResponse = sim.selectAppletWithResult(aid);
        System.out.println("SELECT  << " + hex(selectResponse));
        assertEquals("90 00", hex(selectResponse));

        // INS 01 を送る
        byte[] command = {0x00, 0x01, 0x00, 0x00, 0x00};
        byte[] response = sim.transmitCommand(command);
        System.out.println(">> " + hex(command));
        System.out.println("<< " + hex(response));
        System.out.println(new String(response, 0, response.length - 2));
        assertEquals("48 65 6C 6C 6F 2C 20 57 6F 72 6C 64 21 90 00", hex(response));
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
