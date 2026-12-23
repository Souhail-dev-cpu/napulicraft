window.NapuliKebab = async () => {
  const {metal,wood,build}=window.NapuliKit;
  const specs=['kebab','spiedo_kebab'];
  const stats=[];
  for(const id of specs){
    stats.push(await build({id,size:128,make(m){
      const colors={acciaio:'#bbc4c9',base:'#343338',brace:'#fb6819',crosta:'#9e4b26',carne:'#c77943',pollo:'#e7a65a',insalata:'#82af36',pomodoro:'#d33928',pane:'#e8b969',salsa:'#fff0cd',carta:'#f4f0e2',fascia:'#9b2528'};
      for(const [k,v] of Object.entries(colors))m.mat(k,16,16,metal(v,.12));
      const b=(k,x,y,z,w,h,d)=>m.box(k,[x-w/2,y,z-d/2],[x+w/2,y+h,z+d/2],k);
      if(id==='kebab'){
        b('pane',8,3,8,7,9,5);
        b('carta',8,2,8,7.3,6,5.4);
        b('fascia',8,6,8,7.4,.8,5.5);
        b('crosta',8,10,8,7.15,.42,5.05);
        b('insalata',8,11.9,8,7.3,1,5.3);
        b('pomodoro',6,12.7,6.6,2.4,1.3,2);
        b('carne',9,12.8,7.4,3.8,1.6,2.8);
        b('pollo',7,12.9,9,3.7,1.6,2.4);
        b('salsa',8,14.2,8,4,.48,1);
        b('insalata',10,13,9.7,2.1,1.8,1.5);
      }else{
        b('base',8,0,8,14,2,13);
        b('acciaio',8,2,8,14.3,.6,13.2);
        b('base',8,2,13.6,13,19,1.2);
        for(let i=0;i<5;i++)b('brace',8,4+i*3.4,12.8,10,2.6,.6);
        for(const x of [1.8,14.2])b('acciaio',x,2.6,11.4,.6,18.4,5.2);
        b('acciaio',8,2.5,7,.55,19,.55);
        b('acciaio',8,21,10,12,1,9);
        b('base',8,22,7,3,1.3,3);
        for(let i=0;i<15;i++){
          const w=5+i*.26+(i%2)*.4;
          b(['carne','crosta','pollo','carne'][i%4],8,4+i,7,w,1,w*.72);
          b(i%3?'carne':'crosta',8,4+i,7,w*.69,1,w*.96);
        }
        for(const x of [3,5.4])b('fascia',x,.55,1.35,1.2,1.2,.5);
      }
    }},{out:'src/features/world/main/resources/assets/napuli',model:'item',tex:'item'},{parent:id==='kebab'?'minecraft:block/block':null}));
    await Project.close(true);
  }
  return stats;
};