#!/usr/bin/env python3
"""Decode the ForeverGo v1 beacon from a phone screencap, the way BeaconReader.kt + BeaconCodec do.

Usage: beacon_decode.py SHOT.png [--x-size WxH]   decode the screencap
       beacon_decode.py --bits HEX                describe bits already decoded (BeaconReader logcat "bits=")
Exit 0 with a report line, 1 when the frame holds no valid beacon.
"""
import struct
import sys
import zlib

CELLS, CELL_PX, PAYLOAD = 30, 4, 24
FIRST, PARITY, END = 4, 28, 29
SYNC = (True, False, True, True)
ROW_FROM_BOTTOM = 3
WHITE_SUM = 384


def read_png(path, columns=None):
    """8-bit RGB/RGBA, non-interlaced PNG (what `screencap -p` writes) -> (width, height, channels, rows).

    columns(width) -> how many pixels from the left to unfilter. Filters only look left and up, so a left strip
    decodes on its own: the beacon needs ~4 % of a full-screen screencap, which keeps the 5 s poll cheap.
    """
    with open(path, 'rb') as f: data = f.read()
    if data[:8] != b'\x89PNG\r\n\x1a\n': raise ValueError(f'{path}: not a PNG')

    pos, idat, head = 8, b'', None
    while pos < len(data):
        size, kind = struct.unpack('>I4s', data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        if kind == b'IHDR': head = struct.unpack('>IIBBBBB', body)
        if kind == b'IDAT': idat += body
        pos += 12 + size
    width, height, depth, color, _, _, interlace = head
    if depth != 8 or color not in (2, 6) or interlace: raise ValueError(f'{path}: unsupported PNG (depth {depth}, colour {color})')

    channels = 4 if color == 6 else 3
    stride = width * channels
    keep = min(width, columns(width)) * channels if columns else stride
    raw, rows, prev = zlib.decompress(idat), [], bytearray(keep)
    for y in range(height):
        start = y * (stride + 1)
        kind, line = raw[start], bytearray(raw[start + 1:start + 1 + keep])
        for i in range(keep):
            a = line[i - channels] if i >= channels else 0
            b, c = prev[i], prev[i - channels] if i >= channels else 0
            if kind == 1: line[i] = (line[i] + a) & 255
            elif kind == 2: line[i] = (line[i] + b) & 255
            elif kind == 3: line[i] = (line[i] + (a + b) // 2) & 255
            elif kind == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append(bytes(line))
        prev = line

    return width, height, channels, rows


def cells(png, x_size=None):
    """Cell i = X pixel (4i + 2, xh - 3), scaled to the screencap: the X screen is stretched over the display."""
    width, height, channels, rows = png
    xw, xh = x_size or (width, height)
    sx, sy = width / xw, height / xh
    row = rows[int((xh - ROW_FROM_BOTTOM) * sy)]
    out = []
    for i in range(CELLS):
        x = int((CELL_PX * i + CELL_PX // 2) * sx) * channels
        out.append(row[x] + row[x + 1] + row[x + 2] > WHITE_SUM)

    return out


def decode(c):
    """BeaconCodec.decode: payload bits (cell 4 = bit 0), or None on a bad sync, end or parity cell."""
    if tuple(c[:4]) != SYNC or not c[END]: return None

    bits = sum(1 << i for i in range(PAYLOAD) if c[FIRST + i])
    if (bin(bits).count('1') % 2 == 1) != c[PARITY]: return None

    return bits


def describe(bits):
    """BeaconState fields; `active` is the session bit."""
    bit = lambda i: bits >> i & 1
    dock = 0
    for i in range(10, 16): dock = dock << 1 | bit(i)
    names = (('active', 0), ('window', 1), ('hover', 2), ('typing', 3), ('edit', 4), ('padUi', 5), ('cursorItem', 9), ('alert', 16), ('interact', 19), ('hub', 20), ('dirty', 21))
    fields = ' '.join(f'{name}={bit(i)}' for name, i in names)

    return f'bits=0x{bits:06x} {fields} dock={dock}/63 kind={bit(17) << 1 | bit(18)}'


def main(argv):
    if len(argv) == 2 and argv[0] == '--bits':
        print(describe(int(argv[1], 16)))
        return 0
    if not argv: return print(__doc__.strip(), file=sys.stderr) or 2

    x_size = None
    if '--x-size' in argv: x_size = tuple(int(v) for v in argv[argv.index('--x-size') + 1].lower().split('x'))
    columns = lambda width: int((CELL_PX * CELLS) * width / (x_size[0] if x_size else width)) + 1
    bits = decode(cells(read_png(argv[0], columns), x_size))
    if bits is None: return print('no beacon') or 1

    print(describe(bits))
    return 0


if __name__ == '__main__': sys.exit(main(sys.argv[1:]))
