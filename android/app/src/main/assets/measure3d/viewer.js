"use strict";

// Coordinates in the GLB are in body heights, with the origin halfway up the figure.
const canvas = document.querySelector("canvas");
const male = location.search === "?male";
// Keep the last frame in a regular canvas while WebView composites the page.
const display = canvas.getContext("2d");
const surface = document.createElement("canvas");
const gl = surface.getContext("webgl", {alpha: true, antialias: true, depth: true});
let meshes, uniforms, texture;
let angle = 0, selected = "waist", accent = [1, .72, .29], ink = [.15, .12, .09];

const levels = {
  head: [.067, .068], neck: [.157, .167], shoulder: [.215, .225], chest: [.282, .307],
  waist: [.391, .386], hips: [.512, .496], Arm: [.308, .316], Thigh: [.615, .605], Calf: [.785, .790],
};

function shader(type, source) {
  const result = gl.createShader(type);
  gl.shaderSource(result, source);
  gl.compileShader(result);
  if (!gl.getShaderParameter(result, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(result));
  return result;
}

function setupProgram() {
  const program = gl.createProgram();
  gl.attachShader(program, shader(gl.VERTEX_SHADER, `
    attribute vec3 position;
    attribute vec2 uv;
    uniform vec2 rotation, viewport;
    varying vec2 tex;
    varying vec3 local;
    void main() {
      local = position;
      tex = uv;
      float x = rotation.x * position.x + rotation.y * position.z;
      float z = rotation.x * position.z - rotation.y * position.x;
      gl_Position = vec4(x * viewport.x, position.y * viewport.y, -z, 1.);
    }`));
  gl.attachShader(program, shader(gl.FRAGMENT_SHADER, `
    precision mediump float;
    uniform sampler2D skin;
    uniform float level, band, marked;
    uniform vec3 accent, ink;
    varying vec2 tex;
    varying vec3 local;
    void main() {
      vec3 color = texture2D(skin, tex).rgb;
      float dy = .5 - local.y - level;
      float edge = 1. - smoothstep(.7 * band, band, abs(dy));
      float tick = 1. - smoothstep(.10,.23,fract(tex.x * 350.));
      vec3 tape = mix(accent, ink, .72 * tick * (1. - step(0.,dy)));
      gl_FragColor = vec4(mix(color, tape, marked * edge), 1.);
    }`));
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program));
  gl.useProgram(program);
  uniforms = Object.fromEntries(["rotation","viewport","level","band","marked","accent","ink"]
    .map(name => [name, gl.getUniformLocation(program, name)]));
  return [gl.getAttribLocation(program,"position"), gl.getAttribLocation(program,"uv")];
}

// Read the indexed, textured primitives of the two bundled glTF 2.0 models.
async function loadModel() {
  if (!gl || !display) throw Error("Renderer unavailable");
  const [position, uv] = setupProgram();
  const response = await fetch(male ? "male.glb" : "female.glb");
  if (!response.ok) throw Error("Model unavailable");
  const file = await response.arrayBuffer();
  const jsonLength = new DataView(file).getUint32(12, true);
  const model = JSON.parse(new TextDecoder().decode(new Uint8Array(file, 20, jsonLength)));
  const binStart = 28 + jsonLength;
  function bytes(viewIndex) {
    const view = model.bufferViews[viewIndex];
    return new Uint8Array(file, binStart + view.byteOffset, view.byteLength);
  }
  function buffer(accessorIndex, target) {
    const object = gl.createBuffer();
    gl.bindBuffer(target,object);
    gl.bufferData(target,bytes(model.accessors[accessorIndex].bufferView),gl.STATIC_DRAW);
    return object;
  }
  const parts = model.meshes[0].primitives.map(p => ({
    region: p.extras.region,
    count: model.accessors[p.indices].count,
    positions: buffer(p.attributes.POSITION, gl.ARRAY_BUFFER),
    coords: buffer(p.attributes.TEXCOORD_0, gl.ARRAY_BUFFER),
    indices: buffer(p.indices, gl.ELEMENT_ARRAY_BUFFER),
  }));
  const url = URL.createObjectURL(new Blob([bytes(model.images[0].bufferView)], {type:"image/jpeg"}));
  try {
    const img = new Image();
    await new Promise((resolve,reject) => { img.onload = resolve; img.onerror = reject; img.src = url; });
    texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, img);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  } finally { URL.revokeObjectURL(url); }
  gl.enable(gl.DEPTH_TEST);
  gl.enableVertexAttribArray(position);
  gl.enableVertexAttribArray(uv);
  meshes = {position, uv, parts};
  draw();
}

