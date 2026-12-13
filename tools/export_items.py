"""Build the five Java Block/Item projects and their shared, pixel-painted material atlas.
Run with Python 3.10+. The resulting item JSONs can be opened directly in Blockbench.
"""
from pathlib import Path
import json
import random
import struct
import zlib

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/powerarmor'
PALETTE = {
    'ink': '1b2022', 'rubber': '323735', 'iron': '535e64', 'titanium': '88969a',
    'silver': 'b8c5c2', 'bone': 'eadfc1', 'olive': '5e6948', 'khaki': '899169',
    'brass': 'b37534', 'yellow': 'edaa38', 'honey': 'ffda70', 'ivory': 'fff2ac',
    'wine': '742e28', 'red': 'c34332', 'coral': 'f66a42', 'rust': '925437',
    'glass': '204942', 'green': '61dd82', 'mint': 'c2ffc8', 'teal': '54bfb7',
    'slate': '404952', 'graphite': '24292e', 'copper': 'c77744', 'blue': '516976'
}


def atlas():
    # Each swatch is 16x16 with a rolled lip, a shadow and scattered tool marks.
    rng = random.Random(7741)
    colors = [bytes.fromhex(v) for v in PALETTE.values()]
    data = bytearray()
    for y in range(128):
        data.append(0)
        for x in range(128):
            u, v = x % 16, y % 16
            rgb = colors[((y // 16) * 8 + x // 16) % len(colors)]
            tone = rng.randint(-6, 6) + (16 if min(u, v) == 0 else -18 if max(u, v) == 15 else 0)
            if min(u, v, 15-u, 15-v) < 2 and rng.random() < .07:
                tone += 28
            data.extend(max(0, min(255, c + tone)) for c in rgb)

    def chunk(name, payload):
        return struct.pack('>I', len(payload)) + name + payload + struct.pack('>I', zlib.crc32(name + payload))

    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 128, 128, 8, 2, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(data, 9)) + chunk(b'IEND', b'')
    (ASSETS / 'textures/item/hardware.png').write_bytes(png)


def pose(rotation, y, scale, x=0, z=0):
    return dict(rotation=rotation, translation=[x, y, z], scale=[scale] * 3)


class Model:
    def __init__(self):
        self.parts = []

    def box(self, material, x, y, z, w, h, d, angle=0, axis='y'):
        index = list(PALETTE).index(material)
        u, v = (index % 8) * 2, (index // 8) * 2
        face = {'uv': [u, v, u + 2, v + 2], 'texture': '#metal'}
        center = [8+x, 8+y, 8+z]
        part = {'name': material, 'faces': dict.fromkeys(('north','south','west','east','up','down'), face)}
        for sign, key in ((-1, 'from'), (1, 'to')):
            part[key] = [round(c + sign*s/2, 4) for c, s in zip(center, (w, h, d))]
        if angle:
            part['rotation'] = {'angle': angle, 'axis': axis, 'origin': center}
        self.parts.append(part)

    def drum(self, material, y, radius, height):
        # Interlocking strips approximate a turned octagonal housing.
        w = .8284 * radius
        for i, angle in enumerate([0, 45, -45, 90]):
            a, b = (w, radius*2) if angle == 90 else (radius*2, w)
            self.box(material, 0, y, 0, a, height - i*.008, b, angle if angle != 90 else 0)

    def save(self, name, size, tilt, gui):
        display = dict(gui=pose([27, 217, 0], 0, gui), ground=pose([0, 0, 0], 2, .42),
                       fixed=pose([0, 180, 0], 0, gui))
        for hand in ['righthand', 'lefthand']:
            display['firstperson_' + hand] = pose([0, -17, tilt], 4.22, round(size*.81, 3), -.18, -.1)
            display['thirdperson_' + hand] = pose([77, 16, 0], 1.95, round(size*.92, 3), 0, .4)
        path = ASSETS / 'models/item' / (name + '.json')
        obj = {'gui_light':'side', 'textures':{'metal':'powerarmor:item/hardware', 'particle':'#metal'},
               'display':display, 'elements':self.parts}
        path.write_bytes((json.dumps(obj, separators=(',', ':'))+'\n').encode())


def core(spent):
    m = Model()
    box, drum = m.box, m.drum
    trim, shell, led = ('iron', 'slate', 'wine') if spent else ('brass', 'yellow', 'ivory')
    drum('graphite', 0, 3.78, 9.1)
    drum(shell, -.15, 4.02, 6.35)
    for q in [-1, 1]:
        drum('iron', q*4.22, 4.46, 1.56)
        drum('titanium', q*4.77, 4.56, .48)
        drum(trim, q*3.38, 4.33, .57)
        drum('ink', q*5.25, 3.63, .54)
        for s in [-1, 1]:
            box('graphite', s*1.39, 0, q*3.99, .49, 6.42, .38)
            box('titanium', q*4.06, 0, s*1.24, .5, 7.11, .52)
            box('silver', s*1.24, 4.01, q*4.49, .39, .41, .26)
        box('ink', 0, .08, q*4.09, 2.19, 4.65, .57)
        for i in range(4):
            box(('red' if i == 0 else 'rubber') if spent else led, 0, -1.45+i*1.01,
                q*4.43, 1.57, .61, .25)
        box('ink', q*4.06, 0, 0, .36, 4.86, 1.54)
        box(led, q*4.29, 0, 0, .18, 3.82, .51)
        box('titanium', q*2.27, 5.88, 0, .75, 1.2, 1.33)
    drum('copper', -5.77, 2.46, .61)
    drum('rubber' if spent else 'honey', 5.68, 1.48, .65)
    box('silver', 0, 6.54, 0, 5.25, .62, 1.33)
    box('ink', 0, 6.89, 0, 2.94, .12, .49)
    m.save('depleted_core' if spent else 'fusion_core', .60, 11, .85)


def battery(name='power_cell', case='olive', trim='khaki', lamp='green', rank=1):
    m = Model()
    def box(material, *args):
        m.box({'olive':case, 'khaki':trim, 'green':lamp}.get(material,material), *args)
    box('olive', 0, -.35, 0, 7.25, 9, 5.62)
    for q in [-1, 1]:
        box('rubber', 0, q*4.62-.35, 0, 7.91, 1.12, 6.36)
        box('khaki', 0, q*3.62-.35, 0, 7.65, .55, 6.04)
        box('iron', 0, q*5.29-.35, 0, 7.52, .39, 5.98)
        box('brass', q*1.8, 5.51, 0, 1.86, 1.53, 1.94)
        box('honey', q*1.8, 6.34, 0, 1.52, .29, 1.58)
        box('ink', 0, -.23, q*2.91, 3.78, 5.94, .55)
        for i in range(5):
            box('mint' if i == 4 else 'green', 0, -2.34+i*1.06, q*3.24, 2.76, .69, .23)
        for s in [-1, 1]:
            box('iron', q*3.44, -.35, s*2.57, .74, 8.31, .73)
            box('silver', q*2.95, 4.25, s*3.24, .42, .45, .23)
        box('glass', q*3.64, -.21, 0, .34, 6.32, 3.12)
        for i in range(4):
            box('graphite', q*3.94, -2.4+i*1.43, 0, .44, .55, 2.97)
        if rank > 1:
            for i in range(rank):
                box(trim, q*2.55, 2.25-i*.86, -2.9, .72, .43, .31)
    m.save(name, .57, 12, .85)


def kit():
    m = Model()
    box = m.box
    box('wine', 0, -1, 0, 13.6, 8.43, 6.78)
    box('red', 0, -2, 0, 13.82, 5.94, 7.16)
    box('ink', 0, 1.08, 0, 14.04, .52, 7.41)
    box('red', 0, 2.54, 0, 13.81, 2.25, 7.19)
    box('rubber', 0, 5.48, 0, 6.54, 1.22, 1.72)
    for q in [-1, 1]:
        box('titanium', q*3.03, 4.5, 0, 1.04, 2.15, 1.45)
        box('iron', q*3.03, 3.68, 0, 1.71, .42, 2.23)
        box('graphite', q*6.46, -1, 0, 1.24, 8.34, 7.47)
        for s in [-1, 1]:
            box('iron', q*6.32, -.84+s*3.93, 0, 1.78, 1.37, 7.68)
            box('silver', q*4.12, 1.32, s*3.74, 1.53, 2.5, .6)
            box('ink', q*4.12, 1.51, s*4.08, .81, .46, .23)
            box('titanium', q*6.4, -4.74, s*3.88, .58, .61, .16)
        # Raised off-white cross on the enamel face.
        box('bone', 0, -1.65, q*3.65, 1.54, 4.68, .39)
        box('bone', 0, -1.65, q*3.68, 4.72, 1.51, .38)
    m.save('servo_repair_kit', .52, 4, .75)


def stand():
    m = Model()
    box = m.box
    for q in [-1, 1]:
        box('ink', q*4.14, -6, 0, 2.43, 1.47, 8.67)
        box('titanium', q*4.14, -5.06, 0, 2.16, .61, 8.31)
        box('iron', q*4.14, .08, 0, 1.68, 10.49, 2.72)
        box('silver', q*4.14, .13, 0, 1.12, 11.46, 1.14)
        box('slate', q*4.14, 2.84, 0, 2.36, 2.53, 3.16)
        box('yellow', q*4.14, 3.61, 0, 2.46, .63, 3.28)
        box('brass', q*3.54, -2.28, 0, .72, 4.16, .88)
        for s in [-1, 1]:
            box('graphite', q*4.14, 2.65, s*1.67, 1.54, 1.49, .52)
            box('titanium', q*4.14, 2.65, s*1.98, .74, .68, .29)
            box('yellow', q*4.14, -5.69, s*4.34, 2.37, .56, .23)
            box('blue', q*4.14, -3.28, s*1.91, 1.01, 4.11, .75, s*-22.5, 'x')
    box('iron', 0, -4.71, 0, 8.27, 1.26, 2.46)
    box('slate', 0, 5.64, 0, 11.32, 1.91, 3.04)
    box('titanium', 0, 6.73, 0, 11.51, .48, 3.19)
    for q in [-1, 1]:
        for i in range(5):
            box('yellow', -3.34+i*1.67, 5.64, q*1.59, .82, 1.49, .17, -22.5, 'z')
    box('rubber', 0, 4.25, 0, 2.45, 1.44, 2.35)
    box('copper', 0, 2.98, 0, 1.34, 1.48, 1.42)
    m.save('stand', .54, 5, .72)


if __name__ == '__main__':
    atlas()
    core(False)
    core(True)
    battery()
    battery('advanced_cell', 'blue', 'teal', 'teal', 2)
    battery('elite_cell', 'wine', 'yellow', 'honey', 3)
    kit()
    stand()
