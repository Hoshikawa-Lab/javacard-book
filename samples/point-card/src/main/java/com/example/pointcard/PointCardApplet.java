package com.example.pointcard;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;

public class PointCardApplet extends Applet {
    private static final byte INS_ADD = (byte) 0x10;
    private static final byte INS_USE = (byte) 0x20;
    private static final byte INS_BALANCE = (byte) 0x30;
    private static final short MAX_BALANCE = 10000;

    private short balance;

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new PointCardApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public boolean select() {
        return true;
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
        case INS_ADD:
            addPoints(apdu);
            return;
        case INS_USE:
            usePoints(apdu);
            return;
        case INS_BALANCE:
            buf[0] = (byte) (balance >> 8);
            buf[1] = (byte) balance;
            apdu.setOutgoingAndSend((short) 0, (short) 2);
            return;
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
