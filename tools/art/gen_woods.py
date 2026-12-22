#!/usr/bin/env python3
"""
Wood asset generator for a Minecraft 26.1.2 mod.

Reads vanilla 26.1.2 assets (the extracted 26_1_2-source.zip) and your own
hand-made textures (ash/yew), then writes a complete resource tree:

  out/assets/<modid>/textures/...   recolored textures (16x16 pixel art, no smoothing)
  out/assets/<modid>/models/...     block + item models
  out/assets/<modid>/blockstates/   blockstates
  out/assets/<modid>/items/         item definitions (26.1 format)
  out/assets/<modid>/lang/en_us.json

Usage:  python3 gen_woods.py --vanilla <dir with assets/minecraft> \
            --existing <dir with your ash/yew textures/block/*.png> --out out --modid treemendous
Re-run any time; edit the WOODS table / palettes to tweak a wood.
"""
import argparse, json, os, re, shutil, sys
from PIL import Image

ap = argparse.ArgumentParser()
ap.add_argument("--vanilla", required=True)
ap.add_argument("--existing", action="append", default=[], help="dir(s) containing textures/block/*.png you already made")
ap.add_argument("--out", default="out")
ap.add_argument("--modid", default="treemendous")
args = ap.parse_args()

NS = args.modid
V = os.path.join(args.vanilla, "assets", "minecraft")
OUT = os.path.join(args.out, "assets", NS)


def H(s):
    s = s.lstrip("#")
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


