"""Run with Python, moderngl and numpy on a headless EGL machine.
Uses production shader bodies with the desktop GLSL compatibility preamble.
"""
from pathlib import Path
import re
import moderngl as gl
import numpy as np

source = (Path(__file__).resolve().parents[1] /
          'app/src/main/java/com/sole/cinevault/picture/PictureShader.kt').read_text()


# Inline the same raw Kotlin constant used by the production compiler.
noise = (Path(__file__).resolve().parents[1] /
         'app/src/main/java/com/sole/cinevault/picture/PictureNoise.kt').read_text()
source = source.replace('${PictureNoise.GLSL}', re.search(r'const val GLSL = """(.*?)"""', noise, re.S)[1])


def shader(name):
    body = re.search(name + '="""(.*?)"""', source, re.S)[1]
    return '#version 120\n' + body.replace('precision highp float;', '')


ctx = gl.create_standalone_context(backend='egl', require=210)
print(ctx.info['GL_RENDERER'])
program = ctx.program(vertex_shader=shader('VERTEX_SHADER'), fragment_shader=shader('FRAGMENT_SHADER'))
quad = ctx.buffer(np.array([[-1,-1],[1,-1],[-1,1],[1,1]], 'f4'))
vao = ctx.vertex_array(program, [(quad, "2f", "aFramePosition")])
for width in (1920, 3840):
    height = 1080
    mid = width // 2
    frame = np.zeros((height, width, 3), dtype='u1')
    frame[:, :mid] = [150, 72, 52]
    frame[:, 100:105] = [105, 55, 52]
    frame[:, mid:] = [6, 28, 224]
    target = ctx.simple_framebuffer((width, height), components=3)
    target.use()
    tex = ctx.texture((width, height), 3)
    tex.filter = gl.LINEAR, gl.LINEAR
    tex.use()
    program['uTexel'].value = (1 / width, 1 / height)

    def render(swap, amount, sharp=.90, viewport=(1.,1.,0.,0.)):
        tex.write(frame.tobytes())
        for key, val in dict(uViewport=viewport, uLayout=1., uSwap=float(swap), uAmount=amount, uSharpen=sharp,
                             uSharpenGuard=.6, uColour=.15, uDeband=.4, uRepairScale=.82,
                             uChromaScale=.8).items():
            program[key].value = val
        vao.render(gl.TRIANGLE_STRIP)
        return np.frombuffer(target.read(components=3), dtype='u1').reshape(frame.shape)

    assert np.array_equal(render(False, 0.), frame)
    for view in ((.7,.7,.06,-.1),(1.5,1.5,.15,.05)):
        zoom = render(False, 0., viewport=view)
        assert np.array_equal(render(True, 0., viewport=view), np.roll(zoom, mid, axis=1))
        assert not zoom[:,:mid,2].max() > 52 and not zoom[:,mid:,0].max() > 6
    assert np.array_equal(render(True, 0.), np.roll(frame, mid, axis=1))
    enhanced = render(False, 1.)
    difference = np.count_nonzero(enhanced != render(False, 1., 0.))
    assert difference > 0
    frame[:, mid:] = [243, 211, 123]
    assert np.array_equal(enhanced[:, :mid], render(False, 1.)[:, :mid])
    # Mirrored interpolation changes 11 channels by one LSB on Mesa at both
    # widths. Keep raw mapping and cross-eye contamination bit-exact above.
    residual = np.abs(enhanced[:, :mid].astype(np.int16) - render(True, 1.)[:, mid:])
    assert residual.max() <= 1 and np.count_nonzero(residual) <= 11, (residual.max(), np.count_nonzero(residual))
    print(width, height, 'swap and seam isolation passed, sharpen changed channels', difference)
    # A common calibration grid plus independent L/R fiducials. Check
    # relative coordinates and the active rectangle after ultrawide fit.
    frame.fill(0)
    for eye in (0, 1):
        tile = frame[:, eye * mid:(eye + 1) * mid]
        tile[:, :, eye * 2] = 128
        tile[::90, :, 1] = 255
        tile[:, ::mid // 12, 1] = 255
    fit = (16/9)/(1920/800)
    grid = render(False, 0., viewport=(1.,fit,0.,0.))
    assert np.array_equal(grid[:, :mid, 1], grid[:, mid:, 1])
    assert grid[:, :mid, 2].max() == grid[:, mid:, 0].max() == 0
    for eye in (0, 1):
        mask = grid[:, eye * mid:(eye + 1) * mid, eye * 2] > 0
        rows = np.flatnonzero(mask.any(axis=1))
        assert len(rows) == 800 and rows[0] == 140 and mask.all(axis=0).sum() == 0
        assert mask[rows].all()
    assert np.array_equal(render(True, 0., viewport=(1.,fit,0.,0.)), np.roll(grid, mid, axis=1))
    print(width, 'L/R grid and centered 2.40:1 fit passed')
    tex.release()
    target.release()

# Run the actual terminal packing pass separately from the enhancement pass.
mono = (Path(__file__).resolve().parents[1] /
        'app/src/main/java/com/sole/cinevault/glasses/display/MonoEyeVideoEffect.kt').read_text()


def packing_shader(name):
    body = re.search(name + r' = """(.*?)"""', mono, re.S)[1]
    return '#version 120\n' + body.replace('precision highp float;', '')


packing = ctx.program(vertex_shader=packing_shader('VERTEX'), fragment_shader=packing_shader('FRAGMENT'))
mesh = ctx.vertex_array(packing, [(quad, "2f", "aFramePosition")])
for w, h in [(1920, 1080), (3840, 2160), (1920, 800), (1080, 1920)]:
    pixels = np.zeros((h, w, 3), dtype='u1')
    pixels[:, :w//2] = [234, 11, 5]
    pixels[:, w//2:] = [7, 44, 201]
    tex = ctx.texture((w, h), 3, pixels.tobytes())
    tex.repeat_x = tex.repeat_y = False
    tex.use()
    out_h = min(h, 1080)
    eye_w = int(out_h * (16/9)) // 2 * 2
    target = ctx.simple_framebuffer((2 * eye_w, out_h), components=3)
    target.use()
    scale = (min(1., (w/h)/(16/9)), min(1., (16/9)/(w/h)))

    def pack(tab=False, swap=False):
        for key, val in dict(uTopBottom=float(tab), uSwapEyes=float(swap),
                             uHalfTexelY=.5/h, uPan=(0., 0.),
                             uContentScale=(1., 1.) if tab else scale).items():
            packing[key].value = val
        mesh.render(gl.TRIANGLE_STRIP)
        return np.frombuffer(target.read(components=3), dtype='u1').reshape(out_h, eye_w * 2, 3)

    both = pack()
    left, right = both[:, :eye_w], both[:, eye_w:]
    assert np.max(np.abs(left.astype(int) - right.astype(int))) <= 1
    active = np.any(left, axis=2)
    assert abs(active.any(axis=0).sum() - eye_w * scale[0]) <= 1
    assert abs(active.any(axis=1).sum() - out_h * scale[1]) <= 1
    assert np.max(left[:, :, 0]) > 220 and np.max(left[:, :, 2]) > 190
    pixels[:h//2] = [239, 42, 9]
    pixels[h//2:] = [4, 119, 202]
    tex.write(pixels.tobytes())
    normal = pack(True)
    assert np.all(normal[:, :eye_w, 2] > 180) and np.all(normal[:, eye_w:, 0] > 210)
    assert np.array_equal(pack(True, True), np.roll(normal, eye_w, axis=1))
    print(w, h, 'mono eye equality, aspect fit and top/bottom reversal passed')
    target.release()
    tex.release()
