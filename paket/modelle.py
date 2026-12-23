# Erzeugt fuer jedes BauHilfe-Material echte Stufen-/Treppenmodelle (Item-Modelle fuer Item-Displays).
# Die Textur wird wie bei Vanilla-Stufen nur angeschnitten, nicht verkleinert -> Pixel so gross wie beim Block.
# Grundlage: das Blockmodell des Standardzustands aus dem 26.3-Client, auf die Form zugeschnitten.
#   python3 -I modelle.py CLIENT.jar blocks.json CustomMaterials.java  -> gibt {pfad: json} als Modul-Funktion
import json, re, zipfile

COLORS = ["WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY", "LIGHT_GRAY", "CYAN",
          "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"]
WOODS = ["OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK"]
EPS = 0.08  # Aussenflaechen 0,005 Bloecke groesser (verdecken die Basis darunter, kein Flackern)
# Materialien, deren Anzeige sich im Spiel aendert (Lampen an/aus) -> bleiben Wuerfel


def material_list(java_src):
    s = open(java_src, encoding="utf-8").read()
    l = [c + "_WOOL" for c in COLORS] + ["TERRACOTTA"] + [c + "_TERRACOTTA" for c in COLORS]
    l += [w + "_LOG" for w in WOODS] + ["CRIMSON_STEM", "WARPED_STEM"]
    l += ["STRIPPED_" + w + "_LOG" for w in WOODS] + ["STRIPPED_CRIMSON_STEM", "STRIPPED_WARPED_STEM"]
    l += [w + "_WOOD" for w in WOODS] + ["CRIMSON_HYPHAE", "WARPED_HYPHAE"]
    l += ["STRIPPED_" + w + "_WOOD" for w in WOODS] + ["STRIPPED_CRIMSON_HYPHAE", "STRIPPED_WARPED_HYPHAE"]
    l += ["GLOWSTONE", "SEA_LANTERN", "SHROOMLIGHT", "OCHRE_FROGLIGHT", "VERDANT_FROGLIGHT", "PEARLESCENT_FROGLIGHT"]
    l += [c + "_CONCRETE" for c in COLORS]
    i = s.index("ab hier: Version 2")
    j = s.index("LIST = Collections")
    l += re.findall(r'"([A-Z_]+)"', s[i:j])
    return l


class Jar:
    def __init__(self, path):
        self.z = zipfile.ZipFile(path)
        self.cache = {}

    def json(self, p):
        if p not in self.cache:
            try:
                self.cache[p] = json.loads(self.z.read(p))
            except KeyError:
                self.cache[p] = None
        return self.cache[p]

    def model(self, ref):
        ns, path = (ref.split(":", 1) + [None])[:2] if ":" in ref else ("minecraft", ref)
        return self.json("assets/%s/models/%s.json" % (ns, path))

    def resolve(self, ref):
        """Elemente + Texturen ueber die Eltern-Kette."""
        tex, elements, chain = {}, None, ref
        while chain:
            m = self.model(chain)
            if m is None:
                return None, None
            for k, v in m.get("textures", {}).items():
                tex.setdefault(k, v)
            if elements is None and "elements" in m:
                elements = m["elements"]
            chain = m.get("parent")
        return elements, tex


CUBE = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: {"texture": "#all"} for d in
                                                            ("down", "up", "north", "south", "west", "east")}}]


