"use strict";

// Normalize the model to one body height, with the origin halfway up the figure.
const canvas = document.querySelector("canvas");
const male = location.search === "?male";
// Keep the last frame in a regular canvas while WebView composites the page.
const display = canvas.getContext("2d");
const surface = document.createElement("canvas");
const gl = surface.getContext("webgl", {alpha: true, antialias: true, depth: true});
let meshes, uniforms, texture;
let angle = 0, selected = "", accent = [1, .72, .29], ink = [.15, .12, .09];

const levels = {
  head: [.061, .068], neck: [.152, .167], shoulder: [.215, .225], chest: [.266, .307],
  waist: [.384, .386], hips: [.508, .496], Arm: [.307, .316], Thigh: [.635, .605], Calf: [.785, .790],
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
    attribute vec3 normal;
    attribute vec2 longitude;
    varying vec2 meridian;
    uniform vec2 rotation, viewport;
    varying vec3 direction;
    varying vec3 local;
    void main() {
      local = ${male ? "position / 1.72 - vec3(0., .5, 0.)" : "position"};
      direction = normal;
      meridian = longitude;
      float x = rotation.x * local.x + rotation.y * local.z;
      float z = rotation.x * local.z - rotation.y * local.x;
      // A slightly elevated camera exposes the instep and separates the toes.
      float tilt = ${male ? ".073" : "0."};
      float height = local.y * cos(tilt) - z * sin(tilt);
      gl_Position = vec4(x * viewport.x, height * viewport.y, -z * cos(tilt) - local.y * sin(tilt), 1.);
    }`));
  gl.attachShader(program, shader(gl.FRAGMENT_SHADER, `
    precision highp float;
    uniform sampler2D skin;
    uniform float level, band, marked;
    uniform vec3 accent, ink;
    uniform float part;
    varying vec2 meridian;
    uniform vec2 rotation;
    varying vec3 direction;
    varying vec3 local;
    const bool male = ${male};
    vec3 atlas(float x, float y) {
      return texture2D(skin,vec2(x/1536.,y/1024.)).rgb;
    }
    float ridge(float value,float width) {
      return 1.-smoothstep(0.,width,abs(value));
    }
    vec3 material(vec3 p, vec3 n) {
      float y = p.y, x = abs(p.x);
      float u = atan(-meridian.x,-meridian.y)/6.2831853 + .5;
      vec3 skinTone = male ? vec3(.835,.665,.56) : vec3(.96,.75,.615);
      if (part==0. && y<161.) {
        float v = (y-3.)*(male ? 1.818 : 1.858)+2.;
        if (!male) v += 7.*ridge(y-113.,40.);
        vec3 head = atlas(2.+u*508.,v);
        float chin = smoothstep(25.,60.,p.z);
        return mix(head,skinTone,smoothstep(119.+17.*chin,147.+14.*chin,y));
      }
      if (part==1.) {
        float h = (y-194.)/(male ? 391. : 424.);
        vec3 arm = atlas(896.+(u-.5)*140.,clamp(h*1020.,30.,675.));
        float mask = smoothstep(256.,295.,y)*(1.-smoothstep(.65,.78,h));
        float knuckles = ridge(h-.865,.035)*ridge(fract((p.z+(male ? 6. : 19.))/9.7)-.5,.4);
        return mix(skinTone,arm,mask*.73)*(1.-.08*smoothstep(.72,.93,h)-.065*knuckles);
      }
      if (part==0. && y<(male ? 466.+4.*ridge(x,93.) : 401.+15.*ridge(x,88.))) {
        float side = smoothstep(-25.,20.,p.z);
        float base = male ? 480. : 348.+12.*smoothstep(0.,88.,x);
        float opening = mix(male ? 184. : 209.,male ? 223. : 274.,side);
        float inner = mix(male ? 47. : 37.,male ? 46. : 59.,side);
        float outer = mix(male ? 66. : 55.,male ? 66. : 75.,side);
        float neckline = length(vec2(x/inner,max(0.,y-(male ? 170. : 185.))/(opening-(male ? 170. : 185.))));
        float armhole = outer+52.*pow(smoothstep(197.,302.,y),2.)-x;
        float edge = min(min(base-y,(neckline-1.)*inner),armhole);
        float angle = atan(p.x,p.z)/6.2831853;
        float v = (y-3.)*(male ? 1.818 : 1.858)+2.;
        vec3 shirt = male ? vec3(.9,.89,.92) : vec3(.53,.71,.917);
        vec3 detail = atlas(256.+angle*508.,v);
        float zone = smoothstep(male ? 250. : 273.,male ? 279. : 293.,y)*(1.-smoothstep(45.,74.,x))*side;
        if (!male) zone *= 1.-smoothstep(317.,337.,y);
        shirt = mix(shirt,detail,zone*.76);
        shirt += .045*ridge(edge-3.,3.);
        float chest = smoothstep(185.,212.,y)*(1.-smoothstep(male ? 207. : 244.,male ? 216. : 268.,y));
        float belly = smoothstep(360.,380.,y)*(1.-smoothstep(397.,409.,y));
        vec3 body = mix(skinTone,detail,(1.-smoothstep(6.,21.,x))*side*max(chest*.45,belly)*.75);
        body *= 1.-.075*ridge(y-(male ? 184. : 201.)+x*.19,7.)*ridge(x-38.,38.)*side;
        return mix(body,shirt,smoothstep(-.9,.9,edge));
      }
      float hem = male ? 589.+6.*ridge(x-65.,60.) : 562.+7.*ridge(x-50.,77.);
      if (y<hem) {
        vec3 shorts = male ? vec3(.32,.322,.265) : vec3(.49,.675,.89);
        float angle = atan(p.x,p.z)/6.2831853;
        float v = (y-3.)*(male ? 1.818 : 1.858)+2.;
        vec3 fabric = atlas(256.+angle*508.,min(1018.,v));
        float weight = smoothstep(.1,.6,n.z)*(1.-smoothstep(55.,85.,x))*(1.-smoothstep(526.,551.,y))*smoothstep(male ? 466. : 415.,male ? 476. : 427.,y);
        shorts = mix(shorts,fabric,weight);
        float waistband = male ? 466.+4.*ridge(x,93.) : 401.+15.*ridge(x,88.);
        shorts *= 1.-.09*ridge(hem-y-4.,3.)-.18*ridge(x,15.)*smoothstep(503.,548.,y)-.12*ridge(y-waistband,6.);
        return shorts;
      }
      float v = (y-490.)*2.+2.;
      vec3 leg = atlas(1408.+(u-.5)*251.,clamp(v,280.,804.));
      leg = mix(skinTone,leg,smoothstep(hem,641.,y)*(1.-smoothstep(870.,916.,y))*.78);
      if (y>900.) {
        float center = (male ? 81. : 109.)+.28*max(0.,p.z);
        float ankle = (male ? 945. : 930.)-19.*smoothstep(-10.,10.,p.z)-7.*ridge(p.z+50.,26.);
        vec3 shoe = male ? vec3(.25,.255,.27) : vec3(.505,.68,.87);
        shoe *= 1.-.31*ridge(y-ankle-2.,6.);
        shoe = mix(shoe,vec3(.9,.91,.92),smoothstep(977.,981.,y));
        shoe += .34*ridge(fract((p.z+3.+abs(x-center)*.3)/10.)-.5,.24)*ridge(x-center,24.)*smoothstep(5.,16.,p.z)*(1.-smoothstep(50.,62.,p.z))*smoothstep(.18,.6,n.y);
        shoe += .08*ridge(y-966.+p.z*.17,4.)*ridge(p.z,45.);
        return mix(leg,shoe,smoothstep(ankle-1.,ankle+1.,y));
      }
      return leg;
    }
    void main() {
      vec3 n = normalize(direction);
      vec3 p = vec3(local.x,.5-local.y,local.z)*1000.;
      vec3 view = vec3(dot(rotation,n.xz),n.y,rotation.x*n.z-rotation.y*n.x);
      float light = .81+.22*max(0.,dot(view,vec3(-.44,.55,.71)))+.055*view.z;
      // The male mesh has a separate UV island for each anatomical surface.
      vec3 color = male ? texture2D(skin, meridian).rgb * light : material(p,n)*light;
      if (male) {
        float rim = pow(1. - clamp(view.z,0.,1.), 3.);
        color += vec3(.034,.032,.030)*rim;
        // Local occlusion below the alar rim, in model space so it follows rotation.
        if (part == 0. && p.y < 120. && p.z > 56.) {
          vec2 nose = vec2(abs(p.x) - 5.85, p.y - 107.85);
          vec2 d = vec2(nose.x * .47, (nose.y + .28 * nose.x) * .78);
          color *= 1. - .43 * exp(-dot(d,d));
        }
      }
      float dy = .5 - local.y - level;
      float edge = 1. - smoothstep(.7 * band, band, abs(dy));
      float around = male ? meridian.x * 1536. / (part == 0. ? 7.8 : part == 1. ? 6. : 9.5)
                          : (atan(meridian.x,meridian.y)/6.2831853+.5)*(part==0. ? 96. : 44.);
      float tick = 1. - smoothstep(.10,.23,fract(around));
      vec3 tape = mix(accent, ink, .72 * tick * (1. - step(0.,dy)));
      gl_FragColor = vec4(mix(color, tape, marked * edge), 1.);
    }`));
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program));
  gl.useProgram(program);
  uniforms = Object.fromEntries(["rotation","viewport","level","band","marked","accent","ink","part"]
    .map(name => [name, gl.getUniformLocation(program, name)]));
  return ["position","normal","longitude"].map(name => gl.getAttribLocation(program,name));
}

// Read the indexed, textured primitives of the two bundled glTF 2.0 models.
async function loadModel() {
  if (!gl || !display) throw Error("Renderer unavailable");
  const [position, normal, longitude] = setupProgram();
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
  function buffer(data, target) {
    const object = gl.createBuffer();
    gl.bindBuffer(target,object);
    gl.bufferData(target,data,gl.STATIC_DRAW);
    return object;
  }
  let parts;
  if (male) {
    const attributes = model.meshes[0].primitives[0].attributes;
    function bind(name, location, count, type = gl.FLOAT) {
      const accessor = model.accessors[attributes[name]];
      buffer(bytes(accessor.bufferView), gl.ARRAY_BUFFER);
      gl.enableVertexAttribArray(location);
      gl.vertexAttribPointer(location, count, type, !!accessor.normalized, 0, 0);
    }
    bind("POSITION", position, 3);
    bind("NORMAL", normal, 3);
    bind("TEXCOORD_0", longitude, 2);
    // Sculta's parts share a single position/normal/UV stream. Rebase their
    // local indices once so each measurement region still takes one draw call.
    const groups = new Map();
    for (const mesh of model.meshes) {
      for (const p of mesh.primitives) {
        const pos = model.accessors[p.attributes.POSITION];
        const first = (pos.byteOffset || 0) / 12;
        const indices = model.accessors[p.indices];
        const data = bytes(indices.bufferView);
        const local = new Uint16Array(file, data.byteOffset + (indices.byteOffset || 0), indices.count);
        const region = p.extras.region;
        if (!groups.has(region)) groups.set(region, []);
        const group = groups.get(region);
        for (const index of local) group.push(first + index);
      }
    }
    parts = Array.from(groups, ([region, indices]) => ({
      region, count: indices.length,
      indices: buffer(new Uint16Array(indices), gl.ELEMENT_ARRAY_BUFFER),
    }));
  } else {
    const profiles = {};
    for (const p of model.meshes[0].primitives) {
      const data = bytes(model.accessors[p.attributes.POSITION].bufferView);
      profiles[p.extras.region] = new Float32Array(file,data.byteOffset,data.byteLength/4);
    }
    const {vertices,groups} = buildFigure(male,profiles);
    buffer(vertices,gl.ARRAY_BUFFER);
    gl.enableVertexAttribArray(position);
    gl.enableVertexAttribArray(normal);
    gl.enableVertexAttribArray(longitude);
    gl.vertexAttribPointer(position,3,gl.FLOAT,false,32,0);
    gl.vertexAttribPointer(normal,3,gl.FLOAT,false,32,12);
    gl.vertexAttribPointer(longitude,2,gl.FLOAT,false,32,24);
    parts = Object.entries(groups).map(([region,indices]) => ({
      region, count: indices.length, indices: buffer(new Uint16Array(indices), gl.ELEMENT_ARRAY_BUFFER),
    }));
  }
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
  meshes = {parts};
  draw();
}

function draw() {
  if (!meshes || !canvas.clientWidth || !canvas.clientHeight) return;
  const dpr = Math.min(window.devicePixelRatio || 1, 3);
  // Oversample only the small preview. Bound the WebGL surface on dense displays.
  const w = Math.max(1,Math.round(canvas.clientWidth*dpr)), h = Math.max(1,Math.round(canvas.clientHeight*dpr));
  const sampling = male ? Math.max(1, Math.min(1.5, 930/h)) : 1;
  const sw = Math.round(w*sampling), sh = Math.round(h*sampling);
  if (surface.width !== sw || surface.height !== sh) { surface.width = sw; surface.height = sh; }
  gl.viewport(0,0,sw,sh);
  gl.clearColor(0,0,0,0);
  gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
  const scale = Math.min(1.94,1.94*w/h/(male ? .406 : .41));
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
    gl.uniform1f(uniforms.marked, Number(!!selected && (p.region === region || (selected === "shoulder" && p.region.startsWith("arm")))));
    gl.uniform1f(uniforms.part, p.region === "trunk" ? 0 : p.region.startsWith("arm") ? 1 : 2);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,p.indices);
    gl.drawElements(gl.TRIANGLES,p.count,gl.UNSIGNED_SHORT,0);
  }
  if (document.title !== "ready") {
    // At every rotation the center of the upper torso is opaque.
    const pixel = new Uint8Array(4);
    gl.readPixels(Math.floor(sw / 2), Math.floor(sh * .55), 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, pixel);
    if (!pixel[3] || gl.getError() !== gl.NO_ERROR) { showFallback(); return; }
  }
  if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
  display.clearRect(0,0,w,h);
  if (male) {
    // Contact shadows follow the model on the ground plane.
    for (const side of [-1,1]) {
      display.save();
      const unit = scale*h/2;
      display.translate(w/2, h/2 + unit*.499);
      display.scale(unit, unit*.073);
      display.rotate(-angle);
      display.translate(side*.096,.012);
      display.rotate(-side*.25);
      display.scale(.058,.113);
      const shadow = display.createRadialGradient(0,0,0,0,0,1);
      shadow.addColorStop(0,"rgba(26,17,14,.36)");
      shadow.addColorStop(1,"rgba(26,17,14,0)");
      display.fillStyle = shadow;
      display.fillRect(-1,-1,2,2);
      display.restore();
    }
  }
  display.drawImage(surface, 0, 0, w, h);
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

let frame = 0;
window.setFigure = (degrees, key, color, marks) => {
  angle = degrees*Math.PI/180;
  selected = key;
  const rgb = n => [((n>>16)&255)/255, ((n>>8)&255)/255, (n&255)/255];
  accent = rgb(color);
  ink = rgb(marks);
  if (!frame) frame = requestAnimationFrame(() => { frame = 0; draw(); });
};
surface.addEventListener("webglcontextlost", e => { e.preventDefault(); showFallback(); });
surface.addEventListener("webglcontextrestored", () => loadModel().catch(showFallback));
window.addEventListener("resize", draw);
loadModel().catch(showFallback);
