"""Paints the five people of the story as 64x64 skins with both layers: python scripts/art/skins.py. Same picture every time."""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/unallocated/textures/entity/soul'


class Skin:
    def __init__(self, seed):
        self.im = Image.new('RGBA', (64, 64)); self.r = random.Random(seed)

    def put(self, x, y, c, shade=1.0):
        self.im.putpixel((x, y), tuple(max(0, min(255, round(v * shade))) for v in c) + (255,))

    def cloth(self, x, y, w, h, c, folds=0.06, top=1.08, low=0.86):
        """Cloth: lighter where the light falls, darker below and at the seams, and never flat."""
        for j in range(h):
            for i in range(w):
                k = top + (low - top) * j / max(1, h - 1); k *= 0.93 if i in (0, w - 1) else 1; k += self.r.uniform(-folds, folds) + (0.03 if (i + j) % 5 == 0 else 0)
                self.put(x + i, y + j, c, k)

    def around(self, u, v, w, h, d, c, **how):
        """The four sides of a box, and its top and bottom."""
        self.cloth(u, v + d, d, h, c, **{**how, 'top': how.get('top', 1.08) * 0.9, 'low': how.get('low', 0.86) * 0.9}); self.cloth(u + d, v + d, w, h, c, **how)
        self.cloth(u + d + w, v + d, d, h, c, **{**how, 'top': how.get('top', 1.08) * 0.9, 'low': how.get('low', 0.86) * 0.9}); self.cloth(u + 2 * d + w, v + d, w, h, c, **{**how, 'top': how.get('top', 1.08) * 0.94})
        self.cloth(u + d, v, w, d, c, top=1.12, low=1.02); self.cloth(u + d + w, v, w, d, c, top=0.72, low=0.7)

    def rows(self, u, v, w, d, rows, c, base, **how):
        """The rows of a limb, all the way round it: a cuff, a boot, a belt."""
        for y in rows:
            for x in range(2 * (w + d)): self.put(u + x, v + d + y, c, how.get('k', 1) * (1.04 - 0.03 * (y - base)) + self.r.uniform(-0.05, 0.05))

    def head(self, skin, hair, eye, brow=None, mouth=(4, 0.72), beard=None, fringe=(3, 2, 2, 1, 1, 2, 2, 3), length=5, volume=True):
        self.around(0, 0, 8, 8, 8, skin, folds=0.025, top=1.05, low=0.93); f = 8
        for x in (1, 2, 5, 6): self.put(f + x, 8 + 4, (244, 244, 240) if x in (1, 6) else eye)
        for x in (1, 2, 5, 6): self.put(f + x, 8 + 3, brow or hair, 0.8); self.put(f + x, 8 + 5, skin, 0.9)
        self.put(f + 3, 8 + 5, skin, 0.86); self.put(f + 4, 8 + 5, skin, 0.9)
        for x in range(4 - mouth[0] // 2, 4 + mouth[0] // 2): self.put(f + x, 8 + 6, skin, mouth[1])
        if beard:
            for x in range(8):
                for y in (6, 7):
                    if y == 7 or x in (0, 1, 6, 7): self.put(f + x, 8 + y, beard, self.r.uniform(0.85, 1.05))
        lock = lambda x, y, k: self.put(x, y, hair, k + self.r.uniform(-0.07, 0.07))
        for layer in (0, 32) if volume else (0,):
            for x in range(8):
                for y in range(8): lock(layer + 8 + x, y, 1.12 if (x + y) % 3 else 0.98)
                for y in range(fringe[x]): lock(layer + 8 + x, 8 + y, 1.1 - 0.08 * y)
            for x in range(8):
                for y in range(length + (1 if x > 3 else 0)): lock(layer + x, 8 + y, 0.98 - 0.03 * y)
                for y in range(length + (1 if x < 4 else 0)): lock(layer + 16 + x, 8 + y, 0.98 - 0.03 * y)
                for y in range(length + 2): lock(layer + 24 + x, 8 + min(7, y), 0.92 - 0.03 * y)

    def body(self, shirt, **how): self.around(16, 16, 8, 12, 4, shirt, **how)
    def arms(self, sleeve, skin, long):
        for u, v in ((40, 16), (32, 48)):
            self.around(u, v, 4, 12, 4, sleeve); self.rows(u, v, 4, 4, range(long, 12), skin, long)
            for x in range(4, 8): self.put(u + 4 + x, v + 1, skin, 0.85) if long < 12 else None
    def legs(self, cloth, boot, high=4):
        for u, v in ((0, 16), (16, 48)): self.around(u, v, 4, 12, 4, cloth); self.rows(u, v, 4, 4, range(12 - high, 12), boot, 12 - high); self.rows(u, v, 4, 4, (11,), boot, 11, k=0.6)
    def belt(self, c, buckle): self.rows(16, 16, 8, 4, (11,), c, 11); self.put(23, 31, buckle); self.put(24, 31, buckle)
    def front(self, marks):
        for x, y, c in marks: self.put(20 + x, 20 + y, c, self.r.uniform(0.95, 1.05))
    def worn(self):
        """What copying lost: a handful of dots that kept no colour, all on one side."""
        for _ in range(9):
            x, y = self.r.randrange(64), self.r.randrange(16, 64)
            if self.im.getpixel((x, y))[3]: self.im.putpixel((x, y), (24, 16, 22, 255))
    def save(self, name, whole=None):
        """What was kept of them, and, for the three who come back, they themselves."""
        if whole: self.im.save(OUT / f'{whole}.png')
        self.worn(); self.im.save(OUT / f'{name}.png')


def box(s, u, v, w, h, d, c, rows, k=1.0):
    for y in rows:
        for x in range(2 * (w + d)): s.put(u + x, v + d + y, c, k + s.r.uniform(-0.05, 0.05))


def main():
    # Nobody in particular: whoever stands among the trees before anyone has a name.
    s = Skin(1); skin = (196, 158, 132); s.head(skin, (74, 52, 38), (62, 84, 60)); s.body((58, 92, 70)); s.arms((58, 92, 70), skin, 9); s.legs((52, 58, 84), (58, 42, 32)); s.belt((46, 34, 26), (170, 150, 90)); s.save('soul_1')
    # Kai digs: a red checked shirt with the sleeves rolled up, braces, a lamp's soot on his hands, stone dust on his boots.
    s = Skin(2); skin = (128, 84, 58); s.head(skin, (30, 24, 24), (40, 26, 20), beard=(34, 26, 24), fringe=(3, 2, 1, 1, 1, 1, 2, 3), length=3)
    red = (158, 48, 44); s.body(red); s.arms(red, skin, 5); s.legs((58, 60, 74), (96, 72, 48), 5)
    for u, v, w in ((16, 16, 8), (40, 16, 4), (32, 48, 4)):
        for y in range(12 if w == 8 else 5):
            for x in range(2 * (w + 4)):
                if x % 4 == 1 or y % 4 == 2: s.put(u + x, v + 4 + y, (92, 26, 30) if (x % 4 == 1) != (y % 4 == 2) else (62, 18, 24), s.r.uniform(0.94, 1.06))
    for x in (1, 6): s.front([(x, y, (70, 50, 36)) for y in range(12)]); [s.put(32 + x, 20 + y, (66, 47, 34)) for y in range(12)]
    s.belt((58, 42, 30), (186, 164, 96)); s.save('soul_2', 'friend_kai')
    # Zuri grows things: straw hair in a long plait, a blue dress shirt under an apron with earth on it, green boots.
    s = Skin(3); skin = (226, 184, 156); s.head(skin, (206, 170, 96), (66, 116, 158), brow=(150, 116, 62), fringe=(5, 3, 2, 1, 1, 2, 3, 5), length=7); blue = (84, 122, 172); s.body(blue); s.arms(blue, skin, 8); s.legs((110, 84, 62), (66, 98, 66), 5)
    apron = (216, 202, 170); s.front([(x, y, apron) for x in range(1, 7) for y in range(3, 12)] + [(1, y, apron) for y in range(3)] + [(6, y, apron) for y in range(3)] + [(x, 8, (178, 162, 130)) for x in range(2, 6)] + [(2, 10, (116, 88, 62)), (5, 9, (128, 98, 70)), (4, 11, (112, 84, 60))])
    for y in range(8): s.put(35, 20 + y, (198, 160, 88), 1 - 0.05 * (y % 3)); s.put(36, 20 + y, (180, 144, 78), 1 - 0.05 * (y % 2))
    s.put(35, 28, (160, 48, 60)); s.put(36, 28, (160, 48, 60)); s.save('soul_3', 'friend_zuri')
    # Noor reads and draws maps: dark red hair to the shoulders, glasses, a mustard cardigan over a white shirt, ink on her cuffs.
    s = Skin(4); skin = (186, 136, 104); s.head(skin, (104, 44, 38), (46, 34, 30), fringe=(6, 4, 2, 2, 1, 1, 3, 6), length=8)
    for x in (0, 3, 4, 7): s.put(8 + x, 12, (36, 32, 40))
    for x in (1, 2, 5, 6): s.put(8 + x, 13, (44, 40, 48), 1)
    knit = (200, 156, 58); s.body(knit); s.arms(knit, skin, 10); s.legs((44, 42, 56), (74, 52, 44), 3); s.front([(x, y, (232, 228, 218)) for x in (3, 4) for y in range(12)] + [(2, 0, (232, 228, 218)), (5, 0, (232, 228, 218)), (2, 6, (110, 78, 30)), (2, 9, (110, 78, 30))])
    for u, v in ((40, 16), (32, 48)): box(s, u, v, 4, 12, 4, (160, 120, 40), (9,))
    s.put(45, 29, (40, 46, 90)); s.belt((58, 42, 40), (150, 130, 100)); s.save('soul_4', 'friend_noor')
    # Somebody from another server, who has been there longest: a purple hooded coat gone grey, and hardly a face left.
    s = Skin(5); skin = (172, 164, 168); s.head(skin, (46, 40, 58), (24, 22, 30), brow=(60, 54, 70), mouth=(2, 0.6), fringe=(6, 3, 2, 2, 2, 2, 3, 6), length=8); coat = (92, 74, 116); s.body(coat, low=0.7); s.arms(coat, skin, 11); s.legs((56, 68, 62), (40, 38, 46), 4)
    s.front([(3, y, (52, 40, 70)) for y in range(12)] + [(2, 2, (190, 184, 196)), (5, 2, (190, 184, 196)), (2, 3, (190, 184, 196))])
    for x in range(1, 7): s.put(8 + x, 12, (30, 26, 34) if x in (1, 2, 5, 6) else skin, 0.9)
    s.save('soul_5')


if __name__ == '__main__':
    main()
