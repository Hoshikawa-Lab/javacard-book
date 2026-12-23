package com.example.pointcard;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class PointCardAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x03, 0x00};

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

        // 100ポイントを足しておく
        send("100ポイントを足す", new byte[] {0x00, 0x10, 0x00, 0x00, 0x01, 0x64});
    }

    @Test
    public void withoutTransaction() {
        System.out.println("--- トランザクションを使わない ---");
        send("30ポイントを使う（途中で失敗する）", new byte[] {0x00, 0x20, 0x01, 0x01, 0x01, 0x1E});
        String balance = send("残高と使った回数を読む", new byte[] {0x00, 0x30, 0x00, 0x00, 0x04});
        // 残高だけが減り、使った回数は増えていない
        assertEquals("00 46 00 00 90 00", balance);
    }

    // トランザクションを使うときのテストは、ここには入れていない。
    // jCardSim 2.2.2は、トランザクションの書き込みを元に戻さないため。
    // 開発用カードで、send_transaction.pyを使って確かめる。

    @Test
    public void success() {
        System.out.println("--- 失敗しないとき ---");
        send("30ポイントを使う", new byte[] {0x00, 0x20, 0x00, 0x00, 0x01, 0x1E});
        String balance = send("残高と使った回数を読む", new byte[] {0x00, 0x30, 0x00, 0x00, 0x04});
        assertEquals("00 46 00 01 90 00", balance);
    }

    private String send(String label, byte[] command) {
        String response = hex(sim.transmitCommand(command));
        System.out.println(label);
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
