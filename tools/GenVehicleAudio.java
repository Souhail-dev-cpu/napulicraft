import java.io.*;
import java.nio.*;
import java.nio.file.*;

/** Original synthesized mono samples, deterministically generated; encode WAV output to Vorbis with ffmpeg. */
public final class GenVehicleAudio {
    private static final int RATE=48000;
    public static void main(String[] args)throws Exception{
        var directory=Path.of("build/generated/vehicle-audio");Files.createDirectories(directory);
        for(String name:new String[]{"car_engine","bike_engine","car_horn","bike_horn","crash","siren"}){
            double duration=name.equals("siren")?.8:name.endsWith("engine")?1:name.equals("crash")?.65:.42;int count=(int)(duration*RATE);var bytes=ByteBuffer.allocate(44+count*2).order(ByteOrder.LITTLE_ENDIAN);
            bytes.put("RIFF".getBytes()).putInt(36+count*2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(RATE).putInt(RATE*2).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(count*2);
            var random=new java.util.Random(7301);double filtered=0;
            for(int i=0;i<count;i++){
                double t=(double)i/RATE,sample=0;filtered=.82*filtered+.18*(random.nextDouble()*2-1);
                if(name.endsWith("engine")){
                    double base=name.startsWith("car")?32:64;
                    for(int h=1;h<=12;h++)sample+=Math.sin(2*Math.PI*base*h*t+Math.sin(2*Math.PI*8*t)*.1)/(h+2);
                    sample=Math.tanh(sample*1.6)*.65*(.9+.1*Math.cos(2*Math.PI*8*t))+filtered*.08*Math.pow(Math.sin(Math.PI*t),2);
                }else if(name.equals("siren")){
                    double phase=t%.4;
                    double note=2*Math.PI*(t<.4?660:495)*phase;
                    sample=(.48*Math.sin(note)+.12*Math.sin(2*note)+.06*Math.sin(3*note))
                            *Math.min(1,phase/.018)*Math.min(1,(.4-phase)/.028);
                }else if(name.endsWith("horn")){
                    double f=name.startsWith("car")?385:620;sample=(Math.sin(2*Math.PI*f*t)+.75*Math.sin(2*Math.PI*(f*1.26)*t)+.25*Math.sin(2*Math.PI*f*2*t))*.35;
                    sample*=Math.min(1,t/.014)*Math.min(1,(duration-t)/.035);
                }else sample=filtered*2.4*Math.exp(-t*10)+.6*Math.sin(2*Math.PI*(95*t-50*t*t))*Math.exp(-t*24)+.15*Math.sin(2*Math.PI*847*t)*Math.exp(-t*11);
                bytes.putShort((short)(Math.tanh(sample)*30000));
            }Files.write(directory.resolve(name+".wav"),bytes.array());
        }
    }
}
