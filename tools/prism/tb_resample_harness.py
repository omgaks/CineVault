"""PRISM-07: rows of a Half top/bottom 3D film on the way to the glasses, with the app's own eye shader.

Compares the shipped row rebuild with plain linear sampling (what shipped before). Synthetic frames,
host only. Usage: python3 tb_resample_harness.py
"""
import re, numpy as np
from restore_bench import Gl, P
from sbs_resample_harness import scene
SRC = (P.parent / 'glasses/display/MonoEyeVideoEffect.kt').read_text()
FRAG = re.search(r'const val FRAGMENT = """(.*?)"""', SRC, re.S).group(1); VERT = re.search(r'const val VERTEX = """(.*?)"""', SRC, re.S).group(1)
NEW = 'vec4(cubicRows(vec2(sourceUv.x, sourceUv.y * 0.5 + eyeStart), eyeStart), 1.0)'; assert NEW in FRAG
OLD = FRAG.replace(NEW, 'vec4(row(sourceUv.x, sourceUv.y * 0.5 + eyeStart, eyeStart), 1.0)')
rgb = lambda a: np.repeat((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)[..., None], 3, 2)
squeeze = lambda a: a.reshape(-1, 2, a.shape[1]).mean(1)

with Gl() as gl:
    gl.add('old', OLD, VERT); gl.add('new', FRAG, VERT)
    def run(k, left, right, rows, film, swap=0):
        # OpenGL's first row is the bottom one, so the left (top) eye goes last in memory.
        img = rgb(np.vstack([right, left])); r = film / (16 / 9)
        return gl.run(k, img, dict(uTopBottom=1, uSwapEyes=swap, uHalfTexelY=.5 / img.shape[0], uPan=[0, 0], uContentScale=[min(1, r), min(1, 1 / r)]), (3840, 1080))[..., 0] / 255
    for name, rows, film in (('Half TB 1920x1080 (16:9)', 1080, 16 / 9), ('Half TB 1920x800 (2.40)', 800, 2.4)):
        ref = [scene(1920, rows, s) for s in (0, 14)]; pad = (1080 - rows) // 2
        for k in ('old', 'new'):
            o = run(k, squeeze(ref[0]), squeeze(ref[1]), rows, film)
            mse = np.mean([(o[pad:pad + rows, e * 1920:(e + 1) * 1920] - ref[e]) ** 2 for e in (0, 1)]); print(f'{name:26} {k}  {10 * np.log10(1 / mse):.2f} dB')
    line = lambda x0: np.tile(np.exp(-((np.arange(1920) + .5 - x0) / 6) ** 2), (540, 1))
    for swap in (0, 1):
        o = run('new', line(700), line(714), 1080, 16 / 9, swap)[540]; x = np.arange(1920) + .5
        print('line position, swap', swap, [round(float((o[e * 1920:(e + 1) * 1920] * x).sum() / o[e * 1920:(e + 1) * 1920].sum()), 2) for e in (0, 1)], '(left film 700, right film 714)')
    o = run('new', np.zeros((540, 1920)), np.ones((540, 1920)), 1080, 16 / 9); print('seam: brightest in black eye', o[:, :1920].max(), 'darkest in white eye', o[:, 1920:].min())
