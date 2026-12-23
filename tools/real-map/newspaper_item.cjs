// The folded copy in the hand, 16x16: node tools/real-map/newspaper_item.cjs
const fs=require('fs'),z=require('zlib'),A=require('path').join(__dirname,'../../src/features/world/main/resources/assets/napuli/');
const T=[...Array(256)].map((_,n)=>{for(let k=0;k<8;k++)n=n&1?0xedb88320^n>>>1:n>>>1;return n>>>0}),crc=b=>{let c=~0;for(const x of b)c=T[(c^x)&255]^c>>>8;return ~c>>>0};
const chunk=(t,d)=>{const b=Buffer.alloc(12+d.length);b.writeUInt32BE(d.length);b.write(t,4);d.copy(b,8);b.writeUInt32BE(crc(b.subarray(4,8+d.length)),8+d.length);return b};
const ART=['................','..............#.','............##P#','..........##PPPh','........##aaPPh#','......##aaaaPh#.','....##PPaaPPh##.','..##PPiiPPPPh#..','.#PPiiPPggPPPh#.','.#PiPPPgggggPh#.','..#PPiiPgggPPPh#','..#PiiPPPPiiPPh#','...#PPPPiiPPPh#.','...#PPPiPPPhh#..','....#PPPhhh##...','.....####.......'];
for(const [id,P,a] of[['giornale_golfo',0xf3eee0,0x14506e],['giornale_vicolo',0xf6e7d6,0x8c2540]]){const C={'#':0x5b5348,P,h:0xd2c8b2,a,i:0x55505a,g:0x9a949a},raw=Buffer.alloc(16*65);
 ART.forEach((r,y)=>[...r].forEach((c,x)=>{if(!(c in C))return;const o=y*65+1+x*4,v=C[c];raw[o]=v>>16;raw[o+1]=v>>8&255;raw[o+2]=v&255;raw[o+3]=255}));
 const i=Buffer.alloc(13);i.writeUInt32BE(16);i.writeUInt32BE(16,4);i[8]=8;i[9]=6;fs.writeFileSync(A+'textures/item/'+id+'.png',Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',i),chunk('IDAT',z.deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]));
 fs.writeFileSync(A+'models/item/'+id+'.json',JSON.stringify({parent:'minecraft:item/generated',textures:{layer0:'napuli:item/'+id}}));fs.writeFileSync(A+'items/'+id+'.json',JSON.stringify({model:{type:'minecraft:model',model:'napuli:item/'+id}}))}
fs.writeFileSync(A+'items/quotidiano.json',JSON.stringify({model:{type:'minecraft:model',model:'napuli:item/giornale_golfo'}}));
