// Roda o shader TIMEWARP_FS (copiado do VrRenderer.kt, sem mudar a conta) num WebGL de verdade (Chromium/SwiftShader)
// e compara cada pixel com a referencia Java (Timewarp.sample). Uso: node shader_test.js <expected.json>
const fs = require('fs');
const { chromium } = require('playwright');
const kt = fs.readFileSync(__dirname + '/../../app/src/main/java/com/stormvr/app/vrroom/VrRenderer.kt', 'utf8');
const grab = (name) => { const m = kt.match(new RegExp('private const val ' + name + ' = """([\\s\\S]*?)"""')); if (!m) throw new Error('shader ' + name + ' nao achado'); return m[1]; };
// WebGL nao tem textura OES de camera: troca so o TIPO do sampler (a conta fica igual)
const fsSrc = grab('TIMEWARP_FS').replace('#extension GL_OES_EGL_image_external : require', '').replace('samplerExternalOES', 'sampler2D');
const vsSrc = grab('TW_VS');
const exp = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
(async () => {
  const browser = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage();
  const res = await page.evaluate(({ vsSrc, fsSrc, exp }) => {
    const W = exp.W, H = exp.H, N = 256;
    const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const gl = cv.getContext('webgl', { antialias: false, preserveDrawingBuffer: true });
    if (!gl) return { err: 'sem WebGL' };
    const sh = (t, src) => { const s = gl.createShader(t); gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s)); return s; };
    const pr = gl.createProgram(); gl.attachShader(pr, sh(gl.VERTEX_SHADER, vsSrc)); gl.attachShader(pr, sh(gl.FRAGMENT_SHADER, fsSrc)); gl.linkProgram(pr);
    if (!gl.getProgramParameter(pr, gl.LINK_STATUS)) return { err: gl.getProgramInfoLog(pr) };
    gl.useProgram(pr);
    // textura de coordenadas: texel (i,j) com j = linha a partir de t=0. R = i, G = 255 - j (y para baixo), B = i
    const data = new Uint8Array(N * N * 4);
    for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) { const o = (j * N + i) * 4; data[o] = i; data[o + 1] = 255 - j; data[o + 2] = i; data[o + 3] = 255; }
    const tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, N, N, 0, gl.RGBA, gl.UNSIGNED_BYTE, data);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    const U = (n) => gl.getUniformLocation(pr, n);
    gl.uniform1i(U('uTexture'), 0);
    gl.uniformMatrix4fv(U('uTex'), false, new Float32Array([1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]));
    gl.uniformMatrix3fv(U('uM'), false, new Float32Array(exp.m));
    gl.uniform2f(U('uTan'), exp.tan[0], exp.tan[1]);
    gl.uniform4f(U('uLens'), exp.lens[0], exp.lens[1], exp.lens[2], exp.lens[3]);
    gl.uniform1f(U('uChroma'), exp.chroma); gl.uniform1f(U('uLensOn'), 1);
    gl.uniform2f(U('uScale'), 1, 1);
    const buf = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, buf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1,-1, 1,-1, -1,1, 1,1]), gl.STATIC_DRAW);
    const a = gl.getAttribLocation(pr, 'aPos'); gl.enableVertexAttribArray(a); gl.vertexAttribPointer(a, 2, gl.FLOAT, false, 8, 0);
    gl.viewport(0, 0, W, H); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    const px = new Uint8Array(W * H * 4); gl.readPixels(0, 0, W, H, gl.RGBA, gl.UNSIGNED_BYTE, px);
    // compara: readPixels comeca na linha de BAIXO
    const idx = (c) => Math.min(N - 1, Math.max(0, Math.floor(c * N)));
    let bad = 0, checked = 0, black = 0, worst = '';
    for (let r = 0; r < H; r++) for (let c = 0; c < W; c++) {
      const o = ((H - 1 - r) * W + c) * 4, e = exp.px[r * W + c];
      const got = [px[o], px[o + 1], px[o + 2]];
      const want = [e[0] === null ? 0 : idx(e[0]), e[1] === null ? 0 : 255 - idx(1 - e[1]), e[2] === null ? 0 : idx(e[2])];
      for (let k = 0; k < 3; k++) {
        checked++; if (e[k] === null) black++;
        if (Math.abs(got[k] - want[k]) > 1) { bad++; if (!worst) worst = `pixel (${c},${r}) canal ${k}: shader ${got[k]} java ${want[k]}`; }
      }
    }
    return { bad, checked, black, worst };
  }, { vsSrc, fsSrc, exp });
  await browser.close();
  if (res.err) { console.log('FALHOU: ' + res.err); process.exit(1); }
  console.log(`shader (WebGL) == Java: ${res.checked - res.bad}/${res.checked} valores iguais (${res.black} fora da imagem = preto)` + (res.bad ? ' | primeira diferenca: ' + res.worst : ''));
  process.exit(res.bad ? 1 : 0);
})();
