package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.OwnerPIN;
import javacard.framework.Util;

public class PointCardApplet extends Applet {
    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_VERIFY = (byte) 0x20;  // ISO 7816-4のVERIFYと同じINS
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final byte INS_USE = (byte) 0x40;     // VERIFYと重ならないように、20から40に変えた
    private static final short MAX_BALANCE = 10000;

    private static final byte PIN_TRY_LIMIT = 3;  // PINを間違えられる回数
    private static final byte PIN_MAX_SIZE = 8;   // PINの最大の長さ（バイト）
    // サンプルなので、PINの初期値をコードに書いている（「1234」）
    private static final byte[] DEFAULT_PIN = {0x31, 0x32, 0x33, 0x34};

    // Java Card 3.0.4のAPIには定数がないため、自分で決める（認証方法がブロックされている）
    private static final short SW_PIN_BLOCKED = (short) 0x6983;

    private final OwnerPIN pin;
    private short balance;

    private PointCardApplet() {
        pin = new OwnerPIN(PIN_TRY_LIMIT, PIN_MAX_SIZE);
        pin.update(DEFAULT_PIN, (short) 0, (byte) DEFAULT_PIN.length);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void deselect() {
        // 選択が外れたら、照合した状態を取り消す
        pin.reset();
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
            case INS_VERIFY:
                verify(apdu);
                break;
            case INS_BALANCE:
                Util.setShort(buf, (short) 0, balance);
                apdu.setOutgoingAndSend((short) 0, (short) 2);
                break;
            case INS_USE:
                usePoints(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void verify(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // 間違えられる回数を使い切っていたら、照合しない
        if (pin.getTriesRemaining() == 0) {
            ISOException.throwIt(SW_PIN_BLOCKED);
        }
        // 合っていれば照合済みになり、回数が3に戻る。違っていれば回数が1つ減る
        if (!pin.check(buf, apdu.getOffsetCdata(), (byte) length)) {
            // 63 CX（Xは残りの回数）を返す
            ISOException.throwIt((short) (0x63C0 | pin.getTriesRemaining()));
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
        // PINを照合していなければ、ポイントを使えない
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        short points = readPoints(apdu);
        if (points > balance) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        balance -= points;
    }

    private short readPoints(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        if (apdu.setIncomingAndReceive() != 1) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        return (short) (buf[ISO7816.OFFSET_CDATA] & 0xFF);
    }
}
