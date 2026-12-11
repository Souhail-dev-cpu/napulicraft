package dev.napuli;

/** The original 3000 saved appearances keep their indices and texture paths. */
public final class RosterAppearance {
    public static final int CIVILIANS=100_000, OFFICERS=50_000, TOTAL=2*CIVILIANS+OFFICERS;
    public static int look(int group,int ordinal){
        if(ordinal<1000)return group*1000+ordinal;
        return 3000+group*(CIVILIANS-1000)+ordinal-1000;
    }
    public static int group(int look){return look<3000?look/1000:(look-3000)/(CIVILIANS-1000);}
    public static int ordinal(int look){return look<3000?look%1000:1000+(look-3000)%(CIVILIANS-1000);}
    public static int texture(int look){return group(look)*1000+ordinal(look)%1000;}
    public static int faceShape(int look){return ordinal(look)/1000;}
    private RosterAppearance(){}
}