# ---------------------------------------------------------------- wood table
# planks_src / log_src: which vanilla wood's *pattern* to recolor (pattern only, colors come from ramps)
# ramps are dark -> light.
WOODS = {
    "alder":      dict(name="Alder",      planks_src="oak",      log_src="oak",
                       planks=["7a4a2c", "96603a", "b0774a", "c48a58", "d49d6a"],
                       bark=["3a322c", "51463c", "695a4c", "7f6e5c"],
                       leaves=["2c4a1f", "3b6128", "4c7a31", "5f9440", "76ad52"]),
    "ash":        dict(name="Ash",        planks_src="oak",      log_src="oak",
                       planks=None, bark=None,   # taken from your textures
                       leaves=["3b5a2e", "4d7239", "628b47", "78a35a", "8fb86e"]),
    "aspen":      dict(name="Aspen",      planks_src="birch",    log_src="birch",
                       planks=["b3aa97", "c6beaa", "d5cdba", "e1dac9", "ece7d9"],
                       bark=["6a6a5e", "8b8c7c", "a9ab98", "c3c5b0"],
                       leaves=["527a34", "6b9a42", "86b554", "a3c96c", "c4de94"]),
    "banyan":     dict(name="Banyan",     planks_src="jungle",   log_src="jungle",
                       planks=["6b5a33", "85703f", "9c8650", "b39c62", "c6b075"],
                       bark=["3f3b2c", "575041", "6e6753", "857c66"],
                       leaves=["1f4a2a", "2a6035", "377a42", "46944f", "58ad60"]),
    "blackthorn": dict(name="Blackthorn", planks_src="dark_oak", log_src="dark_oak",
                       planks=["2e2024", "3f2c31", "523a3e", "664a4b", "7a5b58"],
                       bark=["17141a", "241e25", "322a33", "443a45"],
                       leaves=["2a3a2e", "37493a", "465c48", "557057", "668667"]),
    "cedar":      dict(name="Cedar",      planks_src="mangrove", log_src="spruce",
                       planks=["7f3f2a", "97503a", "ab6246", "be7655", "cf8a66"],
                       bark=["4a2a20", "613a2c", "7a4a38", "925d46"],
                       leaves=["1d3d2d", "274f3a", "326148", "3e7557", "4c8a68"]),
    "ebony":      dict(name="Ebony",      planks_src="dark_oak", log_src="mangrove",
                       planks=["1d1a1b", "2a2527", "383133", "473f40", "574d4d"],
                       bark=["121010", "1b1818", "262122", "322c2d"],
                       leaves=["243d2b", "2f4f37", "3b6144", "487552", "578b62"]),
    "elder":      dict(name="Elder",      planks_src="cherry",   log_src="birch",
                       planks=["8d8068", "a09378", "b3a68a", "c4b99d", "d3c9ae"],
                       bark=["4b4439", "60584a", "776d5c", "8d826f"],
                       leaves=["4a6b2f", "5f8539", "759f45", "8bb853", "a2cf65"]),
    "hazel":      dict(name="Hazel",      planks_src="acacia",   log_src="acacia",
                       planks=["9a6b36", "b37f42", "c8934e", "d9a65e", "e6b872"],
                       bark=["4a3524", "614630", "7b5a3d", "946e4b"],
                       leaves=["566b26", "6c8530", "839f3b", "9bb948", "b3d259"]),
    "hemlock":    dict(name="Hemlock",    planks_src="spruce",   log_src="spruce",
                       planks=["5d5a43", "716d52", "868260", "9b976f", "b0ab80"],
                       bark=["2f2c25", "413d33", "554f43", "6b6455"],
                       leaves=["1f3b2a", "294d36", "346043", "407551", "4e8b60"]),
    "ironwood":   dict(name="Ironwood",   planks_src="oak",      log_src="oak",
                       planks=["7c6050", "947461", "aa8973", "bd9d86", "cfb39c"],
                       bark=["1d1a1c", "2c272a", "3f393b", "524b4b"],
                       leaves=["17362f", "214d40", "2f6650", "468165", "6da387"]),
    "olive":      dict(name="Olive",      planks_src="oak",      log_src="oak",
                       planks=["76531f", "906a29", "a87f36", "bc9347", "cfa95f"],
                       bark=["43423b", "5a574c", "736f62", "8c8777"],
                       leaves=["42523c", "5a6c4e", "748764", "91a382", "b5c2a5"]),
    "poplar":     dict(name="Poplar",     planks_src="birch",    log_src="birch",
                       planks=["bba46a", "cdb97c", "ddcb8f", "e9dba3", "f2e6b8"],
                       bark=["6a6455", "837c6a", "9b937e", "b3aa94"],
                       leaves=["6b7a28", "8a9a31", "a8b83c", "c3d250", "d9e86a"]),
    "rowan":      dict(name="Rowan",      planks_src="cherry",   log_src="oak",
                       planks=["6e3a30", "85483b", "9c574a", "b0685a", "c27b6b"],
                       bark=["4a3f3d", "615452", "7a6c69", "938480"],
                       leaves=["3d5e26", "4e7731", "61913d", "76ab4b", "8cc45d"]),
    "silverbell": dict(name="Silverbell", planks_src="cherry",   log_src="birch",
                       planks=["6f6265", "857679", "99898b", "ac9c9d", "beafaf"],
                       bark=["4f4540", "655953", "7d7068", "958a7e"],
                       leaves=["34543a", "477146", "5f8c52", "7ba869", "9cc488"]),
    "willow":     dict(name="Willow",     planks_src="mangrove", log_src="birch",
                       planks=["8f9460", "a3a971", "b6bc84", "c8cd98", "d8dcaa"],
                       bark=["3f3e2e", "54523d", "6b684e", "837f61"],
                       leaves=["5a7a3a", "6f9248", "85aa58", "9cc26b", "b3d880"]),
    "yew":        dict(name="Yew",        planks_src="oak",      log_src="spruce",
                       planks=None, bark=None,
                       leaves=["1b3a22", "244b2c", "2f5e38", "3b7245", "498853"]),
}
for w in WOODS.values():
    for k in ("planks", "bark", "leaves"):
        if w.get(k):
            w[k] = [H(c) for c in w[k]]

# ---------------------------------------------------------------- image helpers
def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def load(path):
    return Image.open(path).convert("RGBA")


def vpath(*p):
    return os.path.join(V, *p)


def pct(vals, q):
    vals = sorted(vals)
    return vals[min(len(vals) - 1, max(0, int(round(q * (len(vals) - 1)))))]


def lum_range(imgs, keep_gray=False):
    vals = []
    for im in imgs:
        for px in im.getdata():
            if px[3] > 0 and not (keep_gray and is_gray(px)):
                vals.append(lum(px))
    return pct(vals, 0.01), pct(vals, 0.99)


def is_gray(px, tol=14):
    return abs(px[0] - px[1]) < tol and abs(px[1] - px[2]) < tol and abs(px[0] - px[2]) < tol


