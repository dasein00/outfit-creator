"use strict";
// Coordinates in metres, +Y up, +Z in front of the athlete.
const X=[1,0,0], Y=[0,1,0], Z=[0,0,1], O=[0,0,0], tau=2*Math.PI;
const add=(a,b,k=1)=>a.map((v,i)=>v+k*b[i]), sub=(a,b)=>add(a,b,-1);
const mul=(a,k)=>a.map(v=>v*k), length3=a=>Math.hypot(...a);
const unit=a=>mul(a,1/(length3(a)||1)), mix=(a,b,t)=>add(a,sub(b,a),t);
const cross=([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u];
const clamp=x=>Math.min(1,Math.max(0,x));
const {sin,cos,sqrt}=Math;
function matrix(x,y,z,p){return [...x,0,...y,0,...z,0,...p,1]}
function basis(y,hint=X) {
    const v=unit(y), z=unit(cross(Math.abs(v[0])>.985 && hint===X ? Z : hint,v));
    return [cross(v,z),v,z];
}
function bone(a,b,u,v,side=X){
    const from=basis(sub(b,a));
    // Keep the frame continuous even when an elbow aligns with the lateral axis.
    const delta=unit(sub(v,u));
    const guide=side===X && Math.abs(delta[0])>.80
        ? unit(add(X,Z,clamp((Math.abs(delta[0])-.80)*5))) : side;
    const to=basis(delta,guide);
    to[1]=mul(sub(v,u),1/length3(sub(b,a)));
    const columns=X.map((_,i)=>add(add(mul(to[0],from[0][i]),to[1],from[1][i]),to[2],from[2][i]));
    return matrix(...columns,columns.reduce((t,c,i)=>add(t,c,-a[i]),u));
}
function joint(a,b,pole,l,r) {
    const d=sub(b,a), n=unit(d), len=Math.max(.001,length3(d));
    const along=(l*l-r*r+len*len)/(2*len);
    const bend=unit(cross(cross(n,pole),n));
    return add(add(a,n,along),bend,sqrt(Math.max(0,l*l-along*along)));
}
function rig(frame) {
    const {hip,up,right,limbs}=frame;
    const bones=[bone([0,.84,0],[0,1.34,0],hip,add(hip,up,.5),right)];
    for(const s of [-1,1]){
        const {shoulder,elbow,hand,pelvis,knee,ankle,sole}=limbs[s];
        const A=[s*.18,1.34,0],B=[s*.255,1.065,-.028],C=[s*.295,.81,.043];
        const D=[s*.094,.84,0],E=[s*.134,.46,.022],F=[s*.158,.08,-.044];
        bones.push(bone(A,B,shoulder,elbow),bone(B,C,elbow,hand),
            bone(D,E,pelvis,knee),bone(E,F,knee,ankle),
            bone(F,add(F,Y),ankle,add(ankle,sole),right));
    }
    return bones.flat();
}

// Bind DASEIN's existing measurement mesh once. Each seam blends between adjacent bones.
async function athlete(gl) {
    const buffer=await (await fetch('../measure3d/male.glb')).arrayBuffer();
    const metaSize=new DataView(buffer).getUint32(12,true);
    const model=JSON.parse(new TextDecoder().decode(new Uint8Array(buffer,20,metaSize)));
    function data(id) {
        const a=model.accessors[id], b=model.bufferViews[a.bufferView];
        const Type={5126:Float32Array,5123:Uint16Array,5125:Uint32Array,5121:Uint8Array}[a.componentType];
        return new Type(buffer,28+metaSize+(b.byteOffset||0)+(a.byteOffset||0),a.count*(a.type==='VEC3'?3:1));
    }
    const vertices=[], indices=[];
    for(const mesh of model.meshes) {
        const name=mesh.name;
        if(!/^(Arm|Leg|Torso|Head|Ear|Foot|Toe)/.test(name)) continue;
        const base=name.endsWith('L')?1:6;
        for(const p of mesh.primitives){
            const pos=data(p.attributes.POSITION),normal=data(p.attributes.NORMAL),offset=vertices.length/10;
            for(let i=0;i<pos.length;i+=3){
                const x=pos[i],y=pos[i+1],z=pos[i+2];
                let a=0,b=0,w=0,region=0;
                if(name==='Torso'){
                    if(y<.96) region=9;
                    else if(z>.065 && y>1.17 && y<1.38 && Math.abs(x)<.17) region=1;
                    else if(z<-.035 && y>1.1) region=2;
                    else if(y<1.17 && z>.045) region=6;
                } else if(name.startsWith('Arm')){
                    a=base;b=a+1;w=clamp((1.12-y)/.11);
                    region=y>1.23?3:y>1.08?(z>-.015?4:5):0;
                    if(y>1.27){a=0;b=base;w=clamp((Math.abs(x)-.135)/.065)}
                } else if(name.startsWith('Leg')){
                    a=base+2;b=a+1;w=clamp((.515-y)/.11);
                    region=y>.48?(z>0?7:8):y>.17?10:11;
                    if(y>.74){a=0;b=base+2;w=clamp((.855-y)/.115);region=9}
                } else if(/^(Foot|Toe)/.test(name)){a=b=base+4;region=11}
                vertices.push(x,y,z,normal[i],normal[i+1],normal[i+2],a,b,w,region);
            }
            for(const i of data(p.indices)) indices.push(offset+i);
        }
    }
    return geometry(gl,vertices,indices);
}

function geometry(gl,vertices,indices){
    const vao=gl.createVertexArray(); gl.bindVertexArray(vao);
    gl.bindBuffer(gl.ARRAY_BUFFER,gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(vertices),gl.STATIC_DRAW);
    for(const [loc,size,start] of [[0,3,0],[1,3,3],[2,4,6]]){
        gl.enableVertexAttribArray(loc);
        gl.vertexAttribPointer(loc,size,gl.FLOAT,false,40,start*4);
    }
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,gl.createBuffer());
    gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,new Uint32Array(indices),gl.STATIC_DRAW);
    return ()=>{gl.bindVertexArray(vao);gl.drawElements(gl.TRIANGLES,indices.length,gl.UNSIGNED_INT,0)};
}
function shape(gl,type){
    const v=[],idx=[], sides=24;
    function vertex(p,n){v.push(...p,...n,0,0,0,0)}
    if(type==='box'){
        for(const n of [X,Y,Z])for(const sign of [-1,1]){
            const [u,f,w]=basis(mul(n,sign)),k=v.length/10;
            for(const i of [-1,1])for(const j of [-1,1])vertex(add(add(f,u,i),w,j),f);
            idx.push(k,k+1,k+2,k+2,k+1,k+3);
        }
    } else {
        const profile=type==='ball'?Array.from({length:15},(_,i)=>{
            const a=(i/14-.5)*Math.PI;return [cos(a),sin(a),cos(a),sin(a)]
        }):[[0,-1,0,-1],[.89,-1,0,-1],[1,-.9,1,-.35],[1,.9,1,.35],[.89,1,0,1],[0,1,0,1]];
        profile.forEach(([r,y,n,h],j)=>{
            for(let i=0;i<=sides;i++){
                const k=v.length/10,a=tau*i/sides;
                vertex([r*cos(a),y,r*sin(a)],[n*cos(a),h,n*sin(a)]);
                if(i && j)idx.push(k,k-1,k-sides-1,k-1,k-sides-2,k-sides-1);
            }
        });
    }
    return geometry(gl,v,idx);
}
async function renderer(canvas) {
    const gl=canvas.getContext('webgl2',{alpha:true,antialias:true});
    if(!gl)throw Error('WebGL 2');
    const program=gl.createProgram();
    function attach(type,src){
        const shader=gl.createShader(type);gl.shaderSource(shader,'#version 300 es\n'+src);gl.compileShader(shader);
        if(!gl.getShaderParameter(shader,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(shader));
        gl.attachShader(program,shader);
    }
    attach(gl.VERTEX_SHADER,`
        layout(location=0) in vec3 p;
        layout(location=1) in vec3 normal;
        layout(location=2) in vec4 skin;
        uniform mat4 bones[11],model,camera;
        uniform bool human;
        uniform vec3 paint;
        uniform int target;
        out vec3 tint,N;
        void main(){
            mat4 m=model;
            tint=paint;
            if(human){
                m=bones[int(skin.x)]*(1.-skin.z)+bones[int(skin.y)]*skin.z;
                int region=int(skin.w);
                tint=region==9 || region==11 ? vec3(.24,.26,.31) : vec3(.74,.76,.80);
                if(region==target || (target==12 && (region==7 || region==8)))
                    tint=vec3(1.,.63,.18);
            }
            N=normalize(human ? mat3(m)*normal : transpose(inverse(mat3(m)))*normal);
            gl_Position=camera*m*vec4(p,1.);
        }`);
    attach(gl.FRAGMENT_SHADER,`
        precision highp float;
        in vec3 tint,N;
        uniform vec3 eye;
        out vec4 color;
        void main(){
            vec3 n=normalize(N);
            vec3 light=normalize(vec3(-.6,.95,.48)+eye*.32);
            float rim=pow(1.-abs(dot(n,eye)),3.);
            float lit=.39+.56*max(dot(light,n),0.)+.13*max(n.y,0.);
            float spec=pow(max(0.,dot(n,normalize(light+eye))),28.);
            color=vec4(tint*lit+vec3(.18,.22,.28)*rim+.16*spec,1.);
        }`);
    gl.linkProgram(program);
    if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program));
    gl.useProgram(program);gl.enable(gl.DEPTH_TEST);
    const loc=Object.fromEntries(['bones[0]','model','camera','human','target','paint','eye'].map(k=>[k,gl.getUniformLocation(program,k)]));
    const shapes={box:shape(gl,'box'),ball:shape(gl,'ball'),rod:shape(gl,'rod')},body=await athlete(gl);
    return (frame,yaw,tilt,zoom)=>{
        const aspect=canvas.width/canvas.height;
        const eye=[sin(yaw)*cos(tilt),sin(tilt),cos(yaw)*cos(tilt)],x=[cos(yaw),0,-sin(yaw)],y=cross(eye,x);
        const scale=zoom*2/frame.height*Math.min(1,aspect/1.12);
        const col=i=>[x[i]*scale/aspect,y[i]*scale,-eye[i]*.19];
        const columns=[col(0),col(1),col(2)];
        const t=columns.reduce((a,c,i)=>add(a,c,-frame.center[i]),O);
        gl.viewport(0,0,canvas.width,canvas.height);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
        gl.uniform3fv(loc.eye,eye);
        gl.uniformMatrix4fv(loc.camera,false,matrix(...columns,t));
        gl.uniformMatrix4fv(loc['bones[0]'],false,rig(frame));
        gl.uniform1i(loc.target,frame.target);gl.uniform1i(loc.human,1);body();
        gl.uniform1i(loc.human,0);
        for(const [type,transform,color] of frame.props){
            gl.uniformMatrix4fv(loc.model,false,transform);gl.uniform3fv(loc.paint,color);shapes[type]();
        }
    }
}
