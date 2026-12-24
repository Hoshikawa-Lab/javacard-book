"""AESで暗号化と復号をするアプレットに、NIST SP 800-38Aの例の値を送る。

カードが返した暗号文と平文を、資料に書かれた値と比べる。
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x08, 0x00]

# NIST SP 800-38A F.2.1 CBC-AES128.Encrypt の値（ブロック1と2）
KEY = toBytes("2b7e151628aed2a6abf7158809cf4f3c")
IV = toBytes("000102030405060708090a0b0c0d0e0f")
PLAINTEXT = toBytes("6bc1bee22e409f96e93d7e117393172a" "ae2d8a571e03ac9c9eb76fac45af8e51")
CIPHERTEXT = toBytes("7649abac8119b246cee98e9b12e9197d" "5086cb9b507219ee95db113a917678b2")


def short_hex(data: list[int]) -> str:
    # 長いときは、先頭の8バイトと最後の4バイトだけを表示する
    if len(data) <= 16:
        return toHexString(data)
    return f"{toHexString(data[:8])} … {toHexString(data[-4:])}（{len(data)}バイト）"


def transmit(connection, label: str, command: list[int]) -> list[int]:
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        print(f">> {short_hex(command):<46} ← {label}")
        print(f"<< {sw1:02X} {sw2:02X}")
        command = [0x00, 0xC0, 0x00, 0x00, sw2]
        label = "GET RESPONSE"
        data, sw1, sw2 = connection.transmit(command)
    print(f">> {short_hex(command):<46} ← {label}")
    # 応答は、比べやすいように全部表示する
    print(f"<< {toHexString(data + [sw1, sw2])}")
    return data


def compare(card: list[int], expected: list[int], name: str) -> None:
    print(f"資料の{name}:")
    print(f"   {toHexString(expected)}")
    print("一致しました" if card == expected else "一致しません")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])
    transmit(connection, "INS 10：鍵を設定する", [0x00, 0x10, 0x00, 0x00, len(KEY)] + KEY)

    data = IV + PLAINTEXT
    card = transmit(connection, "INS 20：IVと平文を送って暗号化する", [0x00, 0x20, 0x00, 0x00, len(data)] + data + [0x00])
    compare(card, CIPHERTEXT, "暗号文")

    data = IV + CIPHERTEXT
    card = transmit(connection, "INS 30：IVと暗号文を送って復号する", [0x00, 0x30, 0x00, 0x00, len(data)] + data + [0x00])
    compare(card, PLAINTEXT, "平文")


if __name__ == "__main__":
    main()
