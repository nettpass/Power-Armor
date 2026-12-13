"""Industrial charging dock and service lift. All dimensions in sixteenths."""
import json
from export_items import ASSETS, Model


def save(path, data):
    path = ASSETS / (path + '.json')
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(data, separators=(',', ':')) + '\n').encode())


def block(name, build, stages):
    variants = {}
    for stage in stages:
        suffix = '' if stage is None else '_' + str(stage)
        key = '' if stage is None else ',status=' + str(stage)
        m = Model()
        build(m.box, stage)
        texture = 'powerarmor:item/hardware'
        save('models/block/' + name + suffix, {
            'parent': 'minecraft:block/block', 'textures': {'particle':texture, 'metal':texture},
            'elements':m.parts})
        for i, side in enumerate(['north', 'east', 'south', 'west']):
            variants['facing=' + side + key] = {'model':'powerarmor:block/' + name + suffix, 'y':90*i}
    save('blockstates/' + name, {'variants':variants})


def stand(b, stage):
    b('ink', 0,-7.4,0, 16,1.2,16)
    b('slate', 0,-6.4,0, 14,.8,13)
    for s in [-1,1]:
        b('iron', 0,-6.4,s*7.25, 16,.8,1.5)
        for i in range(5):
            b('yellow', i*3-6,-6.33,s*7.24, 1.45,.75,1.3)
        b('rubber', s*3.5,-6.12,0, 4.6,.25,10)
        for z in range(-4,5,2):
            b('graphite',s*3.5,-5.96,z,4.2,.1,.8)
        b('iron', s*11.5,-7,0,11,2,5)
        b('graphite',s*17,-6,0,4,4,7)
        b('brass',s*17,5.5,0,2.6,21,2.6)
        b('yellow',s*17,3,0,3,12,3)
        b('silver',s*17,17,0,1.85,11,1.85)
        for y in [-3,9,15]:
            b('slate',s*17,y,0,3.6,1.25,3.6)
        b('rubber',s*18.55,7,1.45,.65,25,.68)
        b('iron',s*16,21,0,5,4,4)
        b('yellow',s*15,22.5,0,6,1.5,4.25)
        b('ink',s*16,20.7,0,5.1,1.5,4.1)
        b('mint',s*16,20.7,0,2.3,.7,4.22)
        for t in [-1,1]:
            b('silver',s*17,-4.85,t*3.5,1,1,.5)
            b('graphite',s*16,11,t*1.6,1.25,3,1.25)
            b('titanium',s*15.1,11,t*2,1.4,1.4,1)


def charger(b, stage):
    b('slate',0,0,0,14,14,14)
    for s in [-1,1]:
        b('graphite',0,s*7,0,16,2,16)
        b('brass',0,s*5.72,0,15,.6,15)
        for t in [-1,1]:
            b('iron',s*6.55,0,t*6.6,2.4,11,2.4)
            b('silver',s*6.55,4*t,0,.85,.85,15.9)
        b('ink',s*7.35,0,0,.8,7,7)
        b('copper',s*7.76,0,0,.4,5,5)
        b('rubber',s*7.91,0,0,.18,3,3)
        for z in [-4,4]:
            b('copper',s*4.2,0,z,1.1,15,1.3)
        for i in range(5):
            b('iron',s*3.3,i*2-4,7.45,3.6,1,.8)
    b('ink',0,0,-7.25,10,10,.65)
    b('titanium',0,2.65,-7.61,8,2.7,.55)
    b('graphite',0,2.6,-7.92,6,1.15,.14)
    b(['rubber','coral','honey','honey','honey','honey','mint'][stage],-4,4.4,-7.6,1,.65,.6)
    for i in range(5):
        b(('mint' if stage == 6 else 'green') if i+1 < stage else 'glass', 3.6-i*1.8,-2,-7.65,1.2,3.8,.55)


if __name__ == '__main__':
    block('stand', stand, [None])
    block('charger', charger, range(7))
    save('models/item/charger', {'parent':'powerarmor:block/charger_5'})
