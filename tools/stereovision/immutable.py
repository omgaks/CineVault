"""The fair comparison: five pictures of one frozen frame, with hashes that prove it. Usage: python3 immutable.py OUTDIR
The same five arms as StereoArm.kt, drawn with the app's own shaders and values read from its source, on generated scenes
and free photos. Writes manifest.json (sources, configs, hashes, metrics) and one PNG per arm. Nothing here is a film."""
import sys, json, hashlib, subprocess, pathlib, cv2, numpy as np
import fixtures as fx, shaders as sh
from bench import BAL, LITE, EXTRA, score, eyes, luma
from looks import flip, halo, noise
from glrun import Gl
sha = lambda b: hashlib.sha256(b if isinstance(b, bytes) else np.ascontiguousarray(b).tobytes()).hexdigest()
ARMS = ('original', 'enhanced', 'rebuilt', 'combined', 'player'); TIERS = {'BALANCED': BAL, 'LITE': LITE}
def config(arm, look, quality, content):
    off = arm in ('original', 'rebuilt'); return sh.B14_OFF if off else sh.recipe(look, quality, content, rebuilt=arm == 'player')
def chain(arm, look, quality, content, tier):
    return [*([] if arm in ('original', 'enhanced') else TIERS[tier]), (sh.B14, 3840, 1080, config(arm, look, quality, content))]
if __name__ == '__main__':
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True); frame = 6
    git = lambda *a: subprocess.run(['git', *a], capture_output=True, text=True, cwd=sh.PIC).stdout.strip()
    m = dict(version=1, commit=git('rev-parse', 'HEAD'), uncommitted=bool(git('status', '--porcelain', '--', '.')), shaders=dict(prism=sha(sh.B14.encode()), **{t: sha(repr([c[0] for c in ch]).encode()) for t, ch in TIERS.items()}),
             renderer='SwiftShader (software); not a device', frame=frame, look='SHARP', cases=[])
    with Gl() as gl:
        for kind, content in (('photos', 'FILM'), ('film', 'FILM'), ('dark', 'FILM'), ('unseen', 'ANIME')):
            st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(8)]; T = [fx.to8(x) for x in fr[frame][:2]]
            for asked, q in (('2120k', 'LOW'), ('13900k', 'HIGH')):
                d, real = fx.encode_decode([fx.pack(l, r) for l, r, *_ in fr], ['-b:v', asked]); src = d[frame].copy(); before = sha(src)
                for tier in TIERS if kind == 'photos' else ('BALANCED',):
                    pics = {a: gl.run(src, chain(a, 'SHARP', q, content, tier), EXTRA) for a in ARMS}; again = gl.run(src, chain('original', 'SHARP', q, content, tier), EXTRA)
                    case = dict(scene=kind, content=content, mbps=round(real, 2), quality=q, tier=tier, source=dict(size=[1920, 1080], sha256=before, unchanged=sha(src) == before), repeatable=sha(again) == sha(pics['original']),
                                combinedEqualsPlayer=sha(pics['combined']) == sha(pics['player']), arms={})
                    print(f'\n{kind} {content} {real:.1f} Mbps {tier}  source {before[:12]} unchanged {case["source"]["unchanged"]} repeatable {case["repeatable"]}\n' + ' ' * 11 + 'visible change | left eye dB  SSIM  detail false  halo noise | right eye minus left dB, detail | picture')
                    for a, o in pics.items():
                        e = eyes(o); s = [score(x, t) for x, t in zip(e, T)]; row = dict(visible=flip(eyes(pics['original'])[0], e[0]), halo=halo(e[0], T[0]), noise=noise(e[0], T[0]), **{k: [float(x[i]) for x in s] for i, k in enumerate(('db', 'ssim', 'detail', 'falseDetail'))})
                        case['arms'][a] = dict(sha256=sha(o), size=[o.shape[1], o.shape[0]], config=config(a, 'SHARP', q, content), metrics={k: (None if isinstance(v, float) and v != v else v) for k, v in row.items()}); cv2.imwrite(str(out / f'{kind}_{asked}_{tier}_{a}.png'), o[..., ::-1])
                        print(f'  {a:9}{row["visible"]:12.0f}   | {s[0][0]:9.2f} {s[0][1]:6.4f} {s[0][2]:6.3f} {s[0][3]:6.3f} {row["halo"]:5.2f} {row["noise"]:5.2f} | {s[1][0] - s[0][0]:+.2f} {s[1][2] - s[0][2]:+.3f} | {sha(o)[:12]}', flush=True)
                    m['cases'].append(case)
        # Flat films: the picture today against b16, every kind of film.
        a = fx.pack(*fx.render('photos', 5)[:2]); m['flat'] = {}
        for n, base in (('film', sh.B14_CRYSTAL), ('anime', sh.B14_ANIME), ('off', sh.B14_OFF)):
            u = dict(base, uLayout=0); x, y = (gl.run(a, [(s, 1920, 1080, u)]).astype(int) for s in (sh.b16(), sh.B14)); d = np.abs(x - y); m['flat'][n] = dict(largest=int(d.max()), percentChanged=float(100 * (d.max(2) > 0).mean())); print('flat', n, m['flat'][n])
    (out / 'manifest.json').write_text(json.dumps(m, indent=1)); print('\nmanifest', sha((out / 'manifest.json').read_bytes()))
