package dev.napuli.client.music;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;

/** Decode the live feed off the sound thread, with at most a few seconds queued. */
final class LiveRadioStream implements AudioStream {
    private final AudioStream decoded;
    private final ArrayBlockingQueue<ByteBuffer> queue = new ArrayBlockingQueue<>(4);
    private final Thread worker;
    private volatile boolean ended;
    private ByteBuffer pending;

    static AudioStream open(String url) throws IOException {
        var connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(6000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Icy-MetaData", "0");
        try {
            var pcm = new UserAudio.Mp3Pcm(connection.getInputStream(), 0);
            return new LiveRadioStream(new UserAudio.MonoStream(pcm, 0, 0), connection);
        } catch (IOException | RuntimeException e) {
            connection.disconnect();
            throw e;
        }
    }

    private LiveRadioStream(AudioStream decoded, HttpURLConnection connection) {
        this.decoded = decoded;
        worker = Thread.ofVirtual().name("Napulicraft live radio").start(() -> {
            try (decoded) {
                while (!Thread.currentThread().isInterrupted()) {
                    var block = decoded.read((int)getFormat().getSampleRate());
                    if (!block.hasRemaining()) break;
                    queue.put(block);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // A disconnected station ends like a track; the radio can reconnect.
            } finally {
                ended = true;
                connection.disconnect();
            }
        });
    }

    @Override public AudioFormat getFormat() { return decoded.getFormat(); }

    @Override public ByteBuffer read(int size) {
        var out = BufferUtils.createByteBuffer(size);
        while (out.hasRemaining()) {
            if (pending == null || !pending.hasRemaining()) pending = queue.poll();
            if (pending == null) {
                if (!ended) out.position(out.limit());
                break;
            }
            int count = Math.min(out.remaining(), pending.remaining());
            out.put(pending.slice(pending.position(), count));
            pending.position(pending.position() + count);
        }
        return out.flip();
    }

    @Override public void close() { worker.interrupt(); }
}
