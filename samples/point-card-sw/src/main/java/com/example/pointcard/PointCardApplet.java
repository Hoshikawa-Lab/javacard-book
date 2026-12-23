package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.OwnerPIN;
import javacard.framework.Util;

public class PointCardApplet extends Applet {
    private static final byte CLA = (byte) 0x00;

    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_VERIFY = (byte) 0x20;
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final byte INS_USE = (byte) 0x40;
    private static final byte INS_SET_NICKNAME = (byte) 0x50;
    private static final short MAX_BALANCE = 10000;
    private static final short MAX_NICKNAME = 8;  // ニックネームの最大の長さ（バイト）

    private static final byte PIN_TRY_LIMIT = 3;
    private static final byte PIN_MAX_SIZE = 8;
    private static final byte[] DEFAULT_PIN = {0x31, 0x32, 0x33, 0x34};
    private static final short SW_PIN_BLOCKED = (short) 0x6983;

    private final OwnerPIN pin;
    private short balance;
    private final byte[] nickname = new byte[MAX_NICKNAME];
    private short nicknameLength;

    private PointCardApplet() {
        pin = new OwnerPIN(PIN_TRY_LIMIT, PIN_MAX_SIZE);
        pin.update(DEFAULT_PIN, (short) 0, (byte) DEFAULT_PIN.length);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void deselect() {
        pin.reset();
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();

        // このアプレットはCLA 00だけを受け付けるため、CLAを確かめる
        if (buf[ISO7816.OFFSET_CLA] != CLA) {
            ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
        }
        // このアプレットのコマンドは、どれもP1・P2が00なので、P1・P2を確かめる
        if (buf[ISO7816.OFFSET_P1] != 0 || buf[ISO7816.OFFSET_P2] != 0) {
            ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        }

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
            case INS_SET_NICKNAME:
                setNickname(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void verify(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();
        if (pin.getTriesRemaining() == 0) {
            ISOException.throwIt(SW_PIN_BLOCKED);
        }
        if (!pin.check(buf, apdu.getOffsetCdata(), (byte) length)) {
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
        if (!pin.isValidated()) {
            ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
        }
        short points = readPoints(apdu);
        if (points > balance) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        balance -= points;
    }

    private void setNickname(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // 9バイト以上のときにコピーで例外が起きて6F 00にならないように、長さを確かめる
        if (length == 0 || length > MAX_NICKNAME) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        // ニックネームと長さを、まとめて書き込む
        JCSystem.beginTransaction();
        Util.arrayCopy(buf, apdu.getOffsetCdata(), nickname, (short) 0, length);
        nicknameLength = length;
        JCSystem.commitTransaction();
    }

    private short readPoints(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        if (apdu.setIncomingAndReceive() != 1) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        return (short) (buf[ISO7816.OFFSET_CDATA] & 0xFF);
    }
}
