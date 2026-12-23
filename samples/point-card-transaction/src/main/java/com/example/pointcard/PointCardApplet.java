package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

public class PointCardApplet extends Applet {
    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_USE = (byte) 0x20;
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final short MAX_BALANCE = 10000;

    // usePointsの動きを、P1とP2で切り替える（試すためだけのもの）
    private static final byte P1_FAIL = (byte) 0x01;            // 途中でわざと失敗する
    private static final byte P2_NO_TRANSACTION = (byte) 0x01;  // トランザクションを使わない

    private short balance;   // 残高
    private short useCount;  // ポイントを使った回数（利用履歴）

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_ADD:
                addPoints(apdu);
                break;
            case INS_USE:
                usePoints(apdu);
                break;
            case INS_BALANCE:
                // 残高と、使った回数を2バイトずつ返す
                Util.setShort(buf, (short) 0, balance);
                Util.setShort(buf, (short) 2, useCount);
                apdu.setOutgoingAndSend((short) 0, (short) 4);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void addPoints(APDU apdu) {
        short points = readPoints(apdu);
        if (points > (short) (MAX_BALANCE - balance)) {
            ISOException.throwIt(ISO7816.SW_WRONG_DATA);
        }
        balance += points;
    }

    private void usePoints(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        boolean fail = buf[ISO7816.OFFSET_P1] == P1_FAIL;
        boolean useTransaction = buf[ISO7816.OFFSET_P2] != P2_NO_TRANSACTION;

        short points = readPoints(apdu);
        if (points > balance) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }

        if (useTransaction) {
            JCSystem.beginTransaction();
        }

        balance -= points;   // 1つ目の書き込み：残高を減らす

        if (fail) {
            // 1つ目と2つ目の書き込みの間で、わざと失敗する
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }

        useCount++;          // 2つ目の書き込み：利用履歴を増やす

        if (useTransaction) {
            JCSystem.commitTransaction();
        }
    }

    private short readPoints(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        if (apdu.setIncomingAndReceive() != 1) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        return (short) (buf[ISO7816.OFFSET_CDATA] & 0xFF);
    }
}
