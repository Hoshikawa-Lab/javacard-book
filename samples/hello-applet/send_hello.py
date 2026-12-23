"""カードに入れたHello Worldアプレットを選び、INS 01を送る。

使い方:
    python send_hello.py          # リーダーの一覧を表示する
    python send_hello.py 0        # 0番のリーダーのカードにAPDUを送る
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

HELLO_AID = toBytes("F0 00 00 00 01 00")


def transmit(connection, apdu: list[int]) -> tuple[list[int], int, int]:
    print(">>", toHexString(apdu))
    data, sw1, sw2 = connection.transmit(apdu)
    print("<<", toHexString(data + [sw1, sw2]))

    # T=0でLeが合わないときは、カードが返した長さで送り直す
    if sw1 == 0x6C:
        apdu = apdu[:-1] + [sw2]
        print(">>", toHexString(apdu))
        data, sw1, sw2 = connection.transmit(apdu)
        print("<<", toHexString(data + [sw1, sw2]))

    return data, sw1, sw2


def main() -> None:
    reader_list = readers()
    if not reader_list:
        sys.exit("リーダーが見つかりません。")

    if len(sys.argv) < 2:
        for i, r in enumerate(reader_list):
            print(f"{i}: {r}")
        return

    connection = reader_list[int(sys.argv[1])].createConnection()
    connection.connect()

    # アプレットを選ぶ
    select = [0x00, 0xA4, 0x04, 0x00, len(HELLO_AID)] + HELLO_AID + [0x00]
    _, sw1, sw2 = transmit(connection, select)
    if (sw1, sw2) != (0x90, 0x00):
        sys.exit("アプレットを選べませんでした。")

    # INS 01 を送る
    data, sw1, sw2 = transmit(connection, [0x00, 0x01, 0x00, 0x00, 0x00])
    if (sw1, sw2) == (0x90, 0x00):
        print(bytes(data).decode("ascii"))


if __name__ == "__main__":
    main()
