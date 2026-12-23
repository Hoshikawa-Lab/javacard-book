"""カードに入れたエコーアプレットに、データを送って返してもらう。

使い方:
    python send_echo.py          # リーダーの一覧を表示する
    python send_echo.py 0        # 0番のリーダーのカードにAPDUを送る
"""

import sys

from smartcard.System import readers
from smartcard.util import toBytes, toHexString

ECHO_AID = toBytes("F0 00 00 00 02 00")


def short_hex(data: list[int]) -> str:
    # 長いときは、先頭の8バイトと最後の4バイトだけを表示する
    if len(data) <= 16:
        return toHexString(data)
    return f"{toHexString(data[:8])} … {toHexString(data[-4:])}（{len(data)}バイト）"


def transmit(connection, apdu: list[int]) -> tuple[list[int], int, int]:
    print(">>", short_hex(apdu))
    data, sw1, sw2 = connection.transmit(apdu)
    print("<<", short_hex(data + [sw1, sw2]))

    # T=0で応答データが残っているときは、GET RESPONSEで受け取る
    if sw1 == 0x61:
        get_response = [0x00, 0xC0, 0x00, 0x00, sw2]
        print(">>", toHexString(get_response))
        data, sw1, sw2 = connection.transmit(get_response)
        print("<<", short_hex(data + [sw1, sw2]))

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
    select = [0x00, 0xA4, 0x04, 0x00, len(ECHO_AID)] + ECHO_AID + [0x00]
    _, sw1, sw2 = transmit(connection, select)
    if (sw1, sw2) != (0x90, 0x00):
        sys.exit("アプレットを選べませんでした。")

    # APDUバッファの長さを聞く
    data, _, _ = transmit(connection, [0x00, 0x20, 0x00, 0x00, 0x02])
    print("APDUバッファの長さ:", (data[0] << 8) | data[1], "バイト")

    # 200バイトのデータを送り、同じデータが返ってくるか確かめる
    sent = list(range(200))
    data, sw1, sw2 = transmit(connection, [0x00, 0x10, 0x00, 0x00, len(sent)] + sent + [0x00])
    print("送ったデータと一致しました" if data == sent else "送ったデータと一致しません")


if __name__ == "__main__":
    main()
