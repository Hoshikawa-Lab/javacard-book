"""PINで守ったポイントカードに、APDUを送る。

送る順番:
1. PINを照合せずにポイントを使う（エラーになる）
2. PIN「1234」を照合してから、ポイントを使う
3. PINを2回間違えてから、正しいPINを照合する（回数が戻る）
4. アプレットを選び直すと、照合した状態が取り消される

`--block` を付けると、最後にPINを3回間違えて、PINをブロックする。
ブロックしたあとは、アプレットを入れ直さないと元に戻らない。
"""

import sys

from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x04, 0x00]

SELECT = [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00]
ADD_100 = [0x00, 0x10, 0x00, 0x00, 0x01, 0x64]
USE_30 = [0x00, 0x40, 0x00, 0x00, 0x01, 0x1E]
VERIFY_1234 = [0x00, 0x20, 0x00, 0x00, 0x04, 0x31, 0x32, 0x33, 0x34]
VERIFY_0000 = [0x00, 0x20, 0x00, 0x00, 0x04, 0x30, 0x30, 0x30, 0x30]


def transmit(connection, label: str, command: list[int]) -> None:
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        data, sw1, sw2 = connection.transmit([0x00, 0xC0, 0x00, 0x00, sw2])
    print(f">> {toHexString(command):<30} ← {label}")
    print(f"<< {toHexString(data + [sw1, sw2])}")


def main() -> None:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    reader = readers()[int(args[0]) if args else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", SELECT)
    transmit(connection, "100ポイントを足す", ADD_100)

    print("--- PINを照合する前と後 ---")
    transmit(connection, "30ポイントを使う", USE_30)
    transmit(connection, "PIN 1234を照合する", VERIFY_1234)
    transmit(connection, "30ポイントを使う", USE_30)

    print("--- PINを間違える ---")
    transmit(connection, "PIN 0000を照合する", VERIFY_0000)
    transmit(connection, "PIN 0000を照合する", VERIFY_0000)
    transmit(connection, "PIN 1234を照合する", VERIFY_1234)

    print("--- 選び直す ---")
    transmit(connection, "SELECT", SELECT)
    transmit(connection, "30ポイントを使う", USE_30)

    if "--block" in sys.argv:
        print("--- 回数を使い切る ---")
        transmit(connection, "PIN 0000を照合する", VERIFY_0000)
        transmit(connection, "PIN 0000を照合する", VERIFY_0000)
        transmit(connection, "PIN 0000を照合する", VERIFY_0000)
        transmit(connection, "PIN 1234を照合する", VERIFY_1234)


if __name__ == "__main__":
    main()