def ramp_color(ramp, t):
    n = len(ramp) - 1
    if t <= 0:
        f = 1 + max(t, -1) * 0.5
        return tuple(int(c * f) for c in ramp[0])
    if t >= 1:
        f = min(t - 1, 1) * 0.5
        return tuple(int(c + (255 - c) * f) for c in ramp[n])
    x = t * n
    i = int(x)
    f = x - i
    a, b = ramp[i], ramp[i + 1]
    return tuple(int(round(a[k] + (b[k] - a[k]) * f)) for k in range(3))


def recolor(im, ramp, rng, keep_gray=False, only=None):
    lo, hi = rng
    span = max(hi - lo, 1)
    out = im.copy()
    px = out.load()
    for y in range(out.size[1]):
        for x in range(out.size[0]):
            p = px[x, y]
            if p[3] == 0:
                continue
            if keep_gray and is_gray(p):
                continue
            if only and not only(p):
                continue
            c = ramp_color(ramp, (lum(p) - lo) / span)
            px[x, y] = c + (p[3],)
    return out


def ramp5(r):
    """Expand a 4-colour ramp to 5 so everything can share the same code."""
    if len(r) == 5:
        return r
    out = []
    for i in range(5):
        out.append(ramp_color(r, i / 4))
    return out


def ramp_from_image(im, n=5):
    cols = sorted({p[:3] for p in im.getdata() if p[3] > 0}, key=lum)
    if len(cols) == 1:
        return [cols[0]] * n
    out = []
    for i in range(n):
        out.append(cols[round(i * (len(cols) - 1) / (n - 1))])
    return out


def save(im, *p):
    path = os.path.join(OUT, *p)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


# ---------------------------------------------------------------- existing (hand-made) textures
existing = {}
for d in args.existing:
    for root, _, files in os.walk(d):
        for f in files:
            if f.endswith(".png") and "textures" in root:
                existing[f] = os.path.join(root, f)

# ---------------------------------------------------------------- oak-derived texture sets
OAK_BLOCK = ["oak_door_top", "oak_door_bottom", "oak_trapdoor"]
oak_ref_imgs = [load(vpath("textures/block/oak_planks.png"))] + [load(vpath("textures/block/%s.png" % n)) for n in OAK_BLOCK]
OAK_RNG = lum_range(oak_ref_imgs)
OAK_HANG_RNG = OAK_RNG

# (vanilla relative path without .png, destination template, keep_gray)
OAK_DERIVED = [
    ("textures/block/oak_door_top", "textures/block/{w}_door_top", False),
    ("textures/block/oak_door_bottom", "textures/block/{w}_door_bottom", False),
    ("textures/block/oak_trapdoor", "textures/block/{w}_trapdoor", False),
    ("textures/block/oak_shelf", "textures/block/{w}_shelf", False),
    ("textures/item/oak_door", "textures/item/{w}_door", False),
    ("textures/item/oak_sign", "textures/item/{w}_sign", False),
    ("textures/item/oak_hanging_sign", "textures/item/{w}_hanging_sign", True),
    ("textures/item/oak_boat", "textures/item/{w}_boat", False),
    ("textures/item/oak_chest_boat", "textures/item/{w}_chest_boat", False),
    ("textures/entity/signs/oak", "textures/entity/signs/{w}", False),
    ("textures/entity/signs/hanging/oak", "textures/entity/signs/hanging/{w}", True),
    ("textures/gui/hanging_signs/oak", "textures/gui/hanging_signs/{w}", True),
    ("textures/entity/boat/oak", "textures/entity/boat/{w}", False),
    ("textures/entity/chest_boat/oak", "textures/entity/chest_boat/{w}", False),
]


def src_log_imgs(src):
    return dict(
        planks=load(vpath("textures/block/%s_planks.png" % src)),
        log=load(vpath("textures/block/%s_log.png" % src)),
        top=load(vpath("textures/block/%s_log_top.png" % src)),
        slog=load(vpath("textures/block/stripped_%s_log.png" % src)),
        stop=load(vpath("textures/block/stripped_%s_log_top.png" % src)),
    )


