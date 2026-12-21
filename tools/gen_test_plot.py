#!/usr/bin/env python3
"""Writes the empty structure the game tests grow trees in: src/gametest/resources/data/treemendous/structure/tree_plot.nbt
Usage: python3 tools/gen_test_plot.py [--size 48] [--data-version 4790]
The tests lay their own floor, so the structure holds no blocks; it only sets the size of the test area."""
import argparse, gzip, os, struct

ap = argparse.ArgumentParser()
ap.add_argument('--size', type=int, default=48)
ap.add_argument('--data-version', type=int, default=4790, help='world_version from the 26.1.2 version.json')
a = ap.parse_args()

def name(s):
    b = s.encode('utf-8'); return struct.pack('>H', len(b)) + b
def tag_int(n, v): return b'\x03' + name(n) + struct.pack('>i', v)
def tag_int_list(n, vs): return b'\x09' + name(n) + b'\x03' + struct.pack('>i', len(vs)) + b''.join(struct.pack('>i', v) for v in vs)
def tag_empty_list(n): return b'\x09' + name(n) + b'\x00' + struct.pack('>i', 0)

body = (tag_int('DataVersion', a.data_version) + tag_int_list('size', [a.size] * 3)
        + tag_empty_list('palette') + tag_empty_list('blocks') + tag_empty_list('entities'))
root = b'\x0a' + name('') + body + b'\x00'

out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/gametest/resources/data/treemendous/structure/tree_plot.nbt')
os.makedirs(os.path.dirname(out), exist_ok=True)
with gzip.open(out, 'wb') as f:
    f.write(root)
print('wrote', os.path.relpath(out), a.size)
