"use strict";

function buildFigure(male, profiles) {
  const points = [], faces = [];
  const tau = 2 * Math.PI;
  const clamp = x => Math.max(0, Math.min(1, x));
  const mix = (a, b, t) => a + (b - a) * t;
  const bump = x => Math.exp(-x * x);

  function point(x, y, z) {
    points.push({x, y, z, near: new Set(), normal: [0, 0, 0]});
    return points.length - 1;
  }

  function ring(count, sample) {
    return Array.from({length: count}, (_, i) => {
      const a = i * tau / count;
      const id = sample(a,i);
      points[id].angle = a;
      return id;
    });
  }

  function link(top, bottom, region) {
    for (let i = 0; i < top.length; i++) {
      const j = (i + 1) % top.length;
      const a = top[i], b = top[j], c = bottom[i], d = bottom[j];
      faces.push([a,b,c,region], [b,d,c,region]);
      points[a].near.add(b).add(c);
      points[b].near.add(a);
      points[c].near.add(a);
    }
  }

  function profile(name, y) {
    const data = profiles[name];
    const segments = 72;
    const stride = (segments + 1) * 3;
    const start = 500 - data[1] * 1000;
    const end = 500 - data[data.length - 2] * 1000;
    const row = clamp((y - start) / (end - start)) * (data.length / stride - 1);
    const index = Math.min(Math.floor(row), data.length / stride - 2);
    const at = k => mix(data[index * stride + k], data[(index + 1) * stride + k], row - index) * 1000;
    const left = at(segments * 3 / 4), right = at(segments * 9 / 4);
    return [(left + right) / 2, (right - left) / 2, at(2), at(segments * 3 / 2 + 2)];
  }

  function section(rows, y) {
    const i = rows.findIndex(row => row[0] >= y);
    if (i <= 0) return rows[i === 0 ? 0 : rows.length - 1].slice(1);
    const a = rows[i-1], b = rows[i];
    return a.slice(1).map((value,k) => mix(value,b[k+1],(y-a[0])/(b[0]-a[0])));
  }

  function oval(n, y, [center, radius, back, front], side = 1) {
    return ring(n, a => point(side * center + radius * Math.sin(a), y, mix(front, back, .5 + .5 * Math.cos(a))));
  }

  const torso = 'trunk';
  const shoulders = male ? [
    [153,36,-36,38],[165,50,-42,33],[182,82,-55,31],[193,106,-60,34],[202,116,-64,40],[212,124,-68,48],
  ] : [
    [153,34,-34,32],[172,41,-38,30],[185,65,-44,31],[192,101,-48,32],[201,119,-52,36],[212,128,-56,43],
  ];
  const deltoids = male ? [[212,124,104,-68,48],[230,134,91,-72,59],[252,136,88,-74,71]] :
    [[212,128,112,-56,43],[232,142,99,-62,68],[252,149,94,-65,90]];
  let prev;
  for (let y = 0; y <= 252; y += 2) {
    let [center, radius, back, front] = profile(torso, y);
    if (y < 153) {
      const blend = clamp((y - 128) / 25);
      radius = mix(radius, male ? 36 : 32, blend);
      center = 0;
      if (!male) {
        radius = Math.min(radius, section([[0,56],[84,55],[109,53],[128,47],[143,34],[151,32]],y)[0]);
        front -= 6*bump((y-112)/27);
      }
      if (y < 10) {
        const cap = Math.sqrt(y/10);
        radius *= cap;
        const mid = (front + back)/2;
        front = mix(mid,front,cap);
        back = mix(mid,back,cap);
      }
      if (y > 125) {
        front = section([[125,male ? 72 : 67],[133,male ? 69 : 64],[141,59],[145,51],[149,36],[153,shoulders[0][3]]],y)[0];
        back = mix(back,shoulders[0][2],clamp((y-125)/28));
      }
    } else {
      [radius,back,front] = section(shoulders,y);
      center = 0;
    }
    if (y>212) [radius,center,back,front] = section(deltoids,y);
    const row = ring(80, a => {
      if (y > 212) {
        const t = (y-212)/40;
        const arc = Math.abs(Math.asin(Math.sin(a)))/Math.PI;
        const u = Math.min(1,arc/.2);
        const phase = Math.max(0,(arc-.2)/.3)*Math.PI;
        const x = phase>0 ? mix(center,radius,.5-.5*Math.cos(phase)) : center*Math.sin(u*Math.PI/2);
        const seam = -15;
        const armZ = seam+(Math.cos(a)>0 ? -1 : 1)*(9+32*Math.sin(phase));
        const bodyZ = mix(seam, Math.cos(a)>0 ? back : front,Math.cos(u*Math.PI/2));
        const z = phase>0 ? armZ : bodyZ;
        const weight = t*t*(3-2*t);
        return point(mix(radius*Math.sin(a),Math.sign(Math.sin(a))*x,weight),y,
          mix(mix(front,back,.5+.5*Math.cos(a)),z,weight));
      }
      const nose = bump((y - 100) / 10) * Math.max(0,-Math.cos(a));
      const z = mix(front, back, .5 + .5 * Math.cos(a)) - nose * 9 * (1 - bump(Math.sin(a)/.16));
      return point(center + radius * Math.sin(a), y, z);
    });
    if (prev) link(prev,row,torso);
    prev = row;
  }

  const shoulder = prev;
  const arms = [];
  const cuts = [8,48].map(start => {
    const cut = Array.from({length:8}, (_,i) => {
      const a = points[shoulder[start]];
      return i === 0 ? shoulder[start] : point(a.x,254,-15+Math.sign(a.x)*(i-4)*3);
    });
    arms.push(shoulder.slice(start,start+25).concat(cut.slice(1).reverse()));
    return cut;
  });
  prev = [...shoulder.slice(0,8),...cuts[0],...shoulder.slice(32,48),...cuts[1],...shoulder.slice(72)];
  for (let y=256; y<=520; y+=4) {
    let [,radius,back,front] = profile(torso,y);
    if (y < 280) radius = mix(male ? 88 : 94, radius, (y-252)/28);
    if (!male && y >= 330 && y <= 368) radius = section([[330,99],[349,85],[368,79]],y)[0];
    const row = ring(48,a => {
      const x = radius * Math.sin(a);
      const z = mix(front, back, .5 + .5 * Math.cos(a));
      const chest = bump((y-(male ? 277 : 289))/42) * Math.max(0,-Math.cos(a));
      const hips = bump((y-519)/46) * Math.cos(a);
      const waist = male ? 8*bump((y-506)/40) * Math.max(0,-Math.cos(a)) : 0;
      return point(x, y, z - waist + chest * (male ? 5 : 14) * (bump((Math.abs(x)-50)/32)-.6) + hips * (5*bump(x/20)-6*bump((Math.abs(x)-65)/40)));
    });
    link(prev,row,torso);
    prev = row;
  }
  const pelvis = prev;
  const bridge = Array.from({length:7},(_,i) => {
    const t = (i+1)/8;
    return point(0,520+24*Math.sin(Math.PI*t),mix(points[pelvis[24]].z,points[pelvis[0]].z,t));
  });

  for (const [k,side] of [1,-1].entries()) {
    const suffix = side > 0 ? 'R' : 'L';
    const leg = 'leg' + suffix, arm = 'arm' + suffix;
    prev = side > 0 ? pelvis.slice(0,25).concat(bridge) : [pelvis[0],...bridge.slice().reverse(),...pelvis.slice(24)];
    const width = male ? 112 : 134;
    for (let y=524; y<=1000; y+=4) {
      let [center,radius,back,front] = profile('legR',y);
      if (y<624) {
        const blend = clamp((y-562)/62);
        const inside = (male ? 7 : 3) * clamp((y-532)/40);
        center = mix((width+inside)/2,center,blend);
        radius = mix((width-inside)/2,radius,blend);
        if (male) front = mix(76,front,blend);
      }
      if (y > 888) {
        [center,radius,back,front] = section(male ? [
          [888,81,17,-48,2],[923,81,19,-46,6],[945,82,20,-48,36],[963,85,23,-52,68],[977,89,27,-54,95],[989,90,27,-54,94],[996,90,23,-48,85],[1000,90,0,20,20]
        ] : [
          [888,109,19,-52,0],[915,109,24,-55,9],[938,110,29,-59,28],[959,113,31,-61,64],[975,116,32,-62,95],[991,116,32,-61,94],[996,116,30,-60,90],[1000,116,0,15,15]
        ],y);
      }
      const row = ring(32, a => {
        const phase = a - side * Math.PI/4 * clamp((562-y)/42);
        const z = mix(front,back,.5+.5*Math.cos(phase));
        const toe = clamp((y-920)/45);
        const x = center*side + radius * Math.sin(phase) + toe*side*(z-20)*.28;
        return point(x, y, z);
      });
      link(prev,row,y<=536 ? torso : leg);
      prev = row;
    }
    prev = arms[k];
    const wrist = male ? 484 : 512;
    for (let y=256;y<=wrist;y+=4) {
      let [center,radius,back,front] = profile('armR',y);
      if (y<=276) {
        [center,radius,back,front] = section(male ? [
          [252,113,24,-58,24],[276,117,21,-53,24]
        ] : [
          [252,122,27,-62,23],[276,127,26,-60,18]
        ],y);
      }
      const row = ring(32, a => {
        const phase = a - Math.PI/4 * clamp((324-y)/72) + k*Math.PI;
        return point(center*side + radius*Math.sin(phase),y,mix(front,back,.5+.5*Math.cos(phase)));
      });
      row.forEach(id => { points[id].angle += k*Math.PI - Math.PI/4*clamp((324-y)/72); });
      link(prev,row,arm);
      prev = row;
    }
    const palm = male ? 136 : 179;
    const depth = male ? 10 : -3;
    for (let h=4;h<=56;h+=4) {
      const [x,r,b,f] = section([[0,0,14,-22,22],[24,1,13,-21,27],[44,1,11,-18,27],[52,0,9,-14,22],[56,0,0,4,4]],h);
      const row = oval(32,wrist+h,[palm+x,r,depth+b,depth+f],side);
      if (k) row.push(...row.splice(0,16));
      link(prev,row,arm);
      prev = row;
    }
    for (let finger=0;finger<5;finger++) {
      const thumb = finger===4;
      const length = [37,45,49,46,43][finger];
      const start = wrist+(thumb ? 13 : 43);
      let last;
      for (let i=0;i<=12;i++) {
        const t=i/12;
        const x = palm + (thumb ? -5-13*Math.sin(t*1.95) : 2-(14+finger)*t*t + (finger-1.5)*2);
        const z = depth + (thumb ? 12+18*t : -11+finger*9.7+5*t*t);
        const size = (thumb ? 7.7 : 5.7) * (1-.21*t) * Math.sqrt(clamp((1-t)*7));
        const row = oval(12,start+t*length,[x,size*1.15,z-size,z+size],side);
        if (last) link(last,row,arm);
        last = row;
      }
    }
  }

  for (const p of points) {
    p.smoothing = .48*Math.max(bump((p.y-246)/43),bump((p.y-528)/25)*clamp((150-Math.abs(p.x))/32));
  }
  const joints = points.filter(p => p.smoothing >= .01);
  for (let pass=0; pass<30; pass++) {
    const active = pass<2 ? points : joints;
    for (const p of active) {
      const amount = pass<2 ? .38 : p.smoothing;
      let x=0, y=0, z=0;
      for (const i of p.near) {
        x += points[i].x; y += points[i].y; z += points[i].z;
      }
      const n = p.near.size;
      p.nextX=mix(p.x,x/n,amount);
      p.nextY=mix(p.y,y/n,amount);
      p.nextZ=mix(p.z,z/n,amount);
    }
    for (const p of active) {
      p.x=p.nextX; p.y=p.nextY; p.z=p.nextZ;
    }
  }
  const groups = {};
  for (const [i,j,k,name] of faces) {
    const a=points[i], b=points[j], c=points[k];
    const x=b.x-a.x, y=b.y-a.y, z=b.z-a.z;
    const u=c.x-a.x, v=c.y-a.y, w=c.z-a.z;
    const nx=z*v-y*w, ny=x*w-z*u, nz=y*u-x*v;
    for (const p of [a,b,c]) {
      p.normal[0]+=nx; p.normal[1]+=ny; p.normal[2]+=nz;
    }
    (groups[name] ||= []).push(i,j,k);
  }
  const vertices = new Float32Array(points.length*8);
  points.forEach(({x,y,z,normal,angle=0},i) => {
    const length = Math.hypot(...normal) || 1;
    vertices.set([x/1000,.5-y/1000,z/1000,normal[0]/length,-normal[1]/length,normal[2]/length,
      Math.sin(angle),Math.cos(angle)],i*8);
  });
  return {vertices,groups};
}
