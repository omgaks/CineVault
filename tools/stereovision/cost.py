"""Relative cost of the first single-pass version and the current two passes, on a software GPU. It ranks them; it says nothing about a phone.
Usage: python3 cost.py [commit of the first version]"""
import base64, re, subprocess, sys, numpy as np
import fixtures as fx, shaders as sh
from glrun import Gl, VERT
OLD = sys.argv[1] if len(sys.argv) > 1 else '10c5501d'
P = 'app/src/main/java/com/sole/cinevault/picture/stereo/HalfSbsRebuildEffect.kt'
first = re.search(r'const val FRAGMENT = """(.*?)"""', subprocess.run(['git', 'show', f'{OLD}:{P}'], capture_output=True, text=True, check=True, cwd=sh.PIC).stdout, re.S).group(1)
JS = '''([v, list, src, table, n]) => { const c = document.createElement('canvas'), g = c.getContext('webgl'), u8 = s => Uint8Array.from(atob(s), x => x.charCodeAt(0));
const tex = (w, h, d, f, q) => { const t = g.createTexture(); g.bindTexture(g.TEXTURE_2D, t); g.pixelStorei(g.UNPACK_ALIGNMENT, 1); g.texImage2D(g.TEXTURE_2D, 0, f, w, h, 0, f, g.UNSIGNED_BYTE, d); for (const [k, x] of [[g.TEXTURE_MIN_FILTER, q], [g.TEXTURE_MAG_FILTER, q], [g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE]]) g.texParameteri(g.TEXTURE_2D, k, x); return t };
const film = tex(1920, 1080, u8(src), g.RGB, g.LINEAR), tab = tex(5, 144, u8(table), g.RGBA, g.NEAREST); const b = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, b); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,1, 1,-1,0,1, -1,1,0,1, 1,1,0,1]), g.STATIC_DRAW);
const chain = list.map(([f, w, h, u]) => { const mk = (t, s) => { const o = g.createShader(t); g.shaderSource(o, s); g.compileShader(o); return o }; const p = g.createProgram(); g.attachShader(p, mk(g.VERTEX_SHADER, v)); g.attachShader(p, mk(g.FRAGMENT_SHADER, f)); g.linkProgram(p); if (!g.getProgramParameter(p, g.LINK_STATUS)) throw g.getProgramInfoLog(p);
 const t = tex(w, h, null, g.RGBA, g.NEAREST), fb = g.createFramebuffer(); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.framebufferTexture2D(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, g.TEXTURE_2D, t, 0); return {p, t, fb, w, h, u} });
const out = [], px = new Uint8Array(4); for (let i = 0; i < n; i++) { const t0 = performance.now(); let cur = film; for (const {p, t, fb, w, h, u} of chain) { g.useProgram(p); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.viewport(0, 0, w, h); const l = g.getAttribLocation(p, 'aFramePosition'); g.enableVertexAttribArray(l); g.vertexAttribPointer(l, 4, g.FLOAT, false, 0, 0);
 [[cur, 'uTexSampler'], [film, 'uOrig'], [tab, 'uTable']].forEach(([x, k], i) => { g.activeTexture(g.TEXTURE0 + i); g.bindTexture(g.TEXTURE_2D, x); g.uniform1i(g.getUniformLocation(p, k), i) }); for (const k of ['uTexel', 'uOrigTexel']) g.uniform2f(g.getUniformLocation(p, k), 1/1920, 1/1080); g.uniform1f(g.getUniformLocation(p, 'uScale'), u.uScale || 0); g.drawArrays(g.TRIANGLE_STRIP, 0, 4); cur = t }
 g.readPixels(0, 0, 1, 1, g.RGBA, g.UNSIGNED_BYTE, px); out.push(performance.now() - t0) } if (g.getError()) throw 'gl'; return out }'''
now, table = sh.rebuild(); e = lambda a: base64.b64encode(np.ascontiguousarray(a).tobytes()).decode()
with Gl() as gl:
    for kind in ('film', 'unseen', 'dark', 'noise'):
        s = np.random.default_rng(1).integers(0, 256, (1080, 1920, 3), dtype=np.uint8) if kind == 'noise' else fx.pack(*fx.render(kind, 5)[:2]); r = {}
        for n, ch in (('first', [(first, 3840, 1080, now[1][3])]), ('now', now), ('first', [(first, 3840, 1080, now[1][3])]), ('now', now)): r.setdefault(n, []).append(float(np.median(gl.page.evaluate(JS, [VERT, [list(p) for p in ch], e(s), e(table), 9])[2:])))
        a, b = (min(r[k]) for k in ('first', 'now')); print(f'{kind:8} first {a:7.1f} ms   now {b:7.1f} ms   {b / a - 1:+.0%}', flush=True)
