"""PRISM-05: the whole Anime chain (picture pass, then enlargement), old against new. Usage: python3 anime_chain.py"""
import tempfile, cv2, numpy as np
from restore_bench import Gl, scene, score, luma
from scale_bench import CASES, small, overshoot
from looks_check import FRAG, ANIME, look
def steep(o):  # mean strength of the strongest 2% of edges
    g = np.abs(np.diff(luma(o), axis=1)).ravel(); return float(np.mean(np.sort(g)[-len(g) // 50:]))
OLD = [c for c in CASES if c[0].startswith('old')][0][1]; EASU = [c for c in CASES if 'EASU' in c[0]][0][1]
if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp, Gl() as gl:
        gl.add('main', FRAG); gl.add('old', OLD); gl.add('easu', EASU)
        clean = scene('anime', 5); ref = (clean * 255 + .5).astype(np.uint8); print('original edge strength', round(steep(ref), 4))
        flat = np.full((360, 640, 3), 115, np.uint8); grain = np.clip(flat + np.random.default_rng(3).normal(0, 5, (360, 640, 1)), 0, 255).astype(np.uint8)
        for crf in (None, 26):
            src = small(clean, 640, 360, crf, tmp); print('compressed' if crf else 'clean', 'source 640x360 to 1280x720')
            for name, sharp, up in (('old: no sharpen, linear + DoG', 0, 'old'), ('new: no sharpen, EASU', 0, 'easu'), ('new: Natural .425, EASU', .425, 'easu'),
                                    ('new: Crystal Lines .765, EASU', .765, 'easu'), ('new: Sharpness 100%, EASU', 1., 'easu')):
                u = look(ANIME, sharp, .65, .18); run = lambda s: gl.run(up, gl.run('main', s, u), {}, (1280, 720)); o = run(src); p, s = score(o, ref)
                print(f'   {name:32} {p:.2f} dB  {s:.4f}  overshoot {overshoot(o, ref):.2f}%  edges {steep(o):.4f}  noise x{luma(run(grain)).std() / luma(grain).std():.2f}')
