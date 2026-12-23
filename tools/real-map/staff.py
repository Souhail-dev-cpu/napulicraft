"""128px humanoid UV sheets for the newsroom and emergency crews."""
from pathlib import Path
from PIL import Image, ImageDraw

out=Path(__file__).resolve().parents[2]/"src/features/residents/main/resources/assets/napuli/textures/entity"
for i,name in enumerate(["lina","gino","vvf_capo","vvf_squadra","kebabbaro","barista","pizzaiolo_locale","cuoco","friggitore"]):
    fire=i in (2,3)
    im=Image.new("RGBA",(128,128))
    draw=ImageDraw.Draw(im)
    def rect(x,y,w,h,c):
        draw.rectangle((x,y,x+w-1,y+h-1),"#"+c)
    skin=["e2a479","ba7953","d99365","905b42","b9764d","d29463","e8b287","995f42","c38461"][i]
    hair=["593024","413637","ef4935","ffbf28","302220","47291d","54352a","251c1b","6a3827"][i]
    coat=["1d5262","804038","232a3b","252c3b","f0e2c9","f7f1df","fcf5e5","293447","d8e6e2"][i]
    stripe="daed55" if fire else "c9a779"
    dark="171c28"
    rect(0,0,32,16,skin)
    rect(0,34,40,22,hair)
    if not fire:
        for x in range(2,38,5):
            rect(x,35,1,19,"6f3929" if i==0 else "56453e")
    rect(42,34,16,16,"ecaa31")
    rect(0,61,36,16,dark)
    rect(0,78,32,16,"e1e9ed")
    rect(0,8,32,1,hair)
    rect(24,8,8,7,hair)
    for x in [9,13]:
        rect(x,11,2,1,"fff5df")
        rect(x+(i%2),11,1,1,dark)
    rect(11,14,2,1,"9c4242" if i==0 else "723e33")
    rect(0,16,16,16,"273345" if i!=1 else "413c38")
    rect(0,29,16,3,dark)
    rect(16,16,24,16,coat)
    rect(40,16,16,16,coat)
    rect(40,29,16,3,dark if fire else skin)
    rect(16,30,24,2,dark)
    if fire:
        for x,w,y in [(0,16,26),(16,24,26),(40,16,25)]:
            rect(x,y,w,2,stripe)
            rect(x,y+1,w,1,"d4d7cf")
        for x in [21,26]: rect(x,20,1,8,dark)
        rect(22,20,4,1,"cf3e30")
    else:
        for y in range(5):
            n=max(1,3-y//2)
            rect(24-n,20+y,2*n,1,"efe5cd")
        rect(23,21,2,5,"9f3830" if i==0 else "213b52")
        rect(40,28,16,1,"f4e3bf")
        rect(21,27,2,1,stripe)
        rect(0,20,6,3,dark)
    if i>=4:
        accent=["a12922","226457","ae2425","d5a649","154671"][i-4]
        apron=["383333","273441","e7e0ce","212732","29415c"][i-4]
        rect(0,61,40,16,apron)
        rect(0,78,40,17,accent)
        rect(0,96,40,18,"f8f2e7")
        rect(16,26,24,6,apron)
        rect(21,22,6,6,apron)
        for x in (21,26): rect(x,20,1,3,accent)
        rect(40,26,16,6,skin)
        rect(40,25,16,1,accent)
        rect(22,24,4,1,accent)
        if i==4:
            rect(8,13,1,3,hair)
            rect(15,13,1,3,hair)
            rect(9,15,6,1,hair)
    im.save(out/(name+".png"))
