"""Export axis-aligned per-face UVs and embedded textures from the three Blockbench projects."""
import base64
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/powerarmor'


def mirror(position):
    x, y, z = position
    return [-x, y, z]


def convert_cube(cube):
    left, bottom, back = cube['from']
    right, top, front = cube['to']
    x, y, z = cube['rotation']
    faces = {}
    for name, face in cube['faces'].items():
        assert face.get('texture') == 0 and not face.get('rotation')
        u, v, u2, v2 = face['uv']
        side = {'east': 'west', 'west': 'east'}.get(name, name)
        faces[side] = {'uv': [u2, v], 'uv_size': [u - u2, v2 - v]}
    return {'origin': [-right, bottom, back],
            'size': [round(n, 5) for n in (right-left, top-bottom, front-back)],
            'pivot': mirror(cube['origin']), 'rotation': [-x, -y, z], 'uv': faces}


def export(model):
    project = json.loads((ROOT / 'art' / (model + '.bbmodel')).read_text(encoding='utf8'))
    name = project['model_identifier']
    groups = {g['uuid']: g for g in project['groups']}
    elements = {e['uuid']: e for e in project['elements']}
    bones = []

    def visit(node, parent=None):
        group = groups[node['uuid']]
        bone = {'name': group['name'], 'pivot': mirror(group['origin']), 'cubes': []}
        if parent:
            bone['parent'] = parent
        bones.append(bone)
        for child in node['children']:
            if isinstance(child, str):
                bone['cubes'].append(convert_cube(elements.pop(child)))
            else:
                visit(child, group['name'])

    for root in project['outliner']:
        visit(root)
    assert not elements
    texture, = project['textures']
    image = base64.b64decode(texture['source'].split(',', 1)[1], validate=True)
    (ASSETS / 'textures/entity' / (name + '.png')).write_bytes(image)
    description = {'identifier': 'geometry.' + name,
                   'texture_width': texture['uv_width'], 'texture_height': texture['uv_height'],
                   'visible_bounds_width': 3, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.25, 0]}
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{'description': description, 'bones': bones}]}
    (ASSETS / 'geo' / (name + '.geo.json')).write_bytes((json.dumps(geo, separators=(',', ':'))+'\n').encode())


if __name__ == '__main__':
    for series in ['T-51b', 'X-01', 'Raider']:
        export(series)
