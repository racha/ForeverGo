#!/usr/bin/env python3
"""beacon_decode against a fixture painted from the beacon spec (Beacon.lua / iteration2 4.6), not from the phone.

Run: python3 scripts/test_beacon_decode.py           (python3 scripts/test_beacon_decode.py --write rebuilds the fixture)
"""
import os
import struct
import sys
import unittest
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beacon_decode as bd

FIXTURE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'fixtures', 'beacon_1280x720_x960x540.png')
SHOT, X = (1280, 720), (960, 540)
# active, interact, hub, dock 37/63 (bits 10-15, high bit first), alert kind 2 (bit 17).
EXPECTED = 1 << 0 | 1 << 19 | 1 << 20 | 1 << 10 | 1 << 13 | 1 << 15 | 1 << 17
WHITE, BLACK, GROUND = (235, 235, 235, 255), (8, 8, 8, 255), (40, 60, 90, 255)


def spec_cells(bits):
    """Beacon.lua paint(): sync 1011, payload bit n in cell n + 4, parity of the payload, end cell 1."""
    payload = [bits >> n & 1 for n in range(24)]
    return [1, 0, 1, 1] + payload + [sum(payload) % 2, 1]


def paint(bits, shot=SHOT, x=X, masked=False):
    """Screencap rows: the X screen stretched over the display, cell i = X pixels [4i, 4i + 4) x the bottom 4 rows."""
    (w, h), (xw, xh) = shot, x
    sx, sy = w / xw, h / xh
    rows = [[GROUND] * w for _ in range(h)]
    for i, on in enumerate(spec_cells(bits)):
        for y in range(int((xh - 4) * sy), h):
            for px in range(int(4 * i * sx), int(4 * (i + 1) * sx)): rows[y][px] = BLACK if masked or not on else WHITE

    return rows


def png(rows):
    """RGBA PNG; odd rows use the Sub filter so the decoder's unfiltering runs, as on real screencaps."""
    out = b''
    for y, row in enumerate(rows):
        flat = bytes(v for px in row for v in px)
        if y % 2: out += b'\x01' + bytes((flat[i] - (flat[i - 4] if i >= 4 else 0)) & 255 for i in range(len(flat)))
        else: out += b'\x00' + flat
    chunk = lambda kind, body: struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body))
    head = struct.pack('>IIBBBBB', len(rows[0]), len(rows), 8, 6, 0, 0, 0)

    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', head) + chunk(b'IDAT', zlib.compress(out)) + chunk(b'IEND', b'')


def decode_rows(rows, tmp, x_size=X):
    with open(tmp, 'wb') as f: f.write(png(rows))
    return bd.decode(bd.cells(bd.read_png(tmp), x_size))


class BeaconDecodeTest(unittest.TestCase):
    def setUp(self): self.tmp = os.path.join(os.environ.get('TMPDIR', '/tmp'), f'beacon_test_{os.getpid()}.png')

    def tearDown(self):
        if os.path.exists(self.tmp): os.remove(self.tmp)

    def test_saved_fixture(self):
        self.assertEqual(bd.decode(bd.cells(bd.read_png(FIXTURE), X)), EXPECTED)

    def test_describe(self):
        line = bd.describe(EXPECTED)
        for part in ('active=1', 'interact=1', 'hub=1', 'edit=0', 'dock=37/63', 'kind=2'): self.assertIn(part, line)

    def test_cli(self):
        self.assertEqual(bd.main([FIXTURE, '--x-size', '960x540']), 0)

    def test_same_size_screen(self):
        self.assertEqual(decode_rows(paint(1 << 0 | 1 << 4, shot=(640, 360), x=(640, 360)), self.tmp, None), 1 << 0 | 1 << 4)

    def test_app_mask_reads_as_no_beacon(self):
        self.assertIsNone(decode_rows(paint(EXPECTED, masked=True), self.tmp))

    def test_bad_parity_rejected(self):
        c = [bool(v) for v in spec_cells(EXPECTED)]
        c[bd.PARITY] = not c[bd.PARITY]
        self.assertIsNone(bd.decode(c))

    def test_every_single_cell_flip_rejected(self):
        good = [bool(v) for v in spec_cells(EXPECTED)]
        for i in range(bd.CELLS):
            c = list(good)
            c[i] = not c[i]
            self.assertIsNone(bd.decode(c), f'cell {i}')


if __name__ == '__main__':
    if sys.argv[1:] == ['--write']:
        os.makedirs(os.path.dirname(FIXTURE), exist_ok=True)
        with open(FIXTURE, 'wb') as f: f.write(png(paint(EXPECTED)))
        sys.exit(print(FIXTURE))
    unittest.main()
