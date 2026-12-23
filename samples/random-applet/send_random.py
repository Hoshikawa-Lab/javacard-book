"""乱数を返すアプレットに、16バイトの乱数を2回求める。"""

import sys

from smartcard.System import readers
from smartcard.util import toHexString

AID = [0xF0, 0x00, 0x00, 0x00, 0x06, 0x00]


def transmit(connection, label: str, command: list[int]) -> None:
    data, sw1, sw2 = connection.transmit(command)
    if sw1 == 0x61:
        # T=0で応答データが残っているときは、GET RESPONSEで受け取る
        data, sw1, sw2 = connection.transmit([0x00, 0xC0, 0x00, 0x00, sw2])
    print(f">> {toHexString(command):<36} ← {label}")
    print(f"<< {toHexString(data + [sw1, sw2])}")


def main() -> None:
    reader = readers()[int(sys.argv[1]) if len(sys.argv) > 1 else 0]
    connection = reader.createConnection()
    connection.connect()

    transmit(connection, "SELECT", [0x00, 0xA4, 0x04, 0x00, len(AID)] + AID + [0x00])
    # P1とLeで、16バイト（0x10）を求める
    transmit(connection, "16バイトの乱数を求める", [0x00, 0x10, 0x10, 0x00, 0x10])
    transmit(connection, "16バイトの乱数を求める", [0x00, 0x10, 0x10, 0x00, 0x10])


if __name__ == "__main__":
    main()
