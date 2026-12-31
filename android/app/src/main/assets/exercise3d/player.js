"use strict";
(async function(){
    const canvas=document.querySelector('canvas'),buttons=document.querySelectorAll('nav button');
    const seek=document.querySelector('#seek'),play=document.querySelector('#play');
    const speed=document.querySelector('#speed'),zoom=document.querySelector('#zoom');
    const query=new URLSearchParams(location.search),id=query.get('move');
    const reduced=query.has('still')||matchMedia('(prefers-reduced-motion: reduce)').matches;
    const duration=['run','jog','jump_rope'].includes(id)?850:['walk','bike','stepper','mountain','bicycle','jack'].includes(id)?1600:['bug','bug_db','burpee'].includes(id)?5500:3600;
    let running=!reduced,view=reduced?-1:0,phase=.06,yaw=.78,tilt=.20,scale=1,rate=1;
    document.body.classList.toggle('still',reduced);
    let turn=null;
    let last=0,request=0,drag=null,scrubbing=false,inFrame=true,active=true,draw;
    function wake(){
        if(active && draw && inFrame && !document.hidden && !request)request=requestAnimationFrame(tick);
    }
    function sync(){
        play.textContent=running?'Ⅱ':'▶';
        play.setAttribute('aria-label',running?'Пауза':'Воспроизвести');
        buttons.forEach((b,i)=>b.setAttribute('aria-pressed',String(i===view)));
        wake();
    }
    function tick(now){
        request=0;
        const dt=last?Math.min(60,now-last):0;last=now;
        if(!active||!inFrame||document.hidden)return;
        if(running&&!scrubbing){
            phase=(phase+dt*rate/duration)%1;
            if(!view&&!drag&&!turn&&!reduced)yaw=(yaw+dt*.00049)%(Math.PI*2);
            seek.value=Math.round(phase*1000);
        }
        if(turn){
            const f=Math.min(1,Math.max(0,(now-turn.start)/300)), k=1-(1-f)**3;
            yaw=turn.a+k*turn.da;tilt=turn.b+k*turn.db;
            if(f===1)turn=null;
        }
        draw(pose(id,phase),yaw,tilt,scale);
        if((running&&!scrubbing)||turn)wake();
    }
    buttons.forEach((b,i)=>b.onclick=()=>{
        view=i;
        const dest=[.78,0,Math.PI/2,Math.PI,0][i], pitch=[.20,0,0,0,Math.PI/2][i];
        if(reduced){yaw=dest;tilt=pitch}
        else turn={a:yaw,b:tilt,da:Math.atan2(sin(dest-yaw),cos(dest-yaw)),db:pitch-tilt,start:performance.now()};
        sync();
    });
    play.onclick=()=>{running=!running;sync()};
    const rates=document.querySelector('#rates');
    function toggleRates(open){
        rates.classList.toggle('open',open);
        rates.toggleAttribute('inert',!open);
        speed.setAttribute('aria-expanded',String(open));
        for(const b of rates.children){
            b.tabIndex=open?0:-1;
            b.setAttribute('aria-pressed',String(parseFloat(b.textContent)===rate));
        }
    }
    Array.from(rates.children).forEach((b,i)=>{
        const a=i*Math.PI/4;
        b.style.setProperty('--wait',i*36+'ms');
        b.style.setProperty('--x',(-104-98*Math.cos(a))+'px');
        b.style.setProperty('--y',(-104-76*Math.sin(a))+'px');
        b.onclick=()=>{rate=parseFloat(b.textContent);speed.textContent=b.textContent;toggleRates(false)};
    });
    speed.onclick=()=>toggleRates(!rates.classList.contains('open'));
    document.addEventListener('pointerdown',e=>{
        if(!rates.contains(e.target)&&e.target!==speed)toggleRates(false);
    });
    toggleRates(false);
    zoom.onclick=()=>{
        scale=scale===1?1.32:1;
        zoom.textContent=scale===1?'＋':'−';
        zoom.setAttribute('aria-label',scale===1?'Увеличить':'Уменьшить');wake();
    };
    seek.onpointerdown=()=>{scrubbing=true};
    seek.onpointerup=seek.onlostpointercapture=seek.onpointercancel=seek.onchange=()=>{scrubbing=false;wake()};
    seek.oninput=()=>{phase=Number(seek.value)/1000;wake()};
    canvas.onpointerdown=e=>{turn=null;drag={x:e.clientX,y:e.clientY,yaw,tilt};canvas.setPointerCapture(e.pointerId)};
    canvas.onpointermove=e=>{
        if(!drag)return;
        const dx=e.clientX-drag.x,dy=e.clientY-drag.y;
        if(Math.hypot(dx,dy)>3||view===-1){
            tilt=Math.min(Math.PI/2,Math.max(-.65,drag.tilt+dy*3/canvas.clientHeight));
            view=-1;yaw=drag.yaw-dx*5/canvas.clientWidth;sync();
        }
    };
    canvas.onpointerup=canvas.onlostpointercapture=canvas.onpointercancel=()=>{drag=null};
    function size(){
        const d=Math.min(2,devicePixelRatio);
        canvas.width=Math.max(1,Math.round(canvas.clientWidth*d));
        canvas.height=Math.max(1,Math.round(canvas.clientHeight*d));wake();
    }
    window.setActive=value=>{active=value;last=0;wake()};
    new ResizeObserver(size).observe(canvas);
    new IntersectionObserver(([entry])=>{inFrame=entry.isIntersecting;wake()}).observe(canvas);
    document.addEventListener('visibilitychange',wake);
    canvas.addEventListener('webglcontextlost',()=>{document.title='unavailable';running=false});
    draw=await renderer(canvas);
    size();seek.value=Math.round(phase*1000);
    draw(pose(id,phase),yaw,tilt,scale);
    sync();document.title='ready';
})().catch(err=>{document.title='unavailable';console.error(err)});
