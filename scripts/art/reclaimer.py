"""Paints Reclaimer, 256x256, and what glows on it: python scripts/art/reclaimer.py. One dot is an eighth of a block. The boxes are those of ReclaimerModel."""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/unallocated/textures/entity'
R = random.Random(137)
im = Image.new('RGBA', (256, 256)); glow = Image.new('RGBA', (256, 256))
FLESH, SINEW, BONE, CRACK, THREAD, LIT, DARK = (43, 35, 42), (92, 74, 80), (222, 212, 196), (120, 104, 96), (176, 20, 40), (232, 60, 78), (12, 8, 12)


def put(x, y, c, k=1.0, to=None):
    (to or im).putpixel((x, y), tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,))


def faces(u, v, w, h, d):
    """Each side of a box: name, left, top, width, height."""
    return [('right', u, v + d, d, h), ('front', u + d, v + d, w, h), ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h), ('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d)]


def flesh(u, v, w, h, d, along='y', c=FLESH, light=SINEW):
    """Stretched muscle: long fibres that follow the limb, wet where they stand out, almost black in between and at every edge."""
    for name, x0, y0, W, H in faces(u, v, w, h, d):
        across = W if along == 'y' else H; fibre = [R.random() for _ in range(across + 1)]; wander = R.random() * 6
        for y in range(H):
            for x in range(W):
                run, i = (y, x) if along == 'y' else (x, y); j = int(i + 1.2 * __import__('math').sin(run * 0.21 + wander)) % (across + 1); f = fibre[j]
                edge = min(i, across - 1 - i); k = 0.55 + 0.25 * min(2, edge); t = max(0, f - 0.55) * 1.9 * (0.7 + 0.3 * __import__('math').sin(run * 0.35 + j)); base = tuple(a + (b - a) * t for a, b in zip(c, light))
                if f < 0.14: base = DARK
                put(x0 + x, y0 + y, base, k * R.uniform(0.9, 1.1) * (0.8 if name in ('back', 'bottom') else 1))


def bone(u, v, w, h, d, k=1.0):
    for _, x0, y0, W, H in faces(u, v, w, h, d):
        for y in range(H):
            for x in range(W): edge = min(x, y, W - 1 - x, H - 1 - y); put(x0 + x, y0 + y, BONE, k * (0.74 if edge == 0 else 0.92 if edge == 1 else 1) * R.uniform(0.95, 1.03))


def limb(u, v, long, thick, wraps):
    flesh(u, v, long, thick, thick, 'x', (34, 27, 33), (84, 66, 72))
    for name, x0, y0, W, H in faces(u, v, long, thick, thick):
        if W != long: continue
        for y in range(H): # a pale ridge of bone comes through along its back
            if name in ('top',) and y == H // 2: [put(x0 + x, y0 + y, BONE, 0.62 + 0.2 * (x % 5 == 0)) for x in range(3, W - 2)]
        for at in wraps:
            for i in range(4): [put(x0 + at + i, y0 + y, (112, 14, 30) if (y + i) % 3 else (164, 30, 48), R.uniform(0.75, 1.0)) for y in range(H) if R.random() < (0.95 if i in (1, 2) else 0.45)]


def mask():
    """One face, smooth and white, in two halves: too calm, with eyes cut out of it and a seam down the middle that somebody sewed shut."""
    W, H = 20, 26; face = [[None] * W for _ in range(H)]
    for y in range(H):
        for x in range(W):
            nx, ny = (x - 9.5) / 10, (y - 11.5) / 14.5; k = 1.03 - 0.34 * (nx * nx) - 0.22 * max(0, ny) ** 2 - 0.1 * max(0, -ny) ** 2
            if ny > 0.35 and abs(nx) > 1.06 - (ny - 0.35) * 0.75 or ny < -0.62 and abs(nx) > 1.42 + ny: face[y][x] = (None, 0); continue
            face[y][x] = (BONE, k * R.uniform(0.975, 1.02))
    def dot(x, y, c, k=1.0):
        if 0 <= y < H and 0 <= x < W and face[y][x][0]: face[y][x] = (c, k)
    for side in (-1, 1):
        cx = 9.5 + side * 5
        for y in range(8, 14):
            for x in range(W):
                if ((x - cx) / 2.9) ** 2 + ((y - 10.6 + side * (x - cx) * 0.16) / 2.1) ** 2 < 1: dot(x, y, DARK, 0.7)
        for y in range(7, 15):
            for x in range(W):
                q = ((x - cx) / 3.9) ** 2 + ((y - 10.6 + side * (x - cx) * 0.16) / 3.0) ** 2
                if q < 1 and face[y][x][0] == BONE: dot(x, y, (168, 142, 134), 0.95)
        # What ran out of them long ago.
        for i, n in ((0, 8 if side < 0 else 5), (1, 3)): [dot(int(cx) + i, 13 + j, (84, 30, 36), 1 - j * 0.03) for j in range(n)]
    for x in range(8, 12): dot(x, 15, (178, 160, 148), 0.9)
    for x in range(4, 16): y = 20 + round(0.045 * (x - 9.5) ** 2 * -1 + 1.2); dot(x, y, (70, 40, 44)); dot(x, y + 1, (190, 170, 158), 0.9)
    for x in range(5, 16, 3): dot(x, 20, THREAD); dot(x, 21, THREAD, 0.8)
    for x, y, way in ((3, 2, 1), (15, 17, 1)):
        for _ in range(7): dot(x, y, CRACK, 0.75); x += R.choice((0, way)); y += R.choice((1, 1, 0))
    for y in range(H): dot(9, y, (88, 66, 64), 0.8); dot(10, y, (88, 66, 64), 0.8)
    for y in range(2, H, 5): [dot(x, y + (x > 9), THREAD if x % 2 else LIT) for x in range(8, 12)]
    return face


def main():
    flesh(0, 0, 26, 26, 16); flesh(84, 0, 10, 16, 8); flesh(120, 0, 16, 12, 12); flesh(176, 0, 6, 6, 6); flesh(160, 60, 10, 10, 10)
    # The breastbone and what is left of a belly.
    for y in range(24): put(16 + 12, 16 + y, BONE, 0.7); put(16 + 13, 16 + y, BONE, 0.55)
    # Down the back, the ridge of the spine; and stitches, where one body was sewn to another.
    for y in range(0, 26):
        if y % 4 < 3: put(58 + 12, 16 + y, BONE, 0.6); put(58 + 13, 16 + y, BONE, 0.5)
    for u, v, w, d, h in ((84, 0, 10, 8, 16), (120, 0, 16, 12, 12)):
        for x in range(2 * (w + d)): put(u + x, v + d + 1 + (x % 2), THREAD if x % 3 else LIT, 0.9)
    # The head under the mask: no face, only the way in.
    flesh(0, 42, 16, 20, 14, 'y', (30, 22, 28), (74, 52, 58))
    for y in range(20):
        for x in range(16):
            q = ((x - 7.5) / 7) ** 2 + ((y - 9.5) / 9.5) ** 2; X, Y = 14 + x, 56 + y
            if q < 1: put(X, Y, (58, 8, 16), 1.1 - q * 0.6)
            if q < 0.62: put(X, Y, (20, 2, 6))
            if 0.45 < q < 1 and (y % 3 != 0) and (x in (2, 3, 4, 11, 12, 13) or y in (1, 2, 17, 18) and x % 2): put(X, Y, BONE, 0.95 - 0.35 * (q - 0.45))
            if q < 0.1: put(X, Y, (255, 60, 70)); put(X, Y, (255, 60, 70), 1, glow)
    face = mask()
    for half, u in ((0, 60), (1, 86)):
        for name, x0, y0, W, H in faces(u, 42, 10, 26, 3):
            for y in range(H):
                for x in range(W):
                    if name == 'front': c, k = face[y][x + 10 * half]
                    elif name == 'back': c, k = (face[y][(9 - x) + 10 * half][0] and (74, 52, 54)), 0.7 + 0.1 * (x % 2)
                    elif name in ('left', 'right'): c, k = (face[y][(0 if name == 'right' else 9) + 10 * half][0] and BONE), 0.62
                    else: c, k = None, 1
                    if c: put(x0 + x, y0 + y, c, k)
    # Two points of light that never leave you.
    for x0, x in ((63, 4), (89, 4 + 1)): [(put(x0 + x + i, 45 + 10 + j, (255, 70, 80), 1, glow), put(x0 + x + i, 45 + 10 + j, (255, 70, 80))) for i in (0, 1) for j in (0, 1)]
    # The three it has already done, taken from their own faces and gone grey.
    for i, soul in enumerate((2, 3, 4)):
        skin = Image.open(OUT / f'soul/soul_{soul}.png').convert('RGBA'); bone(112 + 20 * i, 42, 8, 8, 2, 0.5)
        for y in range(8):
            for x in range(8):
                over, c = skin.getpixel((40 + x, 8 + y)), skin.getpixel((8 + x, 8 + y)); c = over if over[3] else c; g = sum(c[:3]) / 3; c = tuple(0.45 * v + 0.55 * g for v in c[:3])
                c = tuple(min(255, v * 1.15 + 18) for v in c)
                # Their eyes are shut and their mouths open.
                if y == 4 and x in (1, 2, 5, 6): c = (38, 24, 26)
                if y == 5 and x in (1, 2, 5, 6): c = tuple(v * 0.75 for v in c)
                if y in (6, 7) and 2 < x < 5: c = (26, 10, 14)
                put(114 + 20 * i + x, 44 + y, c)
    limb(0, 80, 32, 5, (26,)); limb(0, 92, 32, 4, (1, 17)); limb(0, 102, 32, 3, ()); limb(0, 110, 32, 6, (24,)); limb(0, 124, 32, 5, (25,))
    flesh(80, 80, 8, 10, 4, 'y', (52, 42, 46), (150, 128, 124)); flesh(110, 80, 2, 10, 2, 'y', (70, 58, 60), (170, 150, 142)); bone(120, 80, 2, 9, 2, 0.75); bone(80, 100, 22, 2, 3, 0.78); bone(140, 80, 2, 6, 4, 0.7)
    im.save(OUT / 'reclaimer.png'); glow.save(OUT / 'reclaimer_eyes.png')


if __name__ == '__main__':
    main()
