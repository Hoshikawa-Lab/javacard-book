package com.example.signature;

import javacard.framework.APDU;
import javacard.framework.Applet;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.ECKey;
import javacard.security.ECPublicKey;
import javacard.security.KeyBuilder;
import javacard.security.KeyPair;
import javacard.security.Signature;

public class SignatureApplet extends Applet {
    private static final byte INS_GET_PUBLIC_KEY = (byte) 0x10;  // 公開鍵を返す
    private static final byte INS_SIGN = (byte) 0x20;            // 送ったデータに署名する

    private static final short MAX_SIGNATURE = 72;  // ECDSA P-256の署名の最大の長さ

    private final KeyPair keyPair;
    private final Signature signature;
    private final byte[] signatureBuffer;

    private SignatureApplet() {
        keyPair = new KeyPair(KeyPair.ALG_EC_FP, KeyBuilder.LENGTH_EC_FP_256);
        // 曲線のパラメーターを設定しないとgenKeyPairで例外が起きるため、P-256の値を入れる
        P256.setCurve((ECKey) keyPair.getPublic());
        P256.setCurve((ECKey) keyPair.getPrivate());
        // 鍵ペアはインストールのときに1回だけ作り、秘密鍵はカードの外に出さない
        keyPair.genKeyPair();

        signature = Signature.getInstance(Signature.ALG_ECDSA_SHA_256, false);
        signature.init(keyPair.getPrivate(), Signature.MODE_SIGN);
        signatureBuffer = JCSystem.makeTransientByteArray(MAX_SIGNATURE, JCSystem.CLEAR_ON_DESELECT);
    }

    public static void install(byte[] bArray, short bOffset, byte bLength) {
        new SignatureApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
    }

    public void process(APDU apdu) {
        if (selectingApplet()) {
            return;
        }

        byte[] buf = apdu.getBuffer();
        switch (buf[ISO7816.OFFSET_INS]) {
            case INS_GET_PUBLIC_KEY:
                // 公開鍵（04 + X + Yの65バイト）をAPDUバッファに書いて返す
                short length = ((ECPublicKey) keyPair.getPublic()).getW(buf, (short) 0);
                apdu.setOutgoingAndSend((short) 0, length);
                break;
            case INS_SIGN:
                sign(apdu);
                break;
            default:
                ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
        }
    }

    private void sign(APDU apdu) {
        byte[] buf = apdu.getBuffer();
        short length = apdu.setIncomingAndReceive();

        // データのSHA-256を計算して署名し、署名の長さを受け取る
        short sigLength = signature.sign(buf, apdu.getOffsetCdata(), length, signatureBuffer, (short) 0);
        Util.arrayCopyNonAtomic(signatureBuffer, (short) 0, buf, (short) 0, sigLength);
        apdu.setOutgoingAndSend((short) 0, sigLength);
    }
}
