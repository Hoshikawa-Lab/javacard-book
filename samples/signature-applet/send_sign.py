"""署名を作るアプレットから公開鍵と署名を受け取り、PCで署名を確かめる。

署名を確かめるには、Pythonのcryptographyを使う（pip install cryptography）。
"""

import sys

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import ec
from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x0A, 0x00]


def transmit(connection, label: str, command: list[int]) -> list[int]:
    print(f">> {toHexString(command):<44} ← {label}")
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x6C:
        # Leが違うときは、カードが示した長さで送り直す
        print(f"<< {sw1:02X} {sw2:02X}")
        command = command[:-1] + [sw2]
        print(f">> {toHexString(command):<44} ← Leを{sw2:02X}にして送り直す")
        data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        print(f"<< {sw1:02X} {sw2:02X}")
        command = [0x00, 0xC0, 0x00, 0x00, sw2]
        print(f">> {toHexString(command):<44} ← GET RESPONSE")
        data, sw1, sw2 = connection.transmit(command)
    print(f"<< {toHexString(data + [sw1, sw2])}")
    return data


def check(public_key, sig: bytes, message: bytes) -> None:
    try:
        public_key.verify(sig, message, ec.ECDSA(hashes.SHA256()))
        print(f"「{message.decode()}」の署名として確かめられました")
    except InvalidSignature:
        print(f"「{message.decode()}」の署名としては確かめられません")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])

    print("--- 公開鍵を受け取る ---")
    point = transmit(connection, "INS 10：公開鍵を求める", [0x00, 0x10, 0x00, 0x00, 0x41])
    public_key = ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), bytes(point))

    print("--- 署名を受け取る ---")
    message = b"Hello, Java Card!"
    sig = transmit(connection, "INS 20：データに署名させる", [0x00, 0x20, 0x00, 0x00, len(message)] + list(message) + [0x00])

    print("--- PCで署名を確かめる ---")
    check(public_key, bytes(sig), message)
    check(public_key, bytes(sig), b"Hello, Java Card?")


if __name__ == "__main__":
    main()
