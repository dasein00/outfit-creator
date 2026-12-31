"use strict";
// A cycle is expressed in normalized time. Each wrist/ankle is an IK target.
// The same target drives both the hand and its load to keep the grip fixed.
function pose(id,phase){
    const t=tau*phase, a=.5-.5*cos(t), c=cos(t);
    const is=(...ids)=>ids.includes(id);
    const steel=[.43,.46,.51],rubber=[.18,.19,.23],pad=[.29,.31,.36],gold=[.87,.56,.21];
    const props=[],limbs={};
    const ball=(p,r,color)=>props.push(['ball',matrix(mul(X,r),mul(Y,r),mul(Z,r),p),color]);
    function beam(p,q,r,color=steel,type='rod',depth=r,hint=X) {
        const d=sub(q,p), [x,,z]=basis(d,hint);
        if(length3(d)>.001)props.push([type,matrix(mul(x,r),mul(d,.5),mul(z,depth),mix(p,q,.5)),color]);
    }
    const box=(p,q,r,h,color=pad)=>beam(p,q,r,color,'box',h);
    function load(p,axis,long=false){
        const span=long?.90:.16;
        beam(add(p,axis,-span),add(p,axis,span),long?.016:.014);
        for(const s of [-1,1]){
            const end=add(p,axis,s*span);
            beam(add(end,axis,-s*(long?.19:.09)),add(end,axis,-s*.014),long?.185:.092,rubber);
            beam(add(end,axis,-s*.025),end,long?.065:.038,steel);
        }
    }
    function stool(y,z,size=.19) {
        box([0,y-.04,z-size],[0,y-.04,z+size],.17,.04);
        beam([0,.03,z],[0,y-.06,z],.032);
        beam([-.24,.03,z],[.24,.03,z],.029);
    }
    let hip=[0,.84,0],up=Y,right=X,center=[0,.88,0],height=2.06,target=7;
    let gear='',seated=false,arm='rest',leg='stand';
    const incline=is('incline_db','incline_bb','fly_up')?.52:is('steep_bb','steep_db')?1.03:is('decline_db','decline_bb','fly_down')?-.26:0;
    const floor=is('floor','floor_bb'),press=is('bench','db_bench','incline_db','incline_bb','steep_bb','steep_db',
        'floor','floor_bb','decline_db','decline_bb','fly','fly_up','fly_down','close','wide','neutral','one_press','skull','skull_bb','pullover','pullover_bb');
    const crawl=is('pushups','knee_push','plank','mountain','high_plank','wide_push','diamond','incline_push');
    const bug=is('bug','bug_db'),thruster=is('thruster_db','thruster_bb');
    const core=bug||is('crunch','situp','leg_raise','glute_bridge','hip_thrust','bridge_bar','single_bridge','single_thrust','bicycle');
    const squat=thruster||is('jump_squat','squat_bb','bw_squat','goblet','squat_db','front','front_db','sumo_db','box_squat','wall_sit');
    const lunge=is('lunges','lunge','lunge_bb','bulgarian','bulgarian_db','bulgarian_bb','goblet_lunge','goblet_bulgarian');
    const hinge=is('hinge_drill','rdl','deadlift','rdl_db','dead_db','bw_hinge','kb_swing','goodmorning','sumo');
    const cycling=is('bike','stepper','walk','run','jog');
    const wheel=is('wheel','wheel_hold');
    const side=is('side_plank','side_raise');
    let bend=0;
    if(press){
        arm='bench';leg='sit';target=is('skull','skull_bb')?5:is('pullover','pullover_bb')?2:1;
        gear=is('bench','incline_bb','steep_bb','floor_bb','decline_bb','close','wide','skull_bb','pullover_bb')?'bar':'db';
        up=[0,sin(incline),-cos(incline)];
        hip=[0,floor?.14:.51,.20];
        center=[0,hip[1]+.14+sin(incline)*.29,0];height=2.03;
        if(!floor){
            const back=add(hip,[0,-cos(incline),-sin(incline)],.137);
            box(back,add(back,up,.96),.148,.043);
            stool(.41,.34,.15);
            const support=add(back,up,.66);
            beam(support,[0,.03,-.39],.035);
            beam([-.28,.03,-.39],[.28,.03,-.39],.03);
            beam([0,.04,-.39],[0,.04,.34],.024);
        }
    } else if(squat||lunge){
        const f=is('wall_sit')?1:thruster?clamp((a-.34)/.66):is('jump_squat')?clamp((a-.22)/.78):a;
        hip=[0,.84-f*(lunge?.31:.37),-f*(lunge?.05:.28)];
        bend=(lunge?.18:.48)*f;
        gear=is('squat_bb','front','lunge_bb','bulgarian_bb')?'bar':is('goblet','goblet_lunge','goblet_bulgarian')?'goblet':is('squat_db','sumo_db','front_db','lunges','bulgarian_db')?'db':'';
        arm=is('front','front_db')?'rack':gear==='bar'?'rackBack':gear==='goblet'?'cup':gear?'rest':'reach';
        leg=lunge?'split':'stand';
        if(thruster){
            gear=is('thruster_bb')?'bar':'db';arm='overhead';
            center=[0,1.05,0];height=2.43;
        }
        if(is('jump_squat'))hip[1]+=.15*Math.max(0,1-a/.22);
        if(is('jump_squat')){height=2.21;center=[0,.97,0]}
        if(id.includes('bulgarian'))stool(.37,-.55);
        if(is('box_squat'))stool(.38,-.3);
        if(is('wall_sit'))box([0,0,-.4],[0,1.53,-.4],.48,.025);
    } else if(hinge || is('bb_row','db_row','row_pair','rear_fly','kick_db')){
        const f=hinge?(is('kb_swing')?1-a:a):1;
        const deep=is('deadlift','dead_db','sumo');
        hip=[0,.84-f*(deep?.31:.16),-.27*f];bend=f*(deep?.95:1.04);
        target=hinge?8:2;arm=hinge?'dead':'row';
        gear=is('bw_hinge','hinge_drill')?'':is('kb_swing')?'kettle':is('rdl','sumo','deadlift','bb_row','goodmorning')?'bar':'db';
        if(is('goodmorning'))arm='rackBack';
        if(is('db_row'))stool(.51,.48);
        if(is('kick_db'))target=5;
    } else if(crawl || wheel || is('burpee')){
        const level=is('plank','mountain','high_plank')?0:a;
        let h=is('plank')?.30:is('incline_push')?.86-.28*a:.59-.385*level;
        if(wheel) h=is('wheel_hold')?.53:.64-.39*a;
        up=[0,h*.57,sqrt(1-(h*.57)**2)];
        hip=[0,h-up[1]*.5,0];arm='support';leg='back';center=[0,.39,0];
        target=is('plank','mountain','high_plank')||wheel?6:1;
        if(is('incline_push'))stool(.37,.52);
        if(is('burpee')){
            const f=clamp((a-.08)*2.8),jump=clamp((.08-a)*12.5);
            up=unit(mix(Y,[0,.1,.995],f));
            hip=[0,.84+.13*jump-.32*f-.28*clamp((a-.43)*1.76)-.22*sin(f*Math.PI),0];height=2.58;center=[0,1.10,0];
            arm=leg='burpee';target=12;
        }
    } else if(side){
        const raised=is('side_plank');
        hip=[0,raised?.23:.125,0];up=[.98,.20,0];right=[.20,-.98,0];
        leg='side';arm='side';height=2.04;center=[0,.39,0];target=raised?6:9;
    } else if(core){
        const thrust=is('hip_thrust','single_thrust'),bridge=thrust||is('glute_bridge','bridge_bar','single_bridge');
        const tilt=bridge?-.51*a+(thrust?.52:0):is('crunch','situp')?a*(is('situp')?1.23:.44):is('bicycle')?.33:0;
        hip=[0,.14+(bridge?a*(thrust?.27:.24):0),0];up=[0,sin(tilt),-cos(tilt)];
        arm=bridge?'bridge':'core';leg='core';target=bridge?9:6;center=[0,.43,0];height=2.07;
        if(thrust)stool(.31,-.53,.14);
        if(is('hip_thrust','bridge_bar'))gear='bar';
    } else if(is('pullups','chin','wide_pull','hang','hang_raise','hang_knee','dips','inverted_row')){
        const dip=is('dips'),inverted=is('inverted_row'),hang=id.startsWith('hang');
        target=dip?5:hang&&id!=='hang'?6:2;arm='pull';leg='hang';
        hip=[0,dip?.99-.30*a:inverted?.37+.20*a:.84+(hang?0:.43*a),0];
        center=[0,1,0];height=2.39;
        if(inverted){up=unit([0,.33+.38*a,-1]);center=[0,.58,0];height=2.06}
        if(!dip){
            const y=inverted?1.08:1.93,z=inverted?-.44:.10;
            beam([-.63,y,z],[.63,y,z],.022);
            for(const s of [-1,1])beam([s*.62,y,z],[s*.62,0,z],.018,pad);
        } else for(const s of [-1,1]){
            beam([s*.30,.99,-.35],[s*.30,.99,.35],.023);
            beam([s*.30,.99,-.3],[s*.30,0,-.3],.025);
        }
    } else if(is('jack','circles')){
        arm='free';target=is('jack')?12:3;center=[0,1.01,0];height=2.26;
        if(is('jack'))hip[1]+=.085*sin(a*Math.PI)-.043*a;
    } else if(cycling){
        leg=arm='cardio';target=7;
        if(is('bike')){
            hip=[0,.89,-.20];bend=.52;
            stool(.79,-.2,.09);ball([0,.27,.25],.23,rubber);
            beam([0,.2,.26],[0,1.09,.53],.035);
            beam([-.28,1.09,.53],[.28,1.09,.53],.025);
            beam([0,.05,-.21],[0,.2,.26],.032);
        } else {
            const run=is('run','jog');
            hip=[0,(is('stepper')?.99:is('jog')?.80:.91)+(run?.05:.025)*cos(2*t),0];
            bend=run?.18:.07;
            if(is('walk','run')){
                box([0,.06,-.88],[0,.06,.86],.32,.055,rubber);
                for(const s of [-1,1])beam([s*.30,.08,.51],[s*.30,1.13,.77],.024);
                box([0,1.14,.66],[0,1.19,.8],.31,.04);
            }
        }
    } else if(is('kickback','superman')){
        arm=leg='prone';target=is('kickback')?9:2;
        hip=[0,is('kickback')?.45:.15,0];up=unit([0,is('kickback')?.13:a*.24,1]);center=[0,.34,.25];height=2.5;
    } else if(is('stepup','stepup_db')){
        hip=[0,.81+.32*a,.21*a];leg='step';arm='rest';gear=is('stepup_db')?'db':'';
        stool(.32,.33);height=2.39;center=[0,1.03,0];
    } else {
        seated=is('db_press','seat_bb','seat_raise','seat_curl','french','chair_dips','lat_pulldown','leg_press','seat_shrug');
        if(seated){hip=[0,.51,0];leg='sit';stool(.41,is('chair_dips')?-.27:0);center=[0,.77,0]}
        if(is('chair_dips'))hip[1]-=.25*a;
        const overhead=is('ohp','db_press','seat_bb','stand_db','single_ohp','alt_ohp');
        arm=overhead?'overhead':'isolation';
        gear=is('face_pull','lat_pulldown','triceps','chair_dips','leg_press','jump_rope','calf','single_calf')?'':
            is('ohp','seat_bb','bb_curl','bb_raise','bb_shrug','upright_bb')?'bar':'db';
        if(overhead||is('lat_pulldown','french')) {height=2.44;center=[0,seated?.87:1.08,0]}
        target=overhead||is('lateral','seat_raise','raise','bb_raise','upright_bb','upright')?3:
            is('triceps','french','chair_dips')?5:is('lat_pulldown','face_pull','shrug','seat_shrug','bb_shrug')?2:
            is('calf','single_calf','jump_rope')?10:is('leg_press')?7:4;
        if(target===10)hip[1]+=a*.10;
        if(is('leg_press')){bend=-.52;leg='machine'}
    }
    if(bend)up=[0,cos(bend),sin(bend)];
    const front=cross(right,up);
    for(const s of [-1,1]){
        const shoulder=add(add(hip,up,.50),right,s*.18),pelvis=add(hip,right,s*.094);
        let ankle=[s*(is('sumo','sumo_db')?.33:.157),.08,-.035],sole=Y,kneePole=add(front,right,s*.14);
        const swing=sin(t)*s,cycle=cos(t)*s;
        if(is('jack'))ankle=[s*(.14+.24*a),.08+.085*sin(a*Math.PI),-.035];
        if(is('jump_squat'))ankle[1]+=.15*Math.max(0,1-a/.22);
        if(leg==='sit')ankle=[s*.22,.08,hip[2]+(floor?.53:.45)];
        if(leg==='split')ankle=[s*.16,s>0?.08:id.includes('bulgarian')?.44:.14,s>0?.30:-.51];
        if(leg==='burpee'){
            const extension=clamp((a-.32)*5.8),jump=clamp((.08-a)*12.5);
            ankle=[s*.15,.08+.13*jump+.07*extension,-.035-.64*extension];
            sole=unit(mix(Y,Z,.78*extension));
            kneePole=[s*.08,-extension,1-extension];
        }
        if(leg==='back'){
            const kneel=wheel||is('knee_push'),drive=is('mountain')?.5+.5*cycle:0;
            ankle=[s*.145,kneel?.15:.145+.14*drive,kneel?-.61:-sqrt(Math.max(.12,.59-(hip[1]-.12)**2))+.56*drive];
            sole=[0,.36,.932];kneePole=[s*.08,-1,.18];
        }
        if(leg==='side'){ankle=[-.66,.14+(is('side_raise')&&s<0?.46*a:0),s*.11];sole=up;kneePole=Z}
        if(leg==='core'){
            ankle=[s*.15,.08,.54];
            if(is('leg_raise')||s<0&&is('single_bridge','single_thrust')) {
                const f=is('leg_raise')?a*1.38+.10:.3;
                ankle=add(pelvis,[0,sin(f),cos(f)],.76);sole=[0,-cos(f),sin(f)];
            }
            if(is('bicycle'))ankle=[s*.13,.39+.16*cycle,.42+.26*swing];
        }
        if(leg==='hang'){
            ankle=add(pelvis,[s*.04,-.735,-.13]);
            if(is('hang_raise','hang_knee'))ankle=add(pelvis,[0,-cos(a*1.54),sin(a*1.54)],.76-(is('hang_knee')?.4*a:0));
            if(is('inverted_row'))ankle=[s*.13,.08,.6];
        }
        if(leg==='step')ankle=s>0?[.14,.40,.34]:[-.14,.08+.35*a,-.09+.36*a];
        if(leg==='cardio'){
            if(is('bike')){
                ankle=[s*.15,.396+.165*cycle,.085+.165*swing];
                beam([0,.29,.15],add(ankle,[0,-.08,.06]),.015);
            } else if(is('stepper')){
                ankle=[s*.14,.25+.088*cycle,0];
                box(add(ankle,[0,-.102,-.1]),add(ankle,[0,-.102,.22]),.095,.025);
            } else {
                const run=!is('walk');const base=is('jog')?.08:.195;
                ankle=[s*.106,base+(run?.40:.102)*Math.max(0,cycle),swing*(run?.40:.30)-.07];
            }
        }
        if(leg==='prone'){
            ankle=[s*.134,.11+(is('superman')?.2*a:s>0?.49*a:0),-.68];sole=Z;
        }
        if(leg==='machine'){
            ankle=[s*.14,.76+.21*a,.34+.26*a];sole=up;
            if(s===1)box([0,ankle[1]-.14,ankle[2]+.16],[0,ankle[1]+.19,ankle[2]+.16],.28,.03);
        }
        if(is('calf','single_calf','jump_rope'))ankle[1]+=is('single_calf')&&s<0?.23:a*.10;
        if(is('calf','single_calf'))sole=[0,cos(.60*a),sin(.60*a)];
        if(is('wall_sit'))ankle[2]=.12;
        let knee=joint(pelvis,ankle,kneePole,.385,.39);
        if((wheel||is('knee_push'))&&leg==='back')knee=[s*.14,.064,-.29];
        if(is('superman'))knee=[s*.13,.097+.07*a,-.38];
        if(bug){
            const ext=1.43*Math.max(0,swing);
            knee=add(pelvis,[0,cos(ext),sin(ext)],.38);
            ankle=add(knee,[0,-.038*sin(ext),.38]);sole=[0,0,-1];
        }
        if(is('burpee'))knee[1]=Math.max(knee[1],.068);
        if(is('kickback'))knee=s>0?[.14,.064+.39*a,-.36*a]:[-.14,.064,0];
        let hand=add(shoulder,[s*.115,-.564,.058]),pole=[s*.24,-.35,-1],axis=X,hold=gear;
        const shoulderX=shoulder[0];
        if(arm==='bench'){
            const width=is('wide')?.48:is('close')?.18:gear==='bar'?.34:.32-.18*a;
            hand=add(shoulder,[s*width-shoulderX,.196+.37*a,.065]);
            pole=[s,-.45,.78];
            if(is('fly','fly_up','fly_down'))hand=add(shoulder,[s*.54*cos(1.63*a),.095+.465*sin(1.57*a),.04]);
            if(is('skull','skull_bb')){hand=add(shoulder,[s*.026,.295+.275*a,-.28*cos(1.5*a)]);pole=Z}
            if(is('pullover','pullover_bb')){
                hand=add(shoulder,[-s*.07,.54*sin(1.45*a+.12),-.54*cos(1.45*a+.12)]);pole=[s,-1,.2];
                if(is('pullover')){hold='';if(s===1)load(add(hand,X,-.11),Y)}
            }
            if(is('neutral')||id.startsWith('fly'))axis=Z;
            if(is('one_press')&&s<0){hand=add(hip,[-.27,0,0]);hold=''}
        }
        if(arm==='rackBack'||arm==='rack'){
            const rack=arm==='rack';hand=add(add(shoulder,X,s*(rack?.08:.19)),front,rack?.104:-.09);
            hand=add(hand,up,.05);pole=rack?[s*.1,-.4,1]:[s,-1,-.38];
        }
        if(arm==='cup'){
            hand=add(add(hip,up,.393),front,.238);hand[0]=s*.065;
            if(s===1)load([0,hand[1],hand[2]],Y);
        }
        if(arm==='reach')hand=add(shoulder,[s*.045,-.265,.48]);
        if(arm==='rest'&&gear==='db')axis=Z;
        if(arm==='row'||arm==='dead'){
            const row=arm==='row';
            hand=add(shoulder,[s*.103,-.55+(row?.35*a:0),row?-.26*a:.09]);
            pole=[s*.25,0,-1];if(gear==='db')axis=Z;
            if(is('db_row')&&s<0){hand=[-.16,.55,.49];hold=''}
            if(is('rear_fly'))hand=add(shoulder,[s*.55*sin(a*1.51),-.55*cos(a*1.51),-.05]);
            if(is('kick_db'))hand=add(shoulder,[s*.066,.1-.28*cos(a*1.5),-.27-.285*sin(a*1.5)]);
            if(is('kb_swing')){
                hand=add(shoulder,[-s*.127,-.54*cos(a*1.54-.37),.54*sin(a*1.54-.37)]);
                if(s===1){const p=add(hand,X,-.053);ball(add(p,Y,-.107),.092,rubber);beam(add(p,X,-.085),add(p,X,.085),.02)}
            }
        }
        if(arm==='burpee'){
            const f=clamp((a-.08)*2.8);
            const reach=2.97*clamp(1-a/.255);
            hand=add(shoulder,[s*.113,-.55*cos(reach),.55*sin(reach)]);
            hand=mix(hand,[s*.25,.05,.5],f*f*f);
            hand[1]=Math.max(.05,hand[1]);
            if(length3(sub(shoulder,hand))>.59)hand=add(shoulder,unit(sub(hand,shoulder)),.59);
            pole=[s*.52,-.22,-1];
        }
        if(arm==='support'){
            hand=[s*(is('diamond')?.065:is('wide_push')?.41:.26),is('incline_push')?.42:.047,.50];pole=[s*.55,.08,-1];
            if(is('plank'))hand=[s*.21,.049,.757];
            if(wheel){hand=[s*.14,.128,.51+(is('wheel_hold')?0:.42*a)];if(s>0){beam([-.21,.128,hand[2]],[.21,.128,hand[2]],.018);beam([-.044,.128,hand[2]],[.044,.128,hand[2]],.128,rubber)}}
        }
        if(arm==='side'){hand=s>0?[.82,.094,.36]:add(hip,[0,.235,.05]);pole=[-.2,1,-.2]}
        if(arm==='core'||arm==='bridge'){
            hand=arm==='bridge'?[s*.22,gear?hip[1]+.13:.072,.04]:add(add(shoulder,right,-s*.094),front,.18);
            pole=[s,-.27,.20];
        }
        if(bug){
            const ext=1.42*Math.max(0,-swing);
            hand=add(shoulder,[s*.025,.573*cos(ext),-.573*sin(ext)]);
            pole=[s,-.28,0];if(is('bug_db'))hold='db';
        }
        if(arm==='free'){
            const angle=.15+2.55*a, circle=tau*sin(t);
            hand=add(shoulder,is('jack')?[s*.56*sin(angle),-.56*cos(angle),.065]:
                [s*.52,.21*cos(circle),.21*sin(circle)]);
            pole=[s*.2,-.4,-1];
        }
        if(arm==='pull'){
            hand=is('dips')?[s*.30,.99,-.05]:is('inverted_row')?[s*.31,1.08,-.44]:[s*(is('wide_pull')?.42:is('chin')?.21:.313),1.93,.1];
            pole=is('dips')?[s*.1,-.22,-1]:[s,-1,-.32];
        }
        if(arm==='cardio'){
            hand=is('bike')?[s*.22,1.09,.53]:add(shoulder,[s*.08,-.33+.18*swing,.27+.22*swing]);pole=[s*.14,-1,-.72];
        }
        if(arm==='prone'){
            hand=is('kickback')?[s*.21,.045,.53]:[s*.26,.13+.27*a,1.04];
            if(is('superman'))pole=[s,.32,0];
        }
        if(arm==='overhead'){
            const f=thruster?clamp(1-a/.34):is('alt_ohp')?.5+.5*cycle:a;
            hand=add(shoulder,[s*(.14-.09*f),.07+.49*f,.155-.125*f]);pole=[s,-1,.16];
            if(is('single_ohp')&&s<0){hold='';hand=[-.256,.88,.105]}
        }
        if(arm==='isolation'){
            if(target===4){
                const f=is('alt_curl')?.5+.5*cycle:a,angle=.26+2.35*f;
                hand=add(shoulder,[s*.085,-.275-.288*cos(angle),.288*sin(angle)+.035]);pole=[s*.14,-1,-.34];
                if(is('hammer','alt_curl'))axis=unit([0,sin(angle),cos(angle)]);
                if(is('single_curl')&&s<0){hold='';hand=[-.266,.86,.12]}
            }
            if(is('lateral','seat_raise'))hand=add(shoulder,[s*.55*sin(.18+1.36*a),-.55*cos(.18+1.36*a),.093]);
            if(is('raise','bb_raise'))hand=add(shoulder,[s*.04,-.54*cos(.33+1.32*a),.54*sin(.33+1.32*a)]);
            if(is('upright','upright_bb')){hand=add(shoulder,[-s*.035,-.52+.47*a,.184]);pole=[s,.65,-.13]}
            if(is('shrug','bb_shrug','seat_shrug')){shoulder[1]+=.08*a;hand[1]+=.08*a;if(gear==='bar')hand[2]=.17}
            if(is('lat_pulldown','face_pull','triceps')){
                const lat=is('lat_pulldown'),face=is('face_pull');
                hand=add(shoulder,[s*(lat?.23:face?.052:-.06),lat?.506-.59*a:face?.076: -.165-.34*a,lat?.15:face?.555-.407*a:.335-.155*a]);
                pole=face?[s,0,-1]:[s*.5,-1,-.5];
                if(s===1){
                    const end=[0,hand[1],hand[2]], anchor=lat?[0,1.85,.15]:[0,face?1.46:1.98,.81];
                    beam(add(end,X,-hand[0]),hand,.014);beam(end,anchor,.007);
                    beam([0,0,.81],[0,anchor[1],.81],.03,pad);
                    if(lat)beam(anchor,[0,1.85,.81],.028);
                }
            }
            if(is('chair_dips'))hand=[s*.179,.43,-.117];
            if(is('french')){
                hand=[s*.065,shoulder[1]+.267+.264*a,-.249+.242*a];pole=[s*.13,1,.29];hold='';
                if(s>0)load([0,hand[1],hand[2]],Y);
            }
            if(is('jump_rope')){
                hand=add(shoulder,[s*.187,-.414+.06*cos(t*2),.12*sin(t*2)]);
                for(let i=0;i<12;i++){
                    const rope=j=>add(hand,[-s*hand[0]*j/12,-.91*sin(j*tau/48)*cos(t*2),.91*sin(j*tau/48)*sin(t*2)]);
                    beam(rope(i),rope(i+1),.005,gold);
                }
            }
        }
        const elbow=joint(shoulder,hand,pole,.286,.299);
        if(is('kickback','side_raise'))beam(add(ankle,sole,.03),add(ankle,sole,.11),.063,rubber);
        limbs[s]={shoulder,elbow,hand,pelvis,knee,ankle,sole};
        ball(hand,.055,[.69,.71,.76]);
        if(hold==='db')load(hand,axis);
        if(hold==='bar'&&s>0)load([0,hand[1],hand[2]],X,true);
    }
    return {hip,up,right,limbs,center,height,target,props};
}
