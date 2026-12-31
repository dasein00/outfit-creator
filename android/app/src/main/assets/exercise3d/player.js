"use strict";
(async function(){
    const canvas=document.querySelector('canvas'),buttons=document.querySelectorAll('nav button');
    const seek=document.querySelector('#seek'),play=document.querySelector('#play');
    const speed=document.querySelector('#speed'),zoom=document.querySelector('#zoom');
    const query=new URLSearchParams(location.search),id=query.get('move');
    const reduced=query.has('still')||matchMedia('(prefers-reduced-motion: reduce)').matches;
    const duration=['run','jog','jump_rope'].includes(id)?850:['walk','bike','stepper','mountain','bicycle'].includes(id)?1600:3600;
    let running=!reduced,view=reduced?-1:0,phase=.06,yaw=.78,tilt=.20,scale=1,rate=1;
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
        const dt=Math.min(60,now-last);last=now;
        if(!active||!inFrame||document.hidden)return;
        if(running&&!scrubbing){
            phase=(phase+dt*rate/duration)%1;
            if(!view&&!drag)yaw+=dt*.00049;
            seek.value=Math.round(phase*1000);
        }
        draw(pose(id,phase),yaw,tilt,scale);
        if(running&&!scrubbing)wake();
    }
    buttons.forEach((b,i)=>b.onclick=()=>{
        view=i;yaw=[.78,0,Math.PI/2,Math.PI,0][i];tilt=i===4?Math.PI/2:.16;sync();
    });
    play.onclick=()=>{running=!running;sync()};
    speed.onclick=()=>{rate=rate===1?.5:rate===.5?.75:rate===.75?1.5:1;speed.textContent=rate+'×'};
    zoom.onclick=()=>{
        scale=scale===1?1.32:1;
        zoom.textContent=scale===1?'＋':'−';
        zoom.setAttribute('aria-label',scale===1?'Увеличить':'Уменьшить');wake();
    };
    seek.onpointerdown=()=>{scrubbing=true};
    seek.onpointerup=seek.onpointercancel=seek.onchange=()=>{scrubbing=false;wake()};
    seek.oninput=()=>{phase=Number(seek.value)/1000;wake()};
    canvas.onpointerdown=e=>{drag={x:e.clientX,yaw};canvas.setPointerCapture(e.pointerId)};
    canvas.onpointermove=e=>{
        if(!drag)return;
        const dx=e.clientX-drag.x;
        if(Math.abs(dx)>3||view===-1){
            view=-1;yaw=drag.yaw-dx*5/canvas.clientWidth;sync();
        }
    };
    canvas.onpointerup=canvas.onpointercancel=()=>{drag=null};
    function size(){
        const d=Math.min(2,devicePixelRatio);
        canvas.width=Math.max(1,Math.round(canvas.clientWidth*d));
        canvas.height=Math.max(1,Math.round(canvas.clientHeight*d));wake();
    }
    window.setActive=value=>{active=value;wake()};
    new ResizeObserver(size).observe(canvas);
    new IntersectionObserver(([entry])=>{inFrame=entry.isIntersecting;wake()}).observe(canvas);
    document.addEventListener('visibilitychange',wake);
    canvas.addEventListener('webglcontextlost',()=>{document.title='unavailable';running=false});
    draw=await renderer(canvas);size();sync();document.title='ready';
})().catch(err=>{document.title='unavailable';console.error(err)});
