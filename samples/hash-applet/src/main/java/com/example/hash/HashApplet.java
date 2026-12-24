package com.example.hash;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.MessageDigest;

public class HashApplet extends Applet {
    private static final byte INS_HASH = (byte) 0x10;    // データのハッシュを1回で計算する
    private static final byte INS_UPDATE = (byte) 0x20;  // データを足していく
    private static final byte INS_FINAL = (byte) 0x30;   // 最後のデータを足して、ハッシュを返す

    private final MessageDigest sha256;

    private HashApplet() {
        // ハッシュを計算するオブジェクトは、インストールのときに1回だけ作る
        sha256 = MessageDigest.getInstance(MessageDigest.ALG_SHA_256, false);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new HashApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_HASH:
                // 途中まで足したデータがあれば、捨ててから計算する
                sha256.reset();
                sendHash(apdu);
                break;
            case INS_UPDATE:
                short length = apdu.setIncomingAndReceive();
                sha256.update(buf, apdu.getOffsetCdata(), length);
                break;
            case INS_FINAL:
                sendHash(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sendHash(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // 受け取ったデータを足してハッシュを計算し、APDUバッファの先頭に書く
        short hashLength = sha256.doFinal(buf, apdu.getOffsetCdata(), length, buf, (short) 0);
        apdu.setOutgoingAndSend((short) 0, hashLength);
    }
}
