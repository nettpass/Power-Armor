"""Export axis-aligned per-face UVs and embedded textures from the Blockbench projects."""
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


def export(model, tall=False):
    project = json.loads((ROOT / 'art' / ('tall' if tall else '') / (model + '.bbmodel')).read_text(encoding='utf8'))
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
    texture_path = ASSETS / 'textures/entity' / (name.removesuffix('_tall') + '.png')
    if tall:
        # Both geometries share a single atlas.
        assert texture_path.read_bytes() == image, model
    else:
        texture_path.write_bytes(image)
    description = {'identifier': 'geometry.' + name,
                   'texture_width': texture['uv_width'], 'texture_height': texture['uv_height'],
                   'visible_bounds_width': 3, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.25, 0]}
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{'description': description, 'bones': bones}]}
    (ASSETS / 'geo' / (name + '.geo.json')).write_bytes((json.dumps(geo, separators=(',', ':'))+'\n').encode())


    return project


def opening(project):
    # Mirror Blockbench's X axis, as for the runtime geometry. A reflection
    # reverses rotations around Y and Z. The game maps hatch progress onto this clip.
    clip = next(a for a in project['animations'] if a['name'] == 'open')
    bones = {}
    for track in clip['animators'].values():
        channels = bones[track['name']] = {}
        for frame in track['keyframes']:
            channel = frame['channel']
            x, y, z = (float(frame['data_points'][0][key]) for key in 'xyz')
            channels.setdefault(channel, {})[str(frame['time'])] = (
                [-x, y, z] if channel == 'position' else [x, -y, -z])
    return {'loop': False, 'animation_length': clip['length'], 'bones': bones}


if __name__ == '__main__':
    for series in ['T-51b', 'X-01', 'Raider']:
        export(series)

    clips = [opening(export(series, tall=True)) for series in ['T-45', 'T-60', 'T-51b', 'X-01', 'Raider']]
    assert all(clip == clips[0] for clip in clips)
    animation = {'format_version': '1.8.0', 'animations': {'open_tall': clips[0]}}
    (ASSETS / 'animations/powerarmor_tall.animation.json').write_bytes(
        (json.dumps(animation, separators=(',', ':')) + '\n').encode())