leaf_src = load(vpath("textures/block/oak_leaves.png"))
leaf_rng = lum_range([leaf_src])
sap_src = load(vpath("textures/block/oak_sapling.png"))
GREEN = lambda p: p[1] > p[0] + 8 and p[1] > p[2] + 8
_g = [lum(p) for p in sap_src.getdata() if p[3] > 0 and GREEN(p)]
sap_green_rng = (min(_g), max(_g))
_s = [lum(p) for p in sap_src.getdata() if p[3] > 0 and not GREEN(p)]
sap_stem_rng = (min(_s), max(_s))

summary = {}
for wid, w in WOODS.items():
    made = []
    # --- planks ramp / bark ramp
    if w["planks"] is None:
        pr = load(existing["%s_planks.png" % wid])
        planks_ramp = ramp_from_image(pr)
    else:
        planks_ramp = w["planks"]
    if w["bark"] is None:
        bark_ramp = ramp5(ramp_from_image(load(existing["%s_log.png" % wid]), 4))
    else:
        bark_ramp = ramp5(w["bark"])
    w["_planks"] = planks_ramp
    w["_bark"] = bark_ramp

    # --- core block textures: use yours when present, otherwise generate
    ps = src_log_imgs(w["planks_src"])
    ls = src_log_imgs(w["log_src"])
    top_ramp = [bark_ramp[0], bark_ramp[2], planks_ramp[1], planks_ramp[3], planks_ramp[4]]
    gen = {
        "%s_planks": lambda: recolor(ps["planks"], planks_ramp, lum_range([ps["planks"]])),
        "%s_log": lambda: recolor(ls["log"], bark_ramp, lum_range([ls["log"]])),
        "%s_log_top": lambda: recolor(ls["top"], top_ramp, lum_range([ls["top"]])),
        "stripped_%s_log": lambda: recolor(ls["slog"], planks_ramp, lum_range([ls["slog"]])),
        "stripped_%s_log_top": lambda: recolor(ls["stop"], planks_ramp, lum_range([ls["stop"]])),
    }
    for pat, fn in gen.items():
        name = pat % wid
        if name + ".png" in existing:
            im = load(existing[name + ".png"])
            tag = "yours"
        else:
            im = fn()
            tag = "generated"
        save(im, "textures", "block", name + ".png")
        made.append((name, tag))

    # --- oak-derived (doors, trapdoors, shelves, signs, boats ...)
    for src, dst, kg in OAK_DERIVED:
        im = load(vpath(src + ".png"))
        out = recolor(im, planks_ramp, OAK_RNG, keep_gray=kg)
        save(out, dst.format(w=wid) + ".png")

    # --- leaves (pre-coloured, no biome tint)
    save(recolor(leaf_src, w["leaves"], leaf_rng), "textures", "block", "%s_leaves.png" % wid)
    # --- sapling: green parts -> leaf ramp, stem -> bark ramp
    sap = sap_src.copy()
    sp = sap.load()
    gl, gh = sap_green_rng
    sl, sh = sap_stem_rng
    for y in range(16):
        for x in range(16):
            p = sp[x, y]
            if p[3] == 0:
                continue
            if GREEN(p):
                sp[x, y] = ramp_color(w["leaves"], (lum(p) - gl) / max(gh - gl, 1)) + (p[3],)
            else:
                sp[x, y] = ramp_color(bark_ramp, (lum(p) - sl) / max(sh - sl, 1)) + (p[3],)
    save(sap, "textures", "block", "%s_sapling.png" % wid)
    summary[wid] = made

# ---------------------------------------------------------------- JSON templating (models, blockstates, items)
def rename(s, w):
    s = s.replace("minecraft:block/stripped_oak_", "%s:block/stripped_%s_" % (NS, w))
    s = s.replace("minecraft:block/potted_oak_", "%s:block/potted_%s_" % (NS, w))
    s = s.replace("minecraft:block/oak_", "%s:block/%s_" % (NS, w))
    s = s.replace("minecraft:item/oak_", "%s:item/%s_" % (NS, w))
    return s


def fname(f, w):
    for a, b in (("stripped_oak_", "stripped_%s_" % w), ("potted_oak_", "potted_%s_" % w), ("oak_", "%s_" % w)):
        if f.startswith(a):
            return b + f[len(a):]
    return None


