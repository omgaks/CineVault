"""Nothing may cross from one eye to the other, on real stereo photographs: replace one eye with noise and the other must not change by one bit."""
import sys, numpy as np
import fixtures as fx, shaders as sh, heldout as ho
from bench import EXTRA, BAL, LITE, eyes
from glrun import Gl
from picture_cost import EXACT, NEAR
if __name__ == '__main__':
    a = fx.pack(*ho.frame(ho.pairs(sys.argv[1]), 4)); noise = np.random.default_rng(3).integers(0, 256, a.shape, np.uint8); u = sh.recipe('ADAPTIVE', 'HIGH', 'FILM', True); same = np.hstack([a[:, :960]] * 2)
    with Gl() as gl:
        for n, c in {'Lite': LITE, 'Balanced': BAL}.items():
            for m, s in {'picture now': sh.B14, 'shortcut': EXACT, 'near clarity': NEAR}.items():
                ch = c + [(s, 3840, 1080, u)]; l, r = eyes(gl.run(a, ch, EXTRA)); b = a.copy(); b[:, 960:] = noise[:, 960:]; d = a.copy(); d[:, :960] = noise[:, :960]
                x, y = eyes(gl.run(same, ch, EXTRA)); print(f'{n:9}{m:13} left unchanged {np.array_equal(eyes(gl.run(b, ch, EXTRA))[0], l)}  right unchanged {np.array_equal(eyes(gl.run(d, ch, EXTRA))[1], r)}  equal eyes stay equal: largest difference {np.abs(x.astype(int) - y).max()}', flush=True)
