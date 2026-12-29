"""Relative cost of the rebuild versions on a software GPU: it ranks them, it says nothing about a phone or tablet.
Usage: python3 cost.py"""
import base64, numpy as np
import fixtures as fx, shaders as sh
from glrun import Gl, VERT
JS = '''([v, list, src, table, map, n]) => { const c = document.createElement('canvas'), g = c.getContext('webgl'), u8 = s => Uint8Array.from(atob(s), x => x.charCodeAt(0));
const tex = (w, h, d, f, q) => { const t = g.createTexture(); g.bindTexture(g.TEXTURE_2D, t); g.pixelStorei(g.UNPACK_ALIGNMENT, 1); g.texImage2D(g.TEXTURE_2D, 0, f, w, h, 0, f, g.UNSIGNED_BYTE, d); for (const [k, x] of [[g.TEXTURE_MIN_FILTER, q], [g.TEXTURE_MAG_FILTER, q], [g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE]]) g.texParameteri(g.TEXTURE_2D, k, x); return t };
const film = tex(1920, 1080, u8(src), g.RGB, g.NEAREST), tab = tex(5, 144, u8(table), g.RGBA, g.NEAREST), mp = tex(5, 20, u8(map), g.RGBA, g.LINEAR); const b = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, b); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,1, 1,-1,0,1, -1,1,0,1, 1,1,0,1]), g.STATIC_DRAW);
const chain = list.map(([f, w, h, u]) => { const mk = (t, s) => { const o = g.createShader(t); g.shaderSource(o, s); g.compileShader(o); return o }; const p = g.createProgram(); g.attachShader(p, mk(g.VERTEX_SHADER, v)); g.attachShader(p, mk(g.FRAGMENT_SHADER, f)); g.linkProgram(p); if (!g.getProgramParameter(p, g.LINK_STATUS)) throw g.getProgramInfoLog(p);
 const t = tex(w, h, null, g.RGBA, g.NEAREST), fb = g.createFramebuffer(); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.framebufferTexture2D(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, g.TEXTURE_2D, t, 0); return {p, t, fb, w, h, u} });
const out = [], px = new Uint8Array(4); for (let i = 0; i < n; i++) { const t0 = performance.now(); let cur = film, cw = 1920; for (const {p, t, fb, w, h, u} of chain) { g.useProgram(p); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.viewport(0, 0, w, h); const l = g.getAttribLocation(p, 'aFramePosition'); g.enableVertexAttribArray(l); g.vertexAttribPointer(l, 4, g.FLOAT, false, 0, 0);
 [[cur, 'uTexSampler'], [film, 'uOrig'], [tab, 'uTable'], [mp, 'uMap']].forEach(([x, k], i) => { g.activeTexture(g.TEXTURE0 + i); g.bindTexture(g.TEXTURE_2D, x); g.uniform1i(g.getUniformLocation(p, k), i) }); g.uniform2f(g.getUniformLocation(p, 'uTexel'), 1/cw, 1/1080); g.uniform2f(g.getUniformLocation(p, 'uOrigTexel'), 1/1920, 1/1080); for (const k in u) { const x = u[k]; Array.isArray(x) ? g['uniform' + x.length + 'fv'](g.getUniformLocation(p, k), x) : g.uniform1f(g.getUniformLocation(p, k), x) } g.drawArrays(g.TRIANGLE_STRIP, 0, 4); cur = t; cw = w }
 g.readPixels(0, 0, 1, 1, g.RGBA, g.UNSIGNED_BYTE, px); out.push(performance.now() - t0) } if (g.getError()) throw 'gl'; return out }'''
e = lambda a: base64.b64encode(np.ascontiguousarray(a).tobytes()).decode(); M2, X = sh.milestone2()[0], sh.extra()
LIST = {'M2 (b15)': M2, 'BALANCED': sh.rebuild(), 'LITE': sh.rebuild('LITE'), "the app's own fit, Picture off": [(sh.B14, 3840, 1080, sh.B14_OFF)],
        'b16 Natural': [(sh.b16(), 3840, 1080, sh.LOOKS_B16['NATURAL'])], 'b16 Crystal': [(sh.b16(), 3840, 1080, sh.LOOKS_B16['SHARP'])], 'b16 Crystal, new shader': [(sh.B14, 3840, 1080, sh.LOOKS_B16['SHARP'])],
        'new Natural 3D': [(sh.B14, 3840, 1080, sh.recipe('NATURAL'))], 'new Crystal 3D': [(sh.B14, 3840, 1080, sh.recipe('SHARP'))], 'new Comfort': [(sh.B14, 3840, 1080, sh.recipe('COMFORT'))],
        'b16: Balanced + Crystal': [*sh.rebuild(), (sh.b16(), 3840, 1080, sh.LOOKS_B16['SHARP'])], 'new: Balanced + Crystal': [*sh.rebuild(), (sh.B14, 3840, 1080, sh.recipe('SHARP'))]}
if __name__ == '__main__':
    with Gl() as gl:
        for kind in ('film', 'photos', 'unseen', 'noise'):
            s = np.random.default_rng(1).integers(0, 256, (1080, 1920, 3), dtype=np.uint8) if kind == 'noise' else fx.pack(*fx.render(kind, 5)[:2]); r = {}
            for _ in range(2):      # twice, interleaved: the better median counts
                for n, ch in LIST.items(): r[n] = min(r.get(n, 9e9), float(np.median(gl.page.evaluate(JS, [VERT, [list(p) for p in ch], e(s), e(X['uTable']), e(X['uMap']), 9])[2:])))
            print(f'{kind:8}', '   '.join(f'{n} {v:.0f} ms ({v / r["M2 (b15)"]:.0%})' for n, v in r.items()), flush=True)
