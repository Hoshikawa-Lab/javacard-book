"""ハッシュを返すアプレットに、データを送ってSHA-256を計算させる。

カードが返した値を、Pythonのhashlibで計算した値と比べる。
"""

import hashlib
import sys

from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x07, 0x00]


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


def compare(card: list[int], data: bytes) -> None:
    expected = hashlib.sha256(data).digest()
    print("hashlibの値:")
    print(f"   {toHexString(list(expected))}")
    print("一致しました" if bytes(card) == expected else "一致しません")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])

    print("--- 「abc」のハッシュ ---")
    abc = b"abc"
    card = transmit(connection, "INS 10：abcのハッシュを求める", [0x00, 0x10, 0x00, 0x00, len(abc)] + list(abc) + [0x00])
    compare(card, abc)

    print("--- 600バイトのデータのハッシュ ---")
    data = bytes(i & 0xFF for i in range(600))
    transmit(connection, "INS 20：1〜200バイト目を足す", [0x00, 0x20, 0x00, 0x00, 200] + list(data[0:200]))
    transmit(connection, "INS 20：201〜400バイト目を足す", [0x00, 0x20, 0x00, 0x00, 200] + list(data[200:400]))
    card = transmit(connection, "INS 30：残りを足してハッシュを求める", [0x00, 0x30, 0x00, 0x00, 200] + list(data[400:600]) + [0x00])
    compare(card, data)


if __name__ == "__main__":
    main()
