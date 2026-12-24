package com.example.aes;

import static org.junit.Assert.assertEquals;

import com.licel.jcardsim.base.Simulator;
import javacard.framework.AID;
import org.junit.Before;
import org.junit.Test;

public class AesAppletTest {
    private static final byte[] AID_BYTES = {(byte) 0xF0, 0x00, 0x00, 0x00, 0x08, 0x00};

    // NIST SP 800-38A F.2.1 CBC-AES128.Encrypt の値
    private static final String KEY = "2B 7E 15 16 28 AE D2 A6 AB F7 15 88 09 CF 4F 3C";
    private static final String IV = "00 01 02 03 04 05 06 07 08 09 0A 0B 0C 0D 0E 0F";
    private static final String PLAINTEXT =
            "6B C1 BE E2 2E 40 9F 96 E9 3D 7E 11 73 93 17 2A "
            + "AE 2D 8A 57 1E 03 AC 9C 9E B7 6F AC 45 AF 8E 51";
    private static final String CIPHERTEXT =
            "76 49 AB AC 81 19 B2 46 CE E9 8E 9B 12 E9 19 7D "
            + "50 86 CB 9B 50 72 19 EE 95 DB 11 3A 91 76 78 B2";

    private Simulator sim;

    @Before
    public void setUp() {
        sim = new Simulator();
        AID aid = new AID(AID_BYTES, (short) 0, (byte) AID_BYTES.length);
        byte[] params = new byte[AID_BYTES.length + 1];
        params[0] = (byte) AID_BYTES.length;
        System.arraycopy(AID_BYTES, 0, params, 1, AID_BYTES.length);
        sim.installApplet(aid, AesApplet.class, params, (short) 0, (byte) params.length);
        assertEquals("90 00", hex(sim.selectAppletWithResult(aid)));
    }

    @Test
    public void encryptAndDecrypt() {
        assertEquals("90 00", send("00 10 00 00 10 " + KEY));
        assertEquals(CIPHERTEXT + " 90 00", send("00 20 00 00 30 " + IV + " " + PLAINTEXT + " 00"));
        assertEquals(PLAINTEXT + " 90 00", send("00 30 00 00 30 " + IV + " " + CIPHERTEXT + " 00"));
    }

    @Test
    public void errors() {
        // 鍵を設定する前
        assertEquals("69 85", send("00 20 00 00 20 " + IV + " " + PLAINTEXT.substring(0, 47) + " 00"));
        assertEquals("90 00", send("00 10 00 00 10 " + KEY));
        // データが16バイトの倍数でない
        assertEquals("67 00", send("00 20 00 00 11 " + IV + " 00 00"));
    }

    private String send(String apdu) {
        String[] parts = apdu.trim().split(" ");
        byte[] command = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            command[i] = (byte) Integer.parseInt(parts[i], 16);
        }
        return hex(sim.transmitCommand(command));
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
