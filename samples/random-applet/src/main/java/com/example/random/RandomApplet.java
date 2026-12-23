package com.example.random;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.RandomData;

public class RandomApplet extends Applet {
    private static final byte INS_RANDOM = (byte) 0x10;

    private final RandomData random;

    private RandomApplet() {
        // 乱数を作るオブジェクトは、インストールのときに1回だけ作る
        random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new RandomApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_RANDOM:
                sendRandom(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sendRandom(APDU apdu) {
        byte[] buf = apdu.getBuffer();

        // 返す乱数の長さは、P1で受け取る（1〜255バイト）
        short length = (short) (buf[ISO7816.OFFSET_P1] & 0xFF);
        // 長さが0だとgenerateDataで例外が起きて6F 00になるため、先に確かめる
        if (length == 0) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }

        // APDUバッファに乱数を書いて、そのまま返す
        random.generateData(buf, (short) 0, length);
        apdu.setOutgoing();
        apdu.setOutgoingLength(length);
        apdu.sendBytes((short) 0, length);
    }
}