def state_parts(jar, blocks, name, extra=None):
    """Teile des Standardzustands: Liste (Elemente, Texturen), Drehung (x, y) oder (None, Grund)."""
    props = {}
    for st in blocks["minecraft:" + name]["states"]:
        if st.get("default"):
            props = dict(st.get("properties", {}))
    props.update(extra or {})
    if name.endswith("mushroom_block") or name == "mushroom_stem":
        return [(CUBE, {"all": "minecraft:block/" + name, "particle": "minecraft:block/" + name})], (0, 0)
    bs = jar.json("assets/minecraft/blockstates/%s.json" % name)
    if not bs:
        return None, "kein Blockzustand"
    refs = []
    if "variants" in bs:
        for key, v in bs["variants"].items():
            if all(props.get(kv.split("=")[0]) == kv.split("=")[1] for kv in key.split(",") if kv):
                refs.append(v[0] if isinstance(v, list) else v)
                break
    else:
        def match(when):
            if "OR" in when:
                return any(match(w) for w in when["OR"])
            if "AND" in when:
                return all(match(w) for w in when["AND"])
            return all(props.get(k) in str(v).split("|") for k, v in when.items())
        for part in bs["multipart"]:
            if "when" not in part or match(part["when"]):
                a = part["apply"]
                refs.append(a[0] if isinstance(a, list) else a)
    if not refs:
        return None, "kein passender Zustand"
    rots = {(r.get("x", 0), r.get("y", 0)) for r in refs}
    if len(rots) != 1:
        return None, "Teile verschieden gedreht"
    parts = []
    for r in refs:
        elements, tex = jar.resolve(r["model"])
        if not elements:
            # Block mit eigenem Zeichner (Shulkerkiste): Wuerfel mit der Partikel-Textur
            if tex and "particle" in tex:
                elements, tex = CUBE, {"all": tex["particle"], "particle": tex["particle"]}
            else:
                continue
        parts.append((elements, tex))
    if not parts:
        return None, "keine Elemente"
    return parts, rots.pop()