TEMPLATE_DIRS = ["blockstates", "items", "models/block", "models/item"]
for wid in WOODS:
    for d in TEMPLATE_DIRS:
        for f in sorted(os.listdir(vpath(d))):
            if not (f.startswith("oak_") or f.startswith("stripped_oak_") or f.startswith("potted_oak_")):
                continue
            nf = fname(f, wid)
            txt = open(vpath(d, f)).read()
            data = json.loads(rename(txt, wid))
            # leaves are pre-coloured: drop the constant tint from the item definition
            if d == "items" and f == "oak_leaves.json":
                data["model"].pop("tints", None)
            p = os.path.join(OUT, d, nf)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            with open(p, "w") as fh:
                json.dump(data, fh, indent=2)
                fh.write("\n")

# ---------------------------------------------------------------- bark with several faces, picked at random per block
# <wood>_log_<face>.png next to the normal texture; every way a log or bark block can lie gets them
FACE_WEIGHTS = {"plain": 3}   # aspen: most of a trunk is smooth. All others count 1, like the normal face
for wid in WOODS:
    faces = sorted(m.group(1) for f in existing if (m := re.fullmatch(wid + r"_log_([a-z]+)\.png", f)) and m.group(1) != "top")
    for face in faces:
        save(load(existing["%s_log_%s.png" % (wid, face)]), "textures", "block", "%s_log_%s.png" % (wid, face))
    for block in ("log", "wood"):
        p = os.path.join(OUT, "blockstates/%s_%s.json" % (wid, block))
        state = json.load(open(p))
        for key, base in state["variants"].items():
            options = [base]
            for face in faces:
                name = base["model"].split("/")[-1]
                model = json.load(open(os.path.join(OUT, "models/block/%s.json" % name)))
                bark = "%s:block/%s_log" % (NS, wid)
                model["textures"] = {k: bark + "_" + face if v == bark else v for k, v in model["textures"].items()}
                with open(os.path.join(OUT, "models/block/%s_%s.json" % (name, face)), "w") as fh:
                    json.dump(model, fh, indent=2)
                    fh.write("\n")
                weight = {"weight": FACE_WEIGHTS[face]} if face in FACE_WEIGHTS else {}
                options.append({**base, "model": base["model"] + "_" + face, **weight})
            state["variants"][key] = options if faces else base
        with open(p, "w") as fh:
            json.dump(state, fh, indent=2)
            fh.write("\n")

# ---------------------------------------------------------------- lang
PARTS = [
    ("planks", "Planks"), ("log", "Log"), ("wood", "Wood"), ("slab", "Slab"), ("stairs", "Stairs"),
    ("fence", "Fence"), ("fence_gate", "Fence Gate"), ("door", "Door"), ("trapdoor", "Trapdoor"),
    ("button", "Button"), ("pressure_plate", "Pressure Plate"), ("sign", "Sign"), ("hanging_sign", "Hanging Sign"),
    ("shelf", "Shelf"), ("leaves", "Leaves"), ("sapling", "Sapling"), ("boat", "Boat"), ("chest_boat", "Boat with Chest"),
]
lang = {}
for wid, w in WOODS.items():
    n = w["name"]
    for k, label in PARTS:
        kind = "item" if k in ("boat", "chest_boat") else "block"
        lang["%s.%s.%s_%s" % (kind, NS, wid, k)] = "%s %s" % (n, label)
    lang["block.%s.stripped_%s_log" % (NS, wid)] = "Stripped %s Log" % n
    lang["block.%s.stripped_%s_wood" % (NS, wid)] = "Stripped %s Wood" % n
    lang["block.%s.potted_%s_sapling" % (NS, wid)] = "Potted %s Sapling" % n
    lang["block.%s.%s_wall_sign" % (NS, wid)] = "%s Wall Sign" % n
    lang["block.%s.%s_wall_hanging_sign" % (NS, wid)] = "%s Wall Hanging Sign" % n
os.makedirs(os.path.join(OUT, "lang"), exist_ok=True)
with open(os.path.join(OUT, "lang", "en_us.json"), "w") as fh:
    json.dump(lang, fh, indent=2)
    fh.write("\n")

for wid, made in summary.items():
    print(wid, ", ".join("%s[%s]" % m for m in made if m[1] == "yours") or "(all generated)")
