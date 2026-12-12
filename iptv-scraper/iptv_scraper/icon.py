"""App icon, drawn in pure Python (no image libraries needed)."""
import struct
import zlib


def _render(size):
    ss = 3  # supersampling for smooth edges
    rows = []
    r_corner = 0.22

    def inside_round(x, y):
        dx = max(r_corner - x, 0, x - (1 - r_corner))
        dy = max(r_corner - y, 0, y - (1 - r_corner))
        return 0 <= x <= 1 and 0 <= y <= 1 and dx * dx + dy * dy <= r_corner * r_corner

    tri = ((0.40, 0.28), (0.40, 0.72), (0.74, 0.50))

    def inside_tri(x, y):
        (x1, y1), (x2, y2), (x3, y3) = tri
        d = lambda ax, ay, bx, by: (x - bx) * (ay - by) - (ax - bx) * (y - by)
        d1, d2, d3 = d(x1, y1, x2, y2), d(x2, y2, x3, y3), d(x3, y3, x1, y1)
        return not ((d1 < 0 or d2 < 0 or d3 < 0) and (d1 > 0 or d2 > 0 or d3 > 0))

    for py in range(size):
        row = bytearray([0])
        for px in range(size):
            a = w = 0
            for sy in range(ss):
                for sx in range(ss):
                    x, y = (px + (sx + .5) / ss) / size, (py + (sy + .5) / ss) / size
                    if inside_round(x, y):
                        a += 1
                        if inside_tri(x, y):
                            w += 1
            t = (py + .5) / size
            br, bg, bb = int(79 + (36 - 79) * t), int(157 + (96 - 157) * t), int(255 + (214 - 255) * t)
            n = ss * ss
            if a == 0:
                row += bytes([0, 0, 0, 0])
            else:
                f = w / a
                row += bytes([int(br + (255 - br) * f), int(bg + (255 - bg) * f),
                              int(bb + (255 - bb) * f), int(255 * a / n)])
        rows.append(bytes(row))
    return b"".join(rows)


def png(size=256):
    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    raw = _render(size)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def ico(sizes=(16, 32, 48, 256)):
    images = [(s, png(s)) for s in sizes]
    out = struct.pack("<HHH", 0, 1, len(images))
    offset = 6 + 16 * len(images)
    for s, data in images:
        out += struct.pack("<BBBBHHII", s % 256, s % 256, 0, 0, 1, 32, len(data), offset)
        offset += len(data)
    return out + b"".join(d for _, d in images)
