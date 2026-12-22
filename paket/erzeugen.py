# Baut das BauHilfe-Texturpaket (fuer Java 1.21.11 bis 26.3, Paketformat 75-97):
#  - Basis-Bloecke unter durchsichtigen BauHilfe-Stufen/-Treppen (Glas, Blaetter, Eis ...) unsichtbar
#    (versteinerte Eichenstufe, gewachste oxidierte geschnittene Kupfertreppe; echte stellt BauHilfe um)
#  - echte Stufen-/Treppenmodelle fuer alle BauHilfe-Materialien (Pixel so gross wie beim Block)
#   python3 -I erzeugen.py CLIENT-26.3.jar blocks.json ../src/main/java/de/bauhilfe/CustomMaterials.java dist/buildershelper-pack.zip
# Schreibt auch ../src/main/resources/paket-modelle.txt (Materialien mit Modell; BauHilfe neu bauen!)
import sys, json, zipfile, hashlib, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import modelle
jar, blocks, src, out = sys.argv[1:5]
F = {}
def put(p, o): F[p] = json.dumps(o, indent=1)
# Ab Paketformat 65 (1.21.9) nur noch min_format/max_format; pack_format und supported_formats lehnt der Client ab.
put('pack.mcmeta', {'pack': {'description': "Builder's Helper: slabs, stairs and glass",
                             'min_format': 75, 'max_format': 97}})
put('assets/nextlvl/models/block/unsichtbar.json', {'textures': {'particle': 'minecraft:block/glass'}, 'elements': []})
for b in ('petrified_oak_slab', 'waxed_oxidized_cut_copper_stairs'):
    put('assets/minecraft/blockstates/%s.json' % b, {'variants': {'': {'model': 'nextlvl:block/unsichtbar'}}})
files, ok, skipped = modelle.generate(jar, blocks, src)
F.update(files)
# Texturen, die in 26.x umbenannt wurden: fuer aeltere Clients (Paketformat 75-87) dieselben Modelle mit den alten
# Namen in einem Overlay-Ordner. Neuere Clients ignorieren ihn.
OLD_NAMES = {'minecraft:block/purpur_pillar_side': 'minecraft:block/purpur_pillar',
             'minecraft:block/quartz_pillar_side': 'minecraft:block/quartz_pillar'}
OVERLAY = 'bis_1_21_11'
for p, text in list(F.items()):
    if any('"%s"' % n in text for n in OLD_NAMES):
        for n, o in OLD_NAMES.items():
            text = text.replace('"%s"' % n, '"%s"' % o)
        F[OVERLAY + '/' + p] = text
meta = json.loads(F['pack.mcmeta'])
meta['overlays'] = {'entries': [{'min_format': 75, 'max_format': 87, 'directory': OVERLAY}]}
F['pack.mcmeta'] = json.dumps(meta, indent=1)
res = os.path.join(os.path.dirname(os.path.abspath(src)), '../../../resources/paket-modelle.txt')
with open(os.path.normpath(res), 'w') as f:
    f.write('# Materialien mit Stufen-/Treppenmodell im BauHilfe-Paket (von paket/erzeugen.py)\n')
    f.write('\n'.join(ok) + '\n')
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for p in sorted(F): z.writestr(zipfile.ZipInfo(p, (2026, 12, 21, 0, 0, 0)), F[p], zipfile.ZIP_DEFLATED)
print(len(ok), 'Materialien mit Modell,', len(skipped), 'ohne:', skipped)
print(len(F), 'Dateien,', os.path.getsize(out), 'Byte, sha1', hashlib.sha1(open(out, 'rb').read()).hexdigest())