function draw() {
  if (!meshes || !canvas.clientWidth || !canvas.clientHeight) return;
  const dpr = Math.min(window.devicePixelRatio || 1, 3);
  const w = Math.max(1,Math.round(canvas.clientWidth*dpr)), h = Math.max(1,Math.round(canvas.clientHeight*dpr));
  if (surface.width !== w || surface.height !== h) { surface.width = w; surface.height = h; }
  gl.viewport(0,0,w,h);
  gl.clearColor(0,0,0,0);
  gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
  const scale = Math.min(1.94,1.94*w/h/(male ? .32 : .41));
  gl.uniform2f(uniforms.viewport, scale*h/w, scale);
  gl.uniform2f(uniforms.rotation, Math.cos(angle), Math.sin(angle));
  const limb = /^(left|right)(Arm|Thigh|Calf)$/.exec(selected);
  const level = levels[limb ? limb[2] : selected] || levels.waist;
  const region = limb ? (limb[2] === "Arm" ? "arm" : "leg") + (limb[1] === "left" ? "R" : "L") : "trunk";
  gl.uniform1f(uniforms.level,level[male ? 0 : 1]);
  gl.uniform1f(uniforms.band,Math.max(.003,1.6*dpr/(h*scale*.5)));
  gl.uniform3fv(uniforms.accent,accent);
  gl.uniform3fv(uniforms.ink,ink);
  for (const p of meshes.parts) {
    gl.uniform1f(uniforms.marked, Number(p.region === region || (selected === "shoulder" && p.region.startsWith("arm"))));
    gl.bindBuffer(gl.ARRAY_BUFFER,p.positions);
    gl.vertexAttribPointer(meshes.position,3,gl.FLOAT,false,0,0);
    gl.bindBuffer(gl.ARRAY_BUFFER,p.coords);
    gl.vertexAttribPointer(meshes.uv,2,gl.FLOAT,false,0,0);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,p.indices);
    gl.drawElements(gl.TRIANGLES,p.count,gl.UNSIGNED_SHORT,0);
  }
  if (document.title !== "ready") {
    // At every rotation the center of the upper torso is opaque.
    const pixel = new Uint8Array(4);
    gl.readPixels(Math.floor(w / 2), Math.floor(h * .55), 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, pixel);
    if (!pixel[3] || gl.getError() !== gl.NO_ERROR) { showFallback(); return; }
  }
  if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
  display.globalCompositeOperation = "copy";
  display.drawImage(surface, 0, 0);
  if (document.title !== "ready") document.title = "ready";
}

function showFallback() {
  meshes = null;
  if (display) display.clearRect(0, 0, canvas.width, canvas.height);
  document.title = "fallback";
}

// Embedded Android WebView can report a zero-height CSS viewport during layout.
// The measured native bounds are physical pixels, including the display density.
window.setFigureSize = (width, height) => {
  const density = window.devicePixelRatio || 1;
  document.documentElement.style.width = (width / density) + "px";
  document.documentElement.style.height = (height / density) + "px";
  draw();
};

window.setFigure = (degrees, key, color, marks) => {
  angle = degrees*Math.PI/180;
  selected = key;
  const rgb = n => [((n>>16)&255)/255, ((n>>8)&255)/255, (n&255)/255];
  accent = rgb(color);
  ink = rgb(marks);
  draw();
};
surface.addEventListener("webglcontextlost", e => { e.preventDefault(); showFallback(); });
surface.addEventListener("webglcontextrestored", () => loadModel().catch(showFallback));
window.addEventListener("resize", draw);
loadModel().catch(showFallback);
