"""Where the picture pass spends its time, and which savings leave the picture alone. Software GPU: it ranks, it is not a device.
Film shape as in the 2 Jan device report: 1920x800 Half side by side, rebuilt to 3840x800, drawn at 3840x1080. Usage: python3 picture_cost.py"""
import base64, numpy as np, cv2
import fixtures as fx, shaders as sh
from glrun import Gl, VERT
from bench import EXTRA
JS = '''([v, list, src, w, h, n]) => { const c = document.createElement('canvas'), g = c.getContext('webgl'), u8 = s => Uint8Array.from(atob(s), x => x.charCodeAt(0));
const tex = (w, h, d, f) => { const t = g.createTexture(); g.bindTexture(g.TEXTURE_2D, t); g.pixelStorei(g.UNPACK_ALIGNMENT, 1); g.texImage2D(g.TEXTURE_2D, 0, f, w, h, 0, f, g.UNSIGNED_BYTE, d); for (const [k, x] of [[g.TEXTURE_MIN_FILTER, g.LINEAR], [g.TEXTURE_MAG_FILTER, g.LINEAR], [g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE]]) g.texParameteri(g.TEXTURE_2D, k, x); return t };
const film = tex(w, h, u8(src), g.RGB), b = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, b); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,1, 1,-1,0,1, -1,1,0,1, 1,1,0,1]), g.STATIC_DRAW);
const t = tex(3840, 1080, null, g.RGBA), fb = g.createFramebuffer(); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.framebufferTexture2D(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, g.TEXTURE_2D, t, 0); g.viewport(0, 0, 3840, 1080);
const ps = list.map(([f, u]) => { const mk = (t, s) => { const o = g.createShader(t); g.shaderSource(o, s); g.compileShader(o); if (!g.getShaderParameter(o, g.COMPILE_STATUS)) throw g.getShaderInfoLog(o); return o }; const p = g.createProgram(); g.attachShader(p, mk(g.VERTEX_SHADER, v)); g.attachShader(p, mk(g.FRAGMENT_SHADER, f)); g.linkProgram(p); return [p, u] });
const out = list.map(() => []), px = new Uint8Array(4); for (let i = 0; i < n; i++) ps.forEach(([p, u], j) => { g.useProgram(p); const l = g.getAttribLocation(p, 'aFramePosition'); g.enableVertexAttribArray(l); g.vertexAttribPointer(l, 4, g.FLOAT, false, 0, 0); const L = k => g.getUniformLocation(p, k); g.bindTexture(g.TEXTURE_2D, film); g.uniform1i(L('uTexSampler'), 0); g.uniform2f(L('uTexel'), 1/w, 1/h);
 for (const k in u) { const x = u[k]; Array.isArray(x) ? g['uniform' + x.length + 'fv'](L(k), x) : g.uniform1f(L(k), x) } const t0 = performance.now(); g.drawArrays(g.TRIANGLE_STRIP, 0, 4); g.readPixels(0, 0, 1, 1, g.RGBA, g.UNSIGNED_BYTE, px); out[j].push(performance.now() - t0) }); return out }'''
def swap(s, *pairs):
    for a, b in pairs: assert s.count(a) == 1, (s.count(a), a); s = s.replace(a, b)
    return s
# 1. When the rebuilt film is drawn one to one across, the four-read resample returns the pixel it stands on.
EXACT = swap(sh.B14, ('vec3 cubicX(vec2 uv){\n float x=uv.x/uTexel.x-0.5,f=fract(x),c=(floor(x)+0.5)*uTexel.x;', 'vec3 cubicX(vec2 uv){\n float x=uv.x/uTexel.x-0.5,f=fract(x),c=(floor(x)+0.5)*uTexel.x;\n if(abs(f-0.5)>0.498) return eyeSample(uv).rgb;'))
# 2. Under load: clarity with the six far reads left out.
NEAR = swap(EXACT, (' sum+=0.6*(around(uv,y0,vec2(0.0,7.0),row)+around(uv,y0,vec2(6.1,3.5),row)+around(uv,y0,vec2(6.1,-3.5),row));\n', ''))
VIEW = dict(uViewport=[1., 1920 / 800 and (16 / 9) / 2.4, 0., 0.])
def scaled(u, k): return dict(u, uClarity=u['uClarity'] * k, uDenoise=u['uDenoise'] * k, uRepairScale=u['uRepairScale'] * k, uChromaScale=u['uChromaScale'] * k)
def cases():
    r = lambda n, q='HIGH': dict(sh.recipe(n, q, 'FILM', True), **VIEW); a = r('ADAPTIVE'); z = lambda **k: dict(a, **k)
    return {'off (fit only)': (sh.B14, dict(sh.B14_OFF, **VIEW)), 'Auto': (sh.B14, a), 'Natural': (sh.B14, r('NATURAL')), 'Crystal': (sh.B14, r('SHARP')), 'Comfort': (sh.B14, r('COMFORT')), 'Restoration': (sh.B14, r('RESTORE')),
        'Auto without clarity': (sh.B14, z(uClarity=0.)), 'Auto without deband': (sh.B14, z(uDeband=0.)), 'Auto without tone': (sh.B14, z(uToneOn=0.)),
        'Auto under "protection" today (x0.65)': (sh.B14, scaled(a, .65)), 'Auto, one-to-one shortcut': (EXACT, a), 'Auto, shortcut + near clarity': (NEAR, a), 'Auto, shortcut, no clarity': (EXACT, z(uClarity=0.))}
if __name__ == '__main__':
    enc = lambda a: base64.b64encode(np.ascontiguousarray(a).tobytes()).decode(); l, r, *_ = fx.render('photos', 5); pk = np.hstack([fx.to8(cv2.resize(e[140:940], (960, 800), interpolation=cv2.INTER_AREA)) for e in (l, r)])
    with Gl() as gl:
        film = gl.run(pk, sh.rebuild(w=1920, h=800), EXTRA); C = cases(); t = gl.page.evaluate(JS, [VERT, [list(c) for c in C.values()], enc(film), 3840, 800, 9]); ms = {n: float(np.median(x[2:])) for n, x in zip(C, t)}
        pic = {n: gl.run(film, [(s, 3840, 1080, u)]).astype(int) for n, (s, u) in C.items()}
        for n in C: d = np.abs(pic[n] - pic['Auto']); print(f'{n:40}{ms[n]:7.0f} ms {ms[n] / ms["Auto"]:6.0%} of Auto | pixels changed {100 * (d.max(2) > 0).mean():6.2f}%  mean {d.mean():.3f}  largest {d.max()}', flush=True)
