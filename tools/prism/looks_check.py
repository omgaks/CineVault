"""PRISM-06: the shipped picture shader, look by look, on the scenes of restore_bench.py.

Part 1 scores each look against the clean drawing. Sharper looks are expected to score lower: PSNR
rewards closeness to the original, not crispness. Part 2 proves the light and colour controls:
black, white and neutral greys stay put, every curve keeps rising, and both eyes come out equal.
Usage: python3 looks_check.py
"""
import tempfile, numpy as np
from restore_bench import Gl, grab, scene, compress, decode, score, luma, N
FRAG = grab('PictureShader.kt', r'FRAGMENT_SHADER="""(.*?)"""').replace('${PictureNoise.GLSL}', grab('PictureNoise.kt', r'const val GLSL = """(.*?)"""'))
OFF = dict(uLayout=0, uSwap=0, uViewport=[1, 1, 0, 0], uSplit=0, uFrame=7, uToneOn=0, uLight=[0, 0, 0, 0], uHue=[0, 0, 0], uDenoise=0, uGrain=0,
           uSharpen=0, uDeband=0, uColour=0, uAmount=.9, uRepairScale=.738, uChromaScale=.671, uSharpenGuard=.76, uAnimeEnabled=0, uMovieEnabled=0)
# The policies' own numbers for a 720-row film at Balanced.
FILM = dict(OFF, uMovieEnabled=1, uMovieDetail=.22 * .78 * .82, uMovieTexture=.8544, uMovieGrainProtect=.872, uMovieSkinProtect=.94, uMovieHalo=.872,
            uMovieChromaGuard=.9084, uMovieSharpenCeiling=.7936, uMovieStructureFloor=.01072, uMovieTextureCeiling=.05832, uMovieFaceRecovery=.2128)
ANIME = dict(OFF, uRepairScale=.9, uChromaScale=.791, uSharpenGuard=.88, uAnimeEnabled=1, uAnimeLine=.2788, uAnimeFlat=.9, uAnimeHalo=.78,
             uAnimeReconstruct=.2214, uAnimeDiagonal=.1771, uAnimeChromaGuard=.82)
look = lambda base, s, d, c, n=0: dict(base, uSharpen=s, uDeband=d, uColour=c, uDenoise=n)
LOOKS = {'film': {'Natural': look(FILM, .5, .5, .15), 'Crystal Detail': look(FILM, .9, .4, .15), 'Restoration': look(FILM, .3, .8, .1, .5)},
         'anime': {'Natural': look(ANIME, .425, .65, .18), 'Crystal Lines': look(ANIME, .765, .55, .18), 'Restoration': look(ANIME, .255, .95, .12, .5)}}

if __name__ == '__main__':
    pick = [6, 19]
    with tempfile.TemporaryDirectory() as tmp, Gl() as gl:
        gl.add('main', FRAG)
        for kind, base in (('film', 'film'), ('noisy film', 'film'), ('anime', 'anime')):
            clean = np.stack([(scene(base, t) * 255 + .5).astype(np.uint8) for t in range(N)]); src = clean
            if 'noisy' in kind: src = np.clip(clean + np.random.default_rng(1).normal(0, 5, clean.shape[:3] + (1,)), 0, 255).astype(np.uint8)
            for crf in (20, 34):
                dec = decode(compress(src, crf, tmp)); b = np.mean([score(dec[i], clean[i]) for i in pick], 0)
                print(f'{kind}, crf {crf}: untouched {b[0]:.2f} dB  {b[1]:.4f}')
                for name, u in LOOKS[base].items():
                    r = np.mean([score(gl.run('main', dec[i], u), clean[i]) for i in pick], 0) - b; print(f'   {name:16} {r[0]:+.2f} dB  {r[1]:+.4f}')
                if kind != 'anime' or crf == 34:
                    only = np.mean([score(gl.run('main', dec[i], dict(LOOKS[base]['Restoration'], uDenoise=0)), clean[i]) for i in pick], 0) - b
                    print(f'   {"  without noise r.":16} {only[0]:+.2f} dB  {only[1]:+.4f}')
        # Part 2
        ramp = np.repeat(np.repeat(np.arange(256, dtype=np.uint8)[None, :, None], 3, 2), 16, 0); plain = dict(OFF, uAmount=1.)
        worst = {}
        for i, name in enumerate(('brightness', 'contrast', 'shadows', 'highlights')):
            for v in (-1., 1.):
                l = [0.] * 4; l[i] = v; o = gl.run('main', ramp, dict(plain, uToneOn=1, uLight=l)).astype(int).mean(0)
                assert o[0].max() == 0 and o[255].min() == 255, (name, v, o[0], o[255])
                assert np.diff(o[:, 1]).min() > -1.01, (name, v, np.diff(o[:, 1]).min())   # one step of dither allowed
                assert np.abs(o - o[:, :1]).max() <= 1, name
                worst[name, v] = o[128, 1]
        print('mid grey 128 becomes', {f'{k[0]} {k[1]:+.0f}': round(float(x), 1) for k, x in worst.items()})
        for combo in ([1, 1, 1, 1], [-1, -1, -1, -1], [1, -1, 1, -1], [-1, 1, -1, 1]):
            o = gl.run('main', ramp, dict(plain, uToneOn=1, uLight=[float(c) for c in combo])).astype(int).mean(0)[:, 1]
            assert o[0] == 0 and o[255] == 255 and np.diff(o).min() > -1.01, (combo, np.diff(o).min())
        for h in ([1., 0., 0.], [-1., 0., 0.]): assert np.abs(gl.run('main', ramp, dict(plain, uToneOn=1, uHue=h)).astype(int) - ramp).max() <= 1, h
        c = (scene('film', 0) * 255).astype(np.uint8)
        for h in ([0., 1., 0.], [0., -1., 0.], [0., 0., 1.], [0., 0., -1.], [-1., 0., 0.]):
            o = gl.run('main', c, dict(plain, uToneOn=1, uHue=h)); d = np.abs(luma(o) - luma(c)); print('  colour', h, 'mean brightness change', round(float(d.mean()), 4), 'worst', round(float(d.max()), 3))
        eye = scene('film', 0)[:, ::2]; sbs = (np.hstack([eye, eye]) * 255).astype(np.uint8)
        o = gl.run('main', sbs, dict(LOOKS['film']['Restoration'], uLayout=1, uToneOn=1, uLight=[.3, .2, .1, -.2], uHue=[.2, .1, 0.]), (2560, 720)).astype(int)
        print('largest difference between identical eyes (of 255):', np.abs(o[:, :1280] - o[:, 1280:]).max())
        o = gl.run('main', np.hstack([np.zeros((720, 640, 3), np.uint8), np.full((720, 640, 3), 255, np.uint8)]), dict(LOOKS['anime']['Restoration'], uLayout=1), (2560, 720))
        print('seam: brightest in black eye', o[:, :1280].max(), 'darkest in white eye', o[:, 1280:].min())
