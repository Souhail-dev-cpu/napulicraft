// The weather page of the newspapers: icons (32 px each) and the map of the city, drawn from the real map tiles.
// node tools/real-map/meteo_art.cjs
const fs=require('fs'),z=require('zlib'),path=require('path');
const ROOT=path.join(__dirname,'../..'),DATA=path.join(ROOT,'src/features/world/main/resources/data/napuli/real_map/'),OUT=path.join(ROOT,'src/features/world/main/resources/assets/napuli/textures/gui/');
fs.mkdirSync(OUT,{recursive:true});
const crcT=[...Array(256)].map((_,n)=>{for(let k=0;k<8;k++)n=n&1?0xedb88320^n>>>1:n>>>1;return n>>>0});
const crc=b=>{let c=~0;for(const x of b)c=crcT[(c^x)&255]^c>>>8;return ~c>>>0};
const chunk=(t,d)=>{const b=Buffer.alloc(12+d.length);b.writeUInt32BE(d.length);b.write(t,4);d.copy(b,8);b.writeUInt32BE(crc(b.subarray(4,8+d.length)),8+d.length);return b};
function png(file,w,h,px){const raw=Buffer.alloc((w*4+1)*h);for(let y=0;y<h;y++)px.copy(raw,y*(w*4+1)+1,y*w*4,(y+1)*w*4);const i=Buffer.alloc(13);i.writeUInt32BE(w);i.writeUInt32BE(h,4);i[8]=8;i[9]=6;
fs.writeFileSync(OUT+file,Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',i),chunk('IDAT',z.deflateSync(raw,{level:9})),chunk('IEND',Buffer.alloc(0))]))}
// icons: 0 clear, 1 few clouds, 2 clouds, 3 rain, 4 storm, 5 clear night, 6 clouds at night, 7 wind
const N=8,iw=32*N,img=Buffer.alloc(iw*32*4);
const set=(i,x,y,c)=>{x=Math.round(x);y=Math.round(y);if(x<0||y<0||x>31||y>31)return;const o=(y*iw+i*32+x)*4;img[o]=c>>16;img[o+1]=c>>8&255;img[o+2]=c&255;img[o+3]=255};
const disc=(i,cx,cy,r,f)=>{for(let y=0;y<32;y++)for(let x=0;x<32;x++){const d=Math.hypot(x+.5-cx,y+.5-cy);if(d<=r)set(i,x,y,f(x,y,d))}};
const sun=(i,cx,cy,r)=>{for(let k=0;k<8;k++){const a=k*Math.PI/4;for(let d=r+2;d<r+5;d++)for(const s of[0,.8])set(i,cx-.5+Math.cos(a)*d-Math.sin(a)*s,cy-.5+Math.sin(a)*d+Math.cos(a)*s,0xe8a020)}
 disc(i,cx,cy,r,(x,y,d)=>d>r-1.2?0xd98a12:(x-cx)+(y-cy)<-r*.6?0xffe487:0xf8c33a)};
const moon=(i,cx,cy,r)=>{for(let y=0;y<32;y++)for(let x=0;x<32;x++){const a=Math.hypot(x+.5-cx,y+.5-cy),b=Math.hypot(x+.5-cx-r*.5,y+.5-cy+r*.35);if(a<=r&&b>r*.86)set(i,x,y,a>r-1.2?0xa9a27c:0xf3ecc0)}};
const cloud=(i,ox,oy,dark)=>{const P=[[9,13,6],[16,10,8],[23,13.5,5.5]],inside=(x,y)=>y<18&&(P.some(([a,b,r])=>Math.hypot(x+.5-a,y+.5-b)<=r)||y>11&&x>3&&x<28);
 const c=dark?[0x5d6b7a,0x7d8c9b,0x96a4b0]:[0x9fb0bd,0xdfe7ec,0xffffff];
 for(let y=0;y<20;y++)for(let x=0;x<32;x++)if(inside(x,y)){const edge=!inside(x-1,y)||!inside(x+1,y)||!inside(x,y-1)||!inside(x,y+1);set(i,x+ox,y+oy,edge?c[0]:y>14?c[1]:!inside(x-2,y-3)?c[2]:y>11?c[1]:c[2])}};
sun(0,16,16,8);sun(1,11,11,6);cloud(1,2,10,false);cloud(2,-1,3,true);cloud(2,2,9,false);
cloud(3,0,2,true);for(const [x,y] of[[7,22],[13,24],[19,22],[25,24]])for(let k=0;k<5;k++){set(3,x-k/2,y+k,0x3f7fb5);set(3,x-k/2+1,y+k,0x6fa9d6)}
cloud(4,0,2,true);for(const [x,y] of[[6,22],[25,22]])for(let k=0;k<5;k++){set(4,x-k/2,y+k,0x3f7fb5);set(4,x-k/2+1,y+k,0x6fa9d6)}
for(const [y,a,b] of[[19,15,19],[20,14,18],[21,13,17],[22,12,16],[23,12,20],[24,15,19],[25,14,17],[26,13,16],[27,13,15],[28,12,14],[29,12,13]])for(let x=a;x<=b;x++)set(4,x,y,x===a||x===b?0xd98a12:0xffd84a);
moon(5,16,16,10);for(const [x,y] of[[26,8],[28,20],[6,5]])for(const [a,b] of[[0,0],[1,0],[-1,0],[0,1],[0,-1]])set(5,x+a,y+b,0xf3ecc0);moon(6,11,11,8);cloud(6,2,10,false);
for(const [y,a,b] of[[10,4,20],[16,2,26],[22,7,18]])for(let x=a;x<=b;x++){set(7,x,y,0x5f7d92);set(7,x,y+1,0x9db4c2)}for(const [x,y] of[[21,9],[22,8],[22,7],[21,6],[20,6],[27,15],[28,14],[28,13],[27,12],[26,12],[19,23],[20,24],[20,25],[19,26],[18,26]])for(const k of[0,1])set(7,x,y+k*(y>20?-1:1),0x5f7d92);
png('meteo.png',iw,32,img);
// map: 460 x 333 px, north up, from (-8192,-6000), 33.4 m a pixel
const MW=460,MH=333,SC=15360/MW,X0=-8192,Z0=-6000,map=Buffer.alloc(MW*MH*4),tiles={};
const tile=(tx,tz)=>{const k=tx+'_'+tz;if(!(k in tiles)){const f=DATA+`t_${k}.gz`;if(!fs.existsSync(f))tiles[k]=null;else{const b=z.gunzipSync(fs.readFileSync(f));let p=4;p+=4+b.readInt32BE(p);p+=4+4*b.readInt32BE(p);p+=4+5*b.readInt32BE(p);tiles[k]=b.subarray(p,p+5*(1<<20))}}return tiles[k]};
const at=(x,zz)=>{const t=tile(x>>10,zz>>10);if(!t)return null;const i=((zz&1023)<<10)|(x&1023),M=1<<20;return{s:t[i],g:(t[M+i]|t[2*M+i]<<8)<<16>>16}};
const mix=(a,b,t)=>[0,1,2].map(k=>a[k]+(b[k]-a[k])*t);
for(let py=0;py<MH;py++)for(let px=0;px<MW;px++){let sea=0,green=0,n=0,h=0,h2=0;
 for(let j=0;j<4;j++)for(let i=0;i<4;i++){const x=Math.floor(X0+(px+(i+.5)/4)*SC),zz=Math.floor(Z0+(py+(j+.5)/4)*SC),a=at(x,zz);if(!a){n++;sea+=zz>0?1:0;continue}n++;if(a.s===1)sea++;if(a.s===6||a.s===7||a.s===8||a.s===14)green++;h+=a.g;const b=at(x-90,zz-90);h2+=b?b.g:a.g}
 let c;if(sea>n/2){c=mix([150,188,206],[122,166,190],Math.min(1,py/MH*.9));if((px+py*3)%23===0&&py%5===0)c=mix(c,[255,255,255],.35)}else{c=mix([226,214,184],[170,184,132],Math.min(1,green/n*1.4));const sh=Math.max(-1,Math.min(1,(h-h2)/n/26));c=mix(c,sh>0?[250,244,220]:[104,92,70],Math.abs(sh)*.55);c=mix(c,[186,160,120],Math.min(.4,Math.max(0,h/n)/700))}
 map[(py*MW+px)*4]=c[0];map[(py*MW+px)*4+1]=c[1];map[(py*MW+px)*4+2]=c[2];map[(py*MW+px)*4+3]=255}
// a darker coast line
const water=(x,y)=>x<0||y<0||x>=MW||y>=MH?null:map[(y*MW+x)*4]<map[(y*MW+x)*4+2];const copy=Buffer.from(map);
for(let y=0;y<MH;y++)for(let x=0;x<MW;x++)if(!water(x,y)&&[[1,0],[-1,0],[0,1],[0,-1]].some(([a,b])=>water(x+a,y+b)===true)){copy[(y*MW+x)*4]=96;copy[(y*MW+x)*4+1]=84;copy[(y*MW+x)*4+2]=66}
png('meteo_mappa.png',MW,MH,copy);
