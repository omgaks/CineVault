"""Run with Python, moderngl and numpy on a headless EGL machine.
Uses production shader bodies with the desktop GLSL compatibility preamble.
"""
from pathlib import Path
import re
import moderngl as gl
import numpy as np

source = (Path(__file__).resolve().parents[1] /
          'app/src/main/java/com/sole/cinevault/picture/PictureShader.kt').read_text()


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

    def render(swap, amount, sharp=.90):
        tex.write(frame.tobytes())
        for key, val in dict(uLayout=1., uSwap=float(swap), uAmount=amount, uSharpen=sharp,
                             uSharpenGuard=.6, uColour=.15, uDeband=.4, uRepairScale=.82,
                             uChromaScale=.8).items():
            program[key].value = val
        vao.render(gl.TRIANGLE_STRIP)
        return np.frombuffer(target.read(components=3), dtype='u1').reshape(frame.shape)

    assert np.array_equal(render(False, 0.), frame)
    assert np.array_equal(render(True, 0.), np.roll(frame, mid, axis=1))
    enhanced = render(False, 1.)
    difference = np.count_nonzero(enhanced != render(False, 1., 0.))
    assert difference > 0
    frame[:, mid:] = [243, 211, 123]
    assert np.array_equal(enhanced[:, :mid], render(False, 1.)[:, :mid])
    assert np.array_equal(enhanced[:, :mid], render(True, 1.)[:, mid:])
    print(width, height, 'swap and seam isolation passed, sharpen changed channels', difference)
    tex.release()
    target.release()
