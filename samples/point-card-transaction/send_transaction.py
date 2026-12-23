"""ポイントカードのアプレットで、トランザクションのあり・なしを比べる。

usePoints（INS 20）を、途中でわざと失敗させて送り、そのあとの残高と使った回数を読む。
- P1 = 01: 残高を減らしたあと、利用履歴を書く前に失敗する
- P2 = 01: トランザクションを使わない（00 なら使う）
"""

import sys

from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x03, 0x00]


def transmit(connection, label: str, command: list[int]) -> list[int]:
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        data, sw1, sw2 = connection.transmit([0x00, 0xC0, 0x00, 0x00, sw2])
    response = data + [sw1, sw2]
    print(f">> {toHexString(command):<24} ← {label}")
    print(f"<< {toHexString(response)}")
    return response


def read_balance(connection) -> None:
    response = transmit(connection, "残高と使った回数を読む", [0x00, 0x30, 0x00, 0x00, 0x04])
    balance = (response[0] << 8) | response[1]
    count = (response[2] << 8) | response[3]
    print(f"残高: {balance} ポイント、使った回数: {count} 回")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])
    transmit(connection, "100ポイントを足す", [0x00, 0x10, 0x00, 0x00, 0x01, 0x64])
    read_balance(connection)

    print("--- トランザクションを使わない ---")
    transmit(connection, "30ポイントを使う（途中で失敗する）", [0x00, 0x20, 0x01, 0x01, 0x01, 0x1E])
    read_balance(connection)

    print("--- トランザクションを使う ---")
    transmit(connection, "30ポイントを使う（途中で失敗する）", [0x00, 0x20, 0x01, 0x00, 0x01, 0x1E])
    read_balance(connection)


if __name__ == "__main__":
    main()
