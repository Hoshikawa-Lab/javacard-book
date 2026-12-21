"""GlobalPlatformのカードマネージャーにSELECTを送る。

使い方:
    python select_card_manager.py          # リーダーの一覧を表示する
    python select_card_manager.py 0        # 0番のリーダーのカードにSELECTを送る
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

CARD_MANAGER_AID = toBytes("A0 00 00 01 51 00 00 00")


def build_select(aid: list[int]) -> list[int]:
    # CLA INS P1 P2 Lc データ Le
    return [0x00, 0xA4, 0x04, 0x00, len(aid)] + aid + [0x00]


def main() -> None:
    reader_list = readers()
    if not reader_list:
        sys.exit("リーダーが見つかりません。")

    if len(sys.argv) < 2:
        for i, r in enumerate(reader_list):
            print(f"{i}: {r}")
        return

    reader = reader_list[int(sys.argv[1])]
    connection = reader.createConnection()
    connection.connect()
    print("リーダー:", reader)
    print("ATR:", toHexString(connection.getATR()))

    apdu = build_select(CARD_MANAGER_AID)
    print(">>", toHexString(apdu))
    data, sw1, sw2 = connection.transmit(apdu)

    # T=0で応答データが残っているときは、GET RESPONSEで受け取る
    if sw1 == 0x61:
        print(f"<< {sw1:02X} {sw2:02X}")
        get_response = [0x00, 0xC0, 0x00, 0x00, sw2]
        print(">>", toHexString(get_response))
        data, sw1, sw2 = connection.transmit(get_response)

    print("<<", toHexString(data), f"{sw1:02X} {sw2:02X}")


if __name__ == "__main__":
    main()
