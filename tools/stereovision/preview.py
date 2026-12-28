"""Side-by-side crops for the eye: truth, b14, M2, Lite, Balanced. Usage: python3 preview.py out.png"""
import sys, cv2, numpy as np
import fixtures as fx
from bench import CHAINS, EXTRA
from glrun import Gl
NAMES = [('b14, Picture off', 'Today, Picture off'), ('M2, Picture off', 'b15 rebuild (M2)'), ('LITE, Picture off', 'Lite'), ('BALANCED, Picture off', 'Balanced')]
with Gl() as gl:
    rows = []
    for kind, args, x, y in (('unseen', None, 800, 480), ('unseen', ['-b:v', '2120k'], 1130, 420), ('photos', ['-b:v', '13900k'], 671, 363), ('photos', ['-b:v', '2120k'], 671, 363)):
        fr = [fx.render(kind, t) for t in range(4, 8)]; p = [fx.pack(*f[:2]) for f in fr]; s = p[2] if args is None else fx.encode_decode(p, args)[0][2]
        cut = lambda im: cv2.resize(im[y:y + 150, x:x + 200], None, fx=2.4, fy=2.4, interpolation=cv2.INTER_NEAREST); cells = [cut(fx.to8(fr[2][0]))] + [cut(gl.run(s, CHAINS[n], EXTRA)[:, :1920]) for n, _ in NAMES]
        cells = [np.ascontiguousarray(c) for c in cells]
        for c, t in zip(cells, ['True picture'] + [t for _, t in NAMES]): cv2.rectangle(c, (0, 0), (480, 26), (0, 0, 0), -1); cv2.putText(c, f'{t}  ({kind}, {"no compression" if args is None else args[1].replace("13900k", "high bitrate").replace("2120k", "low bitrate")})', (6, 18), 0, .45, (255, 255, 255), 1, cv2.LINE_AA)
        rows.append(np.hstack(cells))
    cv2.imwrite(sys.argv[1], np.vstack(rows)[:, :, ::-1])
