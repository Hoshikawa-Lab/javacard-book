package com.example.aes;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.security.AESKey;
import javacard.security.KeyBuilder;
import javacardx.crypto.Cipher;

public class AesApplet extends Applet {
    private static final byte INS_SET_KEY = (byte) 0x10;  // 鍵を設定する
    private static final byte INS_ENCRYPT = (byte) 0x20;  // 暗号化する
    private static final byte INS_DECRYPT = (byte) 0x30;  // 復号する

    private static final short BLOCK = 16;

    private final AESKey key;
    private final Cipher cipher;

    private AesApplet() {
        // 鍵とCipherは、インストールのときに1回だけ作る
        key = (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_128, false);
        cipher = Cipher.getInstance(Cipher.ALG_AES_BLOCK_128_CBC_NOPAD, false);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new AesApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_SET_KEY:
                setKey(apdu);
                break;
            case INS_ENCRYPT:
                crypt(apdu, Cipher.MODE_ENCRYPT);
                break;
            case INS_DECRYPT:
                crypt(apdu, Cipher.MODE_DECRYPT);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void setKey(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();
        if (length != BLOCK) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }
        // 受け取った16バイトを、AES-128の鍵として設定する
        key.setKey(buf, apdu.getOffsetCdata());
    }

    private void crypt(APDU apdu, byte mode) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();
        short offset = apdu.getOffsetCdata();

        // 鍵を設定する前に使うとinitで例外が起きて6F 00になるため、先に確かめる
        if (!key.isInitialized()) {
            ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        }
        // データは「IV（16バイト）+ 16バイトの倍数のデータ」なので、長さを確かめる
        short dataLength = (short) (length - BLOCK);
        if (dataLength <= 0 || dataLength % BLOCK != 0) {
            ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        }

        // 先頭16バイトをIVにして、暗号化か復号かを決める
        cipher.init(key, mode, buf, offset, BLOCK);
        // IVのあとのデータを、同じ場所に上書きして計算する
        short dataOffset = (short) (offset + BLOCK);
        short outLength = cipher.doFinal(buf, dataOffset, dataLength, buf, dataOffset);
        apdu.setOutgoingAndSend(dataOffset, outLength);
    }
}
