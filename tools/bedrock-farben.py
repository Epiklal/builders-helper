# Durchschnittsfarben aus dem Client-Jar -> naechste Vanilla-Stufe/-Treppe fuer jeden BauHilfe-Block (Bedrock-Ersatz)
import sys, json, zipfile, io, math
from PIL import Image
jar = zipfile.ZipFile(sys.argv[1]); out = sys.argv[2]
mats = [l.strip() for l in open(sys.argv[3]) if l.strip()]          # BauHilfe-Liste (Reihenfolge egal)
allblocks = [l.split('\t')[0] for l in open(sys.argv[4]) if '\t' in l]
def js(p):
    try: return json.loads(jar.read(p))
    except KeyError: return None
def model_textures(name, seen=0):
    m = js(f'assets/minecraft/models/{name}.json') if '/' in name else js(f'assets/minecraft/models/block/{name}.json')
    if m is None or seen > 8: return {}, None
    tex = dict(m.get('textures', {})); par = m.get('parent')
    elems = m.get('elements')
    if par:
        p = par.replace('minecraft:', '')
        ptex, pel = model_textures(p, seen + 1)
        ptex.update(tex); tex = ptex
        if elems is None: elems = pel
    return tex, elems
def resolve(tex, k, d=0):
    v = tex.get(k)
    while isinstance(v, str) and v.startswith('#') and d < 10: v = tex.get(v[1:]); d += 1
    return v
cache = {}
def avg_png(path):
    if path in cache: return cache[path]
    p = 'assets/minecraft/textures/' + path.replace('minecraft:', '') + '.png'
    try: im = Image.open(io.BytesIO(jar.read(p))).convert('RGBA')
    except KeyError: cache[path] = None; return None
    w, h = im.size; im = im.crop((0, 0, w, w))   # animierte Texturen: erstes Bild
    px = list(im.getdata()); s = [0, 0, 0]; n = 0
    for r, g, b, a in px:
        if a < 128: continue
        s[0] += r; s[1] += g; s[2] += b; n += 1
    cache[path] = None if n == 0 else tuple(c / n for c in s); return cache[path]
def block_color(block):
    bs = js(f'assets/minecraft/blockstates/{block}.json')
    if bs is None: return None
    v = bs.get('variants'); model = None
    if v:
        first = list(v.values())[0]; model = (first[0] if isinstance(first, list) else first)['model']
    elif bs.get('multipart'):
        a = bs['multipart'][0]['apply']; model = (a[0] if isinstance(a, list) else a)['model']
    if not model: return None
    tex, elems = model_textures(model.replace('minecraft:', '').replace('block/', ''))
    # Flaechen gewichten: Oberseite 0.4, Seiten zusammen 0.6 (so sieht man eine Stufe meist)
    faces = {}; tinted = set()
    if elems:
        for el in elems:
            for f, fd in el.get('faces', {}).items():
                t = fd.get('texture', '')
                k = t[1:] if t.startswith('#') else t
                if f in faces and 'tintindex' in fd: tinted.add(k)
                faces.setdefault(f, k)
                if 'tintindex' in fd: tinted.add(k)
    TINT = {'cherry_leaves': (255, 255, 255), 'pale_oak_leaves': (255, 255, 255), 'azalea_leaves': (255, 255, 255), 'flowering_azalea_leaves': (255, 255, 255), 'red_poplar_leaves': (255, 255, 255), 'orange_poplar_leaves': (255, 255, 255), 'yellow_poplar_leaves': (255, 255, 255), 'spruce_leaves': (0x61, 0x99, 0x61), 'birch_leaves': (0x80, 0xA7, 0x55), 'mangrove_leaves': (0x92, 0xC2, 0x34)}
    tint = TINT.get(block, (0x91, 0xBD, 0x59) if block in ('grass_block',) else (0x77, 0xAB, 0x2F))
    cols = []
    def add(key, wgt):
        t = resolve(tex, key) if key in tex else key
        if isinstance(t, str) and not t.startswith('#'):
            c = avg_png(t)
            if c and key in tinted: c = tuple(c[i] * tint[i] / 255 for i in range(3))
            if c: cols.append((c, wgt))
    if faces:
        for f, k in faces.items():
            add(k, 0.4 if f == 'up' else (0.0 if f == 'down' else 0.15))
    else:
        for k in tex:
            if k != 'particle': add(k, 1)
    if not cols:
        c = avg_png('block/' + block)
        return c
    tw = sum(w for _, w in cols) or 1
    return tuple(sum(c[i] * w for c, w in cols) / tw for i in range(3))
def lab(c):
    def f(u):
        u /= 255; return ((u + 0.055) / 1.055) ** 2.4 if u > 0.04045 else u / 12.92
    r, g, b = map(f, c)
    x = (r * .4124 + g * .3576 + b * .1805) / .95047; y = r * .2126 + g * .7152 + b * .0722; z = (r * .0193 + g * .1192 + b * .9505) / 1.08883
    g3 = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    return (116 * g3(y) - 16, 500 * (g3(x) - g3(y)), 200 * (g3(y) - g3(z)))
slabs = [b for b in allblocks if b.endswith('_slab') and b != 'petrified_oak_slab']
stairs = set(b for b in allblocks if b.endswith('_stairs'))
cand_slab = {}; cand_stairs = {}
for s in slabs:
    c = block_color(s)
    if c: cand_slab[s] = lab(c)
for s in stairs:
    c = block_color(s)
    if c: cand_stairs[s] = lab(c)
res = []
for m in mats:
    c = block_color(m)
    if c is None: res.append((m, None, None)); continue
    L = lab(c)
    best = lambda cands: min(cands, key=lambda k: math.dist(cands[k], L))
    res.append((m, best(cand_slab), best(cand_stairs)))
with open(out, 'w') as f:
    f.write('# BauHilfe: Bedrock-Ersatz (naechste Farbe aus den Client-Texturen 26.3). material=stufe,treppe\n')
    for m, s, t in res: f.write(f'{m}={s},{t}\n')
print(len(res), 'Bloecke,', sum(1 for r in res if r[1] is None), 'ohne Farbe')
