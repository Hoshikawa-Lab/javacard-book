"""ステータスワードを確かめるために、ポイントカードにAPDUを送る。

CLA、P1・P2、INS、データの長さが正しくないコマンドを送り、
どのステータスワードが返るかを表示する。
"""

import sys

from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x05, 0x00]


def transmit(connection, label: str, command: list[int]) -> None:
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        data, sw1, sw2 = connection.transmit([0x00, 0xC0, 0x00, 0x00, sw2])
    print(f">> {toHexString(command):<44} ← {label}")
    print(f"<< {toHexString(data + [sw1, sw2])}")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    nickname_4 = list(b"ABCD")
    nickname_9 = list(b"ABCDEFGHI")

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])
    transmit(connection, "残高を読む", [0x00, 0x30, 0x00, 0x00, 0x02])
    transmit(connection, "CLAを80にする", [0x80, 0x30, 0x00, 0x00, 0x02])
    transmit(connection, "P1を01にする", [0x00, 0x30, 0x01, 0x00, 0x02])
    transmit(connection, "対応していないINS", [0x00, 0x77, 0x00, 0x00])
    transmit(connection, "4バイトのニックネーム", [0x00, 0x50, 0x00, 0x00, 4] + nickname_4)
    transmit(connection, "9バイトのニックネーム", [0x00, 0x50, 0x00, 0x00, 9] + nickname_9)


if __name__ == "__main__":
    main()
