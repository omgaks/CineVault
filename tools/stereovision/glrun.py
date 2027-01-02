"""Runs chains of real GLSL ES 1.00 passes in headless Chromium (software GL). RGBA8 between passes, as Media3 does for SDR."""
import base64, numpy as np
from playwright.sync_api import sync_playwright
VERT = 'attribute vec4 aFramePosition; varying vec2 vTexSamplingCoord; void main(){ gl_Position = aFramePosition; vTexSamplingCoord = aFramePosition.xy*0.5 + 0.5; }'
JS = '''([v, passes, src, w, h, extra]) => { const S = window.S || (window.S = {c: document.createElement('canvas'), p: {}}); const c = S.c;
const g = S.g || (S.g = c.getContext('webgl', {preserveDrawingBuffer: true})); const u8 = s => Uint8Array.from(atob(s), x => x.charCodeAt(0));
const tex = (w, h, d, fmt) => { const t = g.createTexture(); g.bindTexture(g.TEXTURE_2D, t); g.pixelStorei(g.UNPACK_ALIGNMENT, 1); g.texImage2D(g.TEXTURE_2D, 0, fmt, w, h, 0, fmt, g.UNSIGNED_BYTE, d);
 for (const [k, x] of [[g.TEXTURE_MIN_FILTER, g.LINEAR], [g.TEXTURE_MAG_FILTER, g.LINEAR], [g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE], [g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE]]) g.texParameteri(g.TEXTURE_2D, k, x); return t };
const near = t => { g.bindTexture(g.TEXTURE_2D, t); for (const k of [g.TEXTURE_MIN_FILTER, g.TEXTURE_MAG_FILTER]) g.texParameteri(g.TEXTURE_2D, k, g.NEAREST) }, soft = t => { g.bindTexture(g.TEXTURE_2D, t); for (const k of [g.TEXTURE_MIN_FILTER, g.TEXTURE_MAG_FILTER]) g.texParameteri(g.TEXTURE_2D, k, g.LINEAR) };
if (!S.b) { S.b = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, S.b); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,1, 1,-1,0,1, -1,1,0,1, 1,1,0,1]), g.STATIC_DRAW) }
const orig = tex(w, h, u8(src), g.RGB); let cur = orig, cw = w, ch = h; const trash = [orig]; const ex = {};
for (const [k, d, ew, eh] of extra) { ex[k] = tex(ew, eh, u8(d), g.RGBA); if (k != 'uMap') near(ex[k]); trash.push(ex[k]) }
let fb = null; for (const [f, W, H, u] of passes) { if (!S.p[f]) { const mk = (t, s) => { const o = g.createShader(t); g.shaderSource(o, s); g.compileShader(o); if (!g.getShaderParameter(o, g.COMPILE_STATUS)) throw g.getShaderInfoLog(o); return o };
  const p = g.createProgram(); g.attachShader(p, mk(g.VERTEX_SHADER, v)); g.attachShader(p, mk(g.FRAGMENT_SHADER, f)); g.linkProgram(p); if (!g.getProgramParameter(p, g.LINK_STATUS)) throw g.getProgramInfoLog(p); S.p[f] = p }
 const p = S.p[f]; g.useProgram(p); const l = g.getAttribLocation(p, 'aFramePosition'); g.enableVertexAttribArray(l); g.vertexAttribPointer(l, 4, g.FLOAT, false, 0, 0);
 for (const t of [cur, orig]) (u.exact ? near : soft)(t);
 const out = tex(W, H, null, g.RGBA); trash.push(out); fb = g.createFramebuffer(); g.bindFramebuffer(g.FRAMEBUFFER, fb); g.framebufferTexture2D(g.FRAMEBUFFER, g.COLOR_ATTACHMENT0, g.TEXTURE_2D, out, 0);
 const L = n => g.getUniformLocation(p, n); g.activeTexture(g.TEXTURE0); g.bindTexture(g.TEXTURE_2D, cur); g.uniform1i(L('uTexSampler'), 0); g.activeTexture(g.TEXTURE1); g.bindTexture(g.TEXTURE_2D, orig); g.uniform1i(L('uOrig'), 1);
 let n = 2; for (const k in ex) { g.activeTexture(g.TEXTURE0 + n); g.bindTexture(g.TEXTURE_2D, ex[k]); g.uniform1i(L(k), n++) } g.activeTexture(g.TEXTURE0);
 g.uniform2f(L('uTexel'), 1/cw, 1/ch); g.uniform2f(L('uOrigTexel'), 1/w, 1/h); g.uniform2f(L('uOut'), W, H);
 for (const k in u) { const x = u[k]; Array.isArray(x) ? g['uniform' + x.length + 'fv'](L(k), x) : g.uniform1f(L(k), x) }
 g.viewport(0, 0, W, H); g.drawArrays(g.TRIANGLE_STRIP, 0, 4); cur = out; cw = W; ch = H }
const o = new Uint8Array(cw * ch * 4); g.readPixels(0, 0, cw, ch, g.RGBA, g.UNSIGNED_BYTE, o); const e = g.getError(); if (e) throw 'gl error ' + e; g.bindFramebuffer(g.FRAMEBUFFER, null); trash.forEach(t => g.deleteTexture(t));
let s = ''; for (let i = 0; i < o.length; i += 32768) s += String.fromCharCode.apply(null, o.subarray(i, i + 32768)); return btoa(s) }'''

class Gl:
    def __enter__(self):
        self.pw = sync_playwright().start()
        self.b = self.pw.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'])
        self.page = self.b.new_page(); return self
    def __exit__(self, *_): self.b.close(); self.pw.stop()
    def run(self, frame, passes, extra=None):
        """frame: HxWx3 uint8. passes: (fragment, width, height, uniforms). extra: name -> HxWx4 uint8. exact=1 reads film and last pass unblended. Row 0 stays row 0."""
        h, w = frame.shape[:2]; enc = lambda a: base64.b64encode(np.ascontiguousarray(a).tobytes()).decode()
        raw = self.page.evaluate(JS, [VERT, [list(p) for p in passes], enc(frame), w, h, [[k, enc(a), a.shape[1], a.shape[0]] for k, a in (extra or {}).items()]])
        W, H = passes[-1][1:3]; return np.frombuffer(base64.b64decode(raw), np.uint8).reshape(H, W, 4)[:, :, :3]
