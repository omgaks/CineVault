"""How much could any rebuild show? Visible difference to the true full-width picture, on the glasses. Usage: python3 visible_limit.py"""
import numpy as np
import fixtures as fx, shaders as sh
from bench import CHAINS, EXTRA, eyes
from looks import flip
from glrun import Gl
with Gl() as gl:
    for kind in ('photos', 'film', 'unseen'):
        st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(8)]
        for asked in (None, '13900k', '2120k'):
            pk = [fx.pack(l, r) for l, r, *_ in fr]; d = pk if asked is None else fx.encode_decode(pk, ['-b:v', asked])[0]; T = fx.to8(fr[6][0])
            o = {n: eyes(gl.run(d[6], CHAINS[n], EXTRA))[0] for n in ('bilinear', 'bicubic', 'b14, Picture off', 'Lanczos', 'EASU', 'M2, Picture off', 'LITE, Picture off', 'BALANCED, Picture off')}
            print(f'{kind:7} {asked or "as made":8}', '  '.join(f'{n.split(",")[0]} {flip(T, v):.0f}' for n, v in o.items()), flush=True)