def rot_x(v, deg):
    x, y, z = v
    for _ in range((deg // 90) % 4):
        x, y, z = x, -z, y  # Rx(+90), rechtshaendig
    return (x, y, z)


def rot_y(v, deg):
    x, y, z = v
    for _ in range((deg // 90) % 4):
        x, y, z = z, y, -x  # Ry(+90), rechtshaendig
    return (x, y, z)


def model_cells(world_cells, rot):
    """Halbwuerfel der Form im Modell-Raum: Welt = Ry(-y) Rx(-x) Modell -> Modell = Rx(x) Ry(y) Welt."""
    rx, ry = rot
    out = set()
    for c in world_cells:
        v = tuple(2 * k - 1 for k in c)  # Mittelpunkt in -1/+1
        v = rot_x(rot_y(v, ry), rx)
        out.add(tuple((k + 1) // 2 for k in v))
    return out


# Richtung -> (u-Achse, u steigt mit Koordinate?, v-Achse, v steigt mit Koordinate?)
FACE = {"down": (0, True, 2, False), "up": (0, True, 2, True), "north": (0, False, 1, False),
        "south": (0, True, 1, False), "west": (2, True, 1, False), "east": (2, False, 1, False)}
NORMAL = {"down": (1, -1), "up": (1, 1), "north": (2, -1), "south": (2, 1), "west": (0, -1), "east": (0, 1)}


def default_uv(face, f, t):
    ua, uinc, va, vinc = FACE[face]
    u = (f[ua], t[ua]) if uinc else (16 - t[ua], 16 - f[ua])
    v = (f[va], t[va]) if vinc else (16 - t[va], 16 - f[va])
    return [u[0], v[0], u[1], v[1]]


def crop_uv(face, uv, f, t, nf, nt, rotation=0):
    """UV eines zugeschnittenen Flaechenstuecks. rotation = Drehung der Textur auf der Flaeche (0/90/180/270)."""
    ua, uinc, va, vinc = FACE[face]
    frac = []
    for axis, inc in ((ua, uinc), (va, vinc)):
        span = t[axis] - f[axis]
        if span == 0:
            frac.append((0.0, 1.0))
        elif inc:
            frac.append(((nf[axis] - f[axis]) / span, (nt[axis] - f[axis]) / span))
        else:
            frac.append(((t[axis] - nt[axis]) / span, (t[axis] - nf[axis]) / span))
    (s0, s1), (t0, t1) = frac
    # Flaechen-Bruchteil -> Textur-Bruchteil (Textur ist um "rotation" im Uhrzeigersinn gedreht)
    r = (rotation // 90) % 4
    if r == 1:
        (s0, s1), (t0, t1) = (t0, t1), (1 - s1, 1 - s0)
    elif r == 2:
        (s0, s1), (t0, t1) = (1 - s1, 1 - s0), (1 - t1, 1 - t0)
    elif r == 3:
        (s0, s1), (t0, t1) = (1 - t1, 1 - t0), (s0, s1)
    U0, V0, U1, V1 = uv
    out = [U0 + (U1 - U0) * s0, V0 + (V1 - V0) * t0, U0 + (U1 - U0) * s1, V0 + (V1 - V0) * t1]
    return [round(x, 4) for x in out]


def shape_cells(key):
    """Belegte Halbwuerfel (x,y,z in 0/1) einer Form."""
    cells = set()
    def box(x, y, z):
        for cx in x:
            for cy in y:
                for cz in z:
                    cells.add((cx, cy, cz))
    if key.startswith("m"):
        # Teilform als Maske (Bit x | y<<1 | z<<2, wie PackModels.bit): Gras/Erde getrennt je Viertel-Saeule
        mask = int(key[1:], 16)
        return {(x, y, z) for x in (0, 1) for y in (0, 1) for z in (0, 1) if mask >> (x | y << 1 | z << 2) & 1}
    if key.startswith("v"):
        # Hochkant-Treppe: ganzer Block ohne senkrechte Viertel-Saeule (wie VerticalStairs, rot 0-3)
        miss = {"v0": (0, 1), "v1": (1, 1), "v2": (1, 0), "v3": (0, 0)}[key]
        box((0, 1), (0, 1), (0, 1))
        return {c for c in cells if (c[0], c[2]) != miss}
    if key in ("d", "u", "n", "s", "w", "e"):
        rng = {"d": ((0, 1), (0,), (0, 1)), "u": ((0, 1), (1,), (0, 1)), "n": ((0, 1), (0, 1), (0,)),
               "s": ((0, 1), (0, 1), (1,)), "w": ((0,), (0, 1), (0, 1)), "e": ((1,), (0, 1), (0, 1))}[key]
        box(*rng)
        return cells
    _, facing, half, shape = key.split("_")
    slab_y, step_y = ((0,), (1,)) if half == "b" else ((1,), (0,))
    box((0, 1), slab_y, (0, 1))
    side = {"n": (None, 0), "s": (None, 1), "w": (0, None), "e": (1, None)}
    ccw = {"n": "w", "w": "s", "s": "e", "e": "n"}
    cw = {v: k for k, v in ccw.items()}

    def half_cells(d):
        x, z = side[d]
        return {(cx, cz) for cx in (0, 1) for cz in (0, 1) if (x is None or cx == x) and (z is None or cz == z)}
    f = half_cells(facing)
    if shape == "s":
        top = f
    elif shape == "ol":
        top = f & half_cells(ccw[facing])
    elif shape == "or":
        top = f & half_cells(cw[facing])
    elif shape == "il":
        top = f | half_cells(ccw[facing])
    else:  # ir
        top = f | half_cells(cw[facing])
    for cx, cz in top:
        cells.add((cx, step_y[0], cz))
    return cells


KEYS = ["d", "u", "n", "s", "w", "e", "v0", "v1", "v2", "v3"] + ["st_%s_%s_%s" % (f, h, s) for f in "nesw" for h in "bt"
                                         for s in ("s", "il", "ir", "ol", "or")]


def resolve_tex(tex, v, depth=0):
    if isinstance(v, dict):  # {"sprite": ..., "force_translucent": ...}
        v = dict(v)
        v["sprite"] = resolve_tex(tex, v.get("sprite", "minecraft:missingno"), depth + 1)
        return v
    while isinstance(v, str) and v.startswith("#") and depth < 10:
        v = tex.get(v[1:], "minecraft:missingno")
        depth += 1
    return resolve_tex(tex, v, depth + 1) if isinstance(v, dict) and depth < 10 else v


# Gras & Co.: Seitentextur mit Grasrand, der Rand soll an jeder freien Oberkante sitzen (auch auf halber Hoehe)
FRINGE_MATS = {"GRASS_BLOCK", "PODZOL", "MYCELIUM", "CRIMSON_NYLIUM", "WARPED_NYLIUM"}
SIDES = ("north", "south", "west", "east")


def boxes_of(cells):
    """Halbwuerfel zu Quadern zusammenfassen (weniger Flaechen fuer den Client). Nur Saeulen mit gleicher Belegung
    in der Hoehe kommen in einen Quader, damit der Grasrand (fringe) je Quader gleich bleibt."""
    cols = {}
    for x, y, z in cells:
        cols.setdefault((x, z), set()).add(y)
    pats = {}
    for col, ys in cols.items():
        pats.setdefault((min(ys), max(ys)), set()).add(col)
    out = []
    for (y0, y1), cs in pats.items():
        if len(cs) == 4:
            rects = [((0, 0), (1, 1))]
        else:
            rects = []
            for z in (0, 1):
                if {(0, z), (1, z)} <= cs:
                    rects.append(((0, z), (1, z)))
                    cs = cs - {(0, z), (1, z)}
            for x in (0, 1):
                if {(x, 0), (x, 1)} <= cs:
                    rects.append(((x, 0), (x, 1)))
                    cs = cs - {(x, 0), (x, 1)}
            rects += [(c, c) for c in sorted(cs)]
        out += [((x0, y0, z0), (x1, y1, z1)) for (x0, z0), (x1, z1) in rects]
    return sorted(out)


def _cell_range(lo, hi, a, b):
    """Zellen (0/1) entlang einer Achse, die das Stueck a..b (Pixel) im Quader lo..hi beruehrt."""
    c0 = min(int(a // 8), 1)
    c1 = min(int((b - 1e-6) // 8), 1) if b > a else c0
    return range(max(lo, c0), min(hi, c1) + 1)


def build_model(parts, key, rot, fringe=False):
    """parts: [(Elemente, Texturen)] des Blockmodells; rot: Drehung des Blockzustands (macht BauHilfe am Display).
    fringe: Seitentextur je Viertel-Saeule so verschieben, dass ihr oberer Rand an der Oberkante der Saeule liegt."""
    cells = model_cells(shape_cells(key), rot)
    boxes = boxes_of(cells)
    out, textures = [], {}
    for pi, (elements, tex) in enumerate(parts):
        def tref(v):
            name = "p%d_%s" % (pi, v[1:]) if v.startswith("#") else "p%d_direct_%d" % (pi, len(textures))
            if name not in textures:
                textures[name] = resolve_tex(tex, v)
            return "#" + name
        for el in elements:
            f, t = el["from"], el["to"]
            rotated = el.get("rotation") and el["rotation"].get("angle", 0) != 0
            if rotated:
                # schraeges Element (Pflanze o.ae.): nur ganz behalten, wenn es komplett in der Form liegt
                inside = all((cx, cy, cz) in cells for cx in {int(f[0] >= 8), int(t[0] > 8)}
                             for cy in {int(f[1] >= 8), int(t[1] > 8)} for cz in {int(f[2] >= 8), int(t[2] > 8)})
                if inside:
                    e = json.loads(json.dumps(el))
                    for fc in e["faces"].values():
                        fc["texture"] = tref(fc["texture"])
                        fc.pop("cullface", None)
                    out.append(e)
                continue
            for bl, bh in boxes:
                lo = [bl[i] * 8 for i in range(3)]
                hi = [(bh[i] + 1) * 8 for i in range(3)]
                nf = [max(f[i], lo[i]) for i in range(3)]
                nt = [min(t[i], hi[i]) for i in range(3)]
                if any(nf[i] > nt[i] or (nf[i] == nt[i] and f[i] != t[i]) for i in range(3)):
                    continue
                faces = {}
                ef, et = list(nf), list(nt)
                for name, fc in el["faces"].items():
                    axis, sign = NORMAL[name]
                    plane = nt[axis] if sign > 0 else nf[axis]
                    orig = t[axis] if sign > 0 else f[axis]
                    if plane != orig:
                        # Schnittflaeche: weg, wenn alle Halbwuerfel dahinter auch zur Form gehoeren
                        k = bh[axis] + 1 if sign > 0 else bl[axis] - 1
                        if 0 <= k <= 1:
                            o1, o2 = [i for i in range(3) if i != axis]
                            behind = []
                            for u in _cell_range(bl[o1], bh[o1], nf[o1], nt[o1]):
                                for w in _cell_range(bl[o2], bh[o2], nf[o2], nt[o2]):
                                    n = [0, 0, 0]
                                    n[axis], n[o1], n[o2] = k, u, w
                                    behind.append(tuple(n))
                            if behind and all(n in cells for n in behind):
                                continue
                    uv = fc.get("uv") or default_uv(name, f, t)
                    r = fc.get("rotation", 0)
                    cf, ct = nf, nt
                    if fringe and name in SIDES and f[1] == 0 and t[1] == 16 and rot == (0, 0):
                        # Saeule endet schon auf halber Hoehe -> Textur um 8 nach unten schieben (Rand oben)
                        shift = 0 if bh[1] == 1 else 8
                        cf, ct = list(nf), list(nt)
                        cf[1] += shift
                        ct[1] += shift
                    nfc = {"uv": crop_uv(name, uv, f, t, cf, ct, r), "texture": tref(fc["texture"])}
                    if r:
                        nfc["rotation"] = r
                    if "tintindex" in fc:
                        nfc["tintindex"] = fc["tintindex"]
                    faces[name] = nfc
                    inner = f[axis] > 0 or t[axis] < 16
                    if plane != orig and inner:
                        # Schnitt durch ein inneres Element (Schleim-Kern, Leuchtfeuer): etwas nach innen, sonst
                        # liegt es genau auf der Schnittflaeche der Huelle und flackert
                        if sign > 0:
                            et[axis] = nt[axis] - EPS
                        else:
                            ef[axis] = nf[axis] + EPS
                    # Aussenflaechen liegen genau auf der Blockgrenze: die Basis darunter ist mit Paket unsichtbar
                    # (CustomMaterials.hiddenBase), Zellen und Hochkant-Treppen stehen auf Barrieren. Ein Ueberstand
                    # wuerde mit dem Display im Nachbarblock auf derselben Ebene liegen und an den Fugen flackern.
                if faces:
                    e = {"from": [round(x, 4) for x in ef], "to": [round(x, 4) for x in et], "faces": faces}
                    for k in ("shade", "light_emission"):
                        if k in el:
                            e[k] = el[k]
                    out.append(e)
    if "particle" in parts[0][1]:
        textures["particle"] = resolve_tex(parts[0][1], parts[0][1]["particle"])
    return {"textures": textures, "elements": out}


# Gras & Co. und ihr Boden: Teilformen, damit nur verdeckte Viertel Erde zeigen (PackModels.spawnShape)
MASK_MATS = {"GRASS_BLOCK", "PODZOL", "MYCELIUM", "CRIMSON_NYLIUM", "WARPED_NYLIUM", "DIRT", "NETHERRACK"}
MASK_KEYS = ["m%02x" % i for i in range(1, 256)]


def _half_mask(side):
    axis, hi = {"D": (1, 0), "U": (1, 1), "N": (2, 0), "S": (2, 1), "W": (0, 0), "E": (0, 1)}[side]
    return sum(1 << (x | y << 1 | z << 2) for x in (0, 1) for y in (0, 1) for z in (0, 1) if (x, y, z)[axis] == hi)


# Waagerechte + Hochkant-Stufe in einem Block (L-Form): die zweite Haelfte ist ein Viertel-Balken (SlabCells)
BEAM_KEYS = sorted({"m%02x" % (_half_mask(a) & ~_half_mask(b)) for a in "DUNSWE" for b in "DUNSWE"
                    if a != b and _half_mask(a) & _half_mask(b)})


# Zusaetzliche Zustaende (Anzeige wechselt im Spiel): Schluessel-Endung -> Eigenschaften
EXTRA = {"REDSTONE_LAMP": {"_an": {"lit": "true"}}}
for _b in ("", "EXPOSED_", "WEATHERED_", "OXIDIZED_"):
    for _w in ("", "WAXED_"):
        EXTRA[_w + _b + "COPPER_BULB"] = {"_an": {"lit": "true"}, "_p": {"powered": "true"},
                                          "_an_p": {"lit": "true", "powered": "true"}}


# Eine Entity fuer alle Spieler (WoolSlabs/WoolStairs): das Item-Display zeigt den normalen Block-Gegenstand, auf
# die Stufen-Haelfte gestaucht (ohne Paket: flacher Block). Das Paket ersetzt den Gegenstand ueber custom_model_data
# durch das echte Modell, vorher um genau diese Stauchung vergroessert -> sieht aus wie das normale Modell.
# Muss zu PackModels.spawnSingle passen: Skalierung (K, KY, K), Verschiebung ty, Mitte des Blocks.
SINGLE_E = 0.005                      # Aussenflaechen etwas groesser (ohne Paket liegt die Basis genau darunter)
SINGLE_K = 1 + 2 * SINGLE_E
SINGLE_KY = 0.5 + 2 * SINGLE_E
SINGLE_KEYS = ["d", "u"] + ["st_%s_%s_%s" % (f, h, s) for f in "nesw" for h in "bt" for s in ("s", "il", "ir", "ol", "or")]


def single_ty(key):
    """Verschiebung der Stufen-Haelfte (Bloecke, von der Blockmitte): unten -0,25, oben +0,25."""
    return -0.25 if key == "d" or key.split("_")[-2:-1] == ["b"] else 0.25


def stretch(model, ty):
    def tr(v, axis):
        if axis == 1:
            return round(8 + (v - 8 - 16 * ty) / SINGLE_KY, 4)
        return round(8 + (v - 8) / SINGLE_K, 4)
    m = json.loads(json.dumps(model))
    for el in m["elements"]:
        el["from"] = [tr(el["from"][i], i) for i in range(3)]
        el["to"] = [tr(el["to"][i], i) for i in range(3)]
        if "rotation" in el and "origin" in el["rotation"]:
            el["rotation"]["origin"] = [tr(el["rotation"]["origin"][i], i) for i in range(3)]
    return m


def single_ok(parts, rot, mat):
    """Nur ohne schraege Elemente (wuerden beim Strecken verzerrt), ohne Kippen und ohne wechselnde Anzeige."""
    if rot[0] != 0 or mat in EXTRA:
        return False
    return not any(el.get("rotation") and el["rotation"].get("angle", 0) != 0 and el["rotation"].get("axis") != "y"
                   for elements, _ in parts for el in elements)


def generate(jar_path, blocks_json, java_src):
    jar = Jar(jar_path)
    blocks = json.load(open(blocks_json))
    files, ok, skipped = {}, [], {}
    for mat in material_list(java_src):
        name = mat.lower()
        variants = {"": None}
        variants.update(EXTRA.get(mat, {}))
        models, rot0, why, single = {}, None, None, False
        for suffix, extra in variants.items():
            parts, rot = state_parts(jar, blocks, name, extra)
            if parts is None:
                why = rot
                break
            if rot0 is None:
                rot0 = rot
            for key in KEYS + (MASK_KEYS if mat in MASK_MATS else BEAM_KEYS):
                models[key + suffix] = build_model(parts, key, rot, mat in FRINGE_MATS)
            if suffix == "" and single_ok(parts, rot, mat):
                single = True
        if why:
            skipped[mat] = why
            continue
        tints = None
        item = jar.json("assets/minecraft/items/%s.json" % name)
        if item and item.get("model", {}).get("type") == "minecraft:model":
            tints = item["model"].get("tints")
        cases = []
        for key, m in models.items():
            files["assets/nextlvl/models/bh/%s/%s.json" % (name, key)] = json.dumps(m, separators=(",", ":"))
            case = {"type": "minecraft:model", "model": "nextlvl:bh/%s/%s" % (name, key)}
            if tints:
                case["tints"] = tints
            cases.append({"when": key, "model": case})
        files["assets/nextlvl/items/bh/%s.json" % name] = json.dumps({"model": {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases,
            "fallback": {"type": "minecraft:model", "model": "nextlvl:bh/%s/d" % name}}}, separators=(",", ":"))
        if single and item:
            # Vanilla-Gegenstand ueberschreiben: mit "x..." das gestreckte Modell, sonst unveraendert wie in Vanilla
            scases = [{"when": "x0", "model": {"type": "minecraft:empty"}}]
            for key in SINGLE_KEYS:
                files["assets/nextlvl/models/bh/%s/x%s.json" % (name, key)] = json.dumps(
                    stretch(models[key], single_ty(key)), separators=(",", ":"))
                case = {"type": "minecraft:model", "model": "nextlvl:bh/%s/x%s" % (name, key)}
                if tints:
                    case["tints"] = tints
                scases.append({"when": "x" + key, "model": case})
            vanilla = json.loads(json.dumps(item))
            vanilla["model"] = {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
                                "cases": scases, "fallback": item["model"]}
            files["assets/minecraft/items/%s.json" % name] = json.dumps(vanilla, separators=(",", ":"))
        ok.append("%s %d %d%s" % (mat, rot0[0], rot0[1], " 1" if single and item else ""))
    # Normale Minecraft-Stufen und -Treppen: hochkant (und in Zellen) als Modell mit ungedrehter Textur, damit
    # Fugen/Bretter wie beim Block daneben laufen (sonst ist es das um 90 Grad gekippte Vanilla-Modell)
    stair_keys = ["v0", "v1", "v2", "v3"] + ["st_%s_%s_%s" % (f, h, s) for f in "nesw" for h in "bt" for s in ("il", "ir")]
    slab_keys = ["d", "u", "n", "s", "w", "e"] + BEAM_KEYS
    for full in sorted(blocks):
        name = full.split(":", 1)[1]
        if not (name.endswith("_slab") or name.endswith("_stairs")):
            continue
        if name in ("petrified_oak_slab", "waxed_oxidized_cut_copper_stairs") or name.upper() in ok_names(ok):
            continue
        slab = name if name.endswith("_slab") else name[:-len("_stairs")] + "_slab"
        if "minecraft:" + slab not in blocks:
            skipped[name.upper()] = "keine passende Stufe"
            continue
        parts, rot = state_parts(jar, blocks, slab, {"type": "double"})
        if parts is None:
            skipped[name.upper()] = rot
            continue
        nm = name
        for key in (slab_keys if name.endswith("_slab") else stair_keys):
            files["assets/nextlvl/models/bh/%s/%s.json" % (nm, key)] = json.dumps(build_model(parts, key, rot),
                                                                                separators=(",", ":"))
        keys = slab_keys if name.endswith("_slab") else stair_keys
        cases = [{"when": k, "model": {"type": "minecraft:model", "model": "nextlvl:bh/%s/%s" % (nm, k)}} for k in keys]
        files["assets/nextlvl/items/bh/%s.json" % nm] = json.dumps({"model": {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0, "cases": cases,
            "fallback": {"type": "minecraft:model", "model": "nextlvl:bh/%s/%s" % (nm, keys[0])}}}, separators=(",", ":"))
        ok.append("%s %d %d" % (name.upper(), rot[0], rot[1]))
    return files, ok, skipped


def ok_names(ok):
    return {line.split()[0] for line in ok}
