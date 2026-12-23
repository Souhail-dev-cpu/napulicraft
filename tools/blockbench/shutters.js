window.NapuliShutters = ["base","telo","testa","aperta"].map(part=>({
 id:"saracinesca_"+part, size:128,
 make(m){
  const {metal}=window.NapuliKit;
  for (const [id,c] of Object.entries({steel:"#758991",rib:"#aab9bf",shade:"#43535a",frame:"#213b40",trim:"#127874",brass:"#dbb064"}))
   m.mat(id,32,32,metal(c,.07));
  const top=part==="testa"||part==="aperta";
  if(part!=="aperta"){
   m.box("telo",[.6,0,7.6],[15.4,top?12:16,8.5],"shade");
   for(let j=0;j<(top?6:8);j++){
    const y=2*j;
    m.box("stecca_"+j,[.6,y+.13,7.2],[15.4,y+1.91,8.8],"steel");
    m.box("nervatura_"+j,[.6,y+1.55,7.02],[15.4,y+1.84,8.98],"rib");
   }
   for(const x of [0,15])m.box("guida",[x,0,6.6],[x+1,top?12:16,9.4],"frame");
  }
  if(top){
   m.box("cassonetto",[0,12,5],[16,16,11],"trim");
   m.box("battuta",[0,12,4.7],[16,12.65,11.3],"frame");
   m.box("bordo",[0,15.55,4.8],[16,16,11.2],"rib");
   for(const x of [1,14.4])m.box("rivetto",[x,13.8,4.8],[x+.6,14.4,11.2],"brass");
  }
  if(part==="base"){
   m.box("zoccolo",[.9,0,6.8],[15.1,1.3,9.2],"frame");
   for(const x of [5,10])m.box("supporto",[x,5,5.6],[x+1,6,10.4],"frame");
   for(const z of [5.1,10.1])m.box("presa",[5,5,z],[11,6,z+.8],"rib");
   m.box("serratura",[7.2,2,6.6],[8.8,3.6,9.4],"brass");
   m.box("chiave",[7.8,2.3,6.45],[8.2,3.25,9.55],"frame");
  }
 }
}));