package com.example.echo;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;

public class EchoApplet extends Applet {
    private static final byte INS_ECHO = (byte) 0x10;
    private static final byte INS_BUFFER_LENGTH = (byte) 0x20;

    // ふつうのAPDUのデータは、最大255バイト
    private static final short MAX_DATA = 255;

    private final byte[] data;

    private EchoApplet() {
        // 一時的なデータなので、トランジェント配列（RAM）に置く
        // アプレットの選択が外れると、中身は0に戻る
        data = JCSystem.makeTransientByteArray(MAX_DATA, JCSystem.CLEAR_ON_DESELECT);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new EchoApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_ECHO:
                echo(apdu);
                break;
            case INS_BUFFER_LENGTH:
                // APDUバッファの長さを2バイトにして、APDUバッファの先頭に書いて返す
                Util.setShort(buf, (short) 0, (short) buf.length);
                apdu.setOutgoingAndSend((short) 0, (short) 2);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void echo(APDU apdu) {
        byte[] buf = apdu.getBuffer();

        // データを受け取る。戻り値は、APDUバッファに入ったバイト数
        short received = apdu.setIncomingAndReceive();
        // データが入っている位置（ふつうのAPDUでは5）
        short offset = apdu.getOffsetCdata();

        // 受け取ったデータを、dataにためていく
        short total = 0;
        while (received > 0) {
            Util.arrayCopyNonAtomic(buf, offset, data, total, received);
            total += received;
            // APDUバッファに入りきらなかった続きを受け取る
            // offsetの位置に上書きされるため、先にdataへコピーしておく
            // 受け取りきると0が返り、ループが終わる
            received = apdu.receiveBytes(offset);
        }

        // dataにためたデータを、そのまま返す
        apdu.setOutgoing();                          // 応答データを返すことを伝える
        apdu.setOutgoingLength(total);               // 返す長さを伝える
        apdu.sendBytesLong(data, (short) 0, total);  // APDUバッファ以外の配列から送る
    }
}
