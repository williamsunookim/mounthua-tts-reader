package com.mounthua.ttsreader.tts;

import ai.onnxruntime.*;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;

/** Supertonic 2, single-utterance Korean inference. Shapes match the pinned tts.json. */
public final class SupertonicModel implements AutoCloseable {
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final List<OrtSession> nets = new ArrayList<>();
    private final int[] ids;
    private final File root;
    private String speaker;
    private float[][][] ttl, dp;

    private String read(String path) throws IOException {
        return new String(Files.readAllBytes(new File(root, path).toPath()), java.nio.charset.StandardCharsets.UTF_8);
    }

    public SupertonicModel(File root) throws Exception {
        this.root = root;
        JSONArray index = new JSONArray(read("onnx/unicode_indexer.json"));
        ids = new int[index.length()];
        for (int i=0; i<ids.length; i++) ids[i] = index.getInt(i);
        try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions()) {
            opts.setIntraOpNumThreads(2);
            opts.setCPUArenaAllocator(false);
            for (String name : new String[]{"duration_predictor","text_encoder","vector_estimator","vocoder"})
                nets.add(env.createSession(new File(root, "onnx/"+name+".onnx").getPath(), opts));
        } catch (Exception ex) { close(); throw ex; }
    }

    private float[][][] style(JSONObject json, String key) throws Exception {
        JSONArray rows = json.getJSONObject(key).getJSONArray("data").getJSONArray(0);
        float[][][] values = new float[1][rows.length()][];
        for (int i=0; i<rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            float[] dst = values[0][i] = new float[row.length()];
            for (int j=0; j<dst.length; j++) dst[j] = (float)row.getDouble(j);
        }
        return values;
    }

    private OrtSession.Result run(int network, Object... args) throws OrtException {
        Map<String,OnnxTensor> inputs = new HashMap<>();
        List<OnnxTensor> owned = new ArrayList<>();
        try {
            for (int i=0; i<args.length; i+=2) {
                Object value = args[i+1];
                OnnxTensor input;
                if (value instanceof OnnxTensor) input = (OnnxTensor)value;
                else { input = OnnxTensor.createTensor(env,value); owned.add(input); }
                inputs.put((String)args[i],input);
            }
            return nets.get(network).run(inputs);
        } finally { for (OnnxTensor input : owned) input.close(); }
    }

    private static float[][][] mask(int length) {
        float[][][] values = new float[1][1][length];
        Arrays.fill(values[0][0], 1f);
        return values;
    }

    public synchronized byte[] synthesize(String text, String voice, long seed, float speed) throws Exception {
        if (!voice.equals(speaker)) {
            JSONObject json = new JSONObject(read("voice_styles/"+voice+".json"));
            float[][][] newTtl = style(json,"style_ttl");
            dp = style(json,"style_dp");
            ttl = newTtl;
            speaker = voice;
        }
        String clean = Normalizer.normalize(text.trim(), Normalizer.Form.NFKD);
        if (!clean.matches(".*[.!?…]$")) clean += ".";
        long[] tokens = ("<ko>"+clean+"</ko>").chars().filter(c -> c<ids.length && ids[c]>=0)
            .mapToLong(c -> ids[c]).toArray();
        float[][][] textMask = mask(tokens.length);
        long[][] input = {tokens};
        int samples;
        try (OrtSession.Result duration = run(0,"text_ids",input,"text_mask",textMask,"style_dp",dp)) {
            float seconds = ((OnnxTensor)duration.get(0)).getFloatBuffer().get(0)/speed;
            if (!(seconds>0 && seconds<=40)) throw new IOException("음성 길이 오류");
            samples = (int)(44100*seconds);
        }
        int frames = (samples+3071)/3072;
        float[][][] latent = new float[1][144][frames];
        Random random = new Random(seed);
        for (float[] channel : latent[0])
            for (int i=0;i<frames;i++) channel[i]=(float)random.nextGaussian();
        try (OrtSession.Result enc = run(1,"text_ids",input,"text_mask",textMask,"style_ttl",ttl)) {
            for (int step=0;step<5;step++) {
                try (OrtSession.Result out = run(2,"noisy_latent",latent,"text_emb",enc.get(0),
                        "text_mask",textMask,"style_ttl",ttl,"latent_mask",mask(frames),
                        "current_step",new float[]{step},"total_step",new float[]{5})) {
                    latent = (float[][][])out.get(0).getValue();
                }
            }
        }
        try (OrtSession.Result wav = run(3,"latent",latent)) {
            FloatBuffer audio = ((OnnxTensor)wav.get(0)).getFloatBuffer();
            ByteBuffer pcm = ByteBuffer.allocate(Math.min(samples,audio.remaining())*2).order(ByteOrder.LITTLE_ENDIAN);
            while (pcm.hasRemaining()) pcm.putShort((short)(32767*Math.max(-1f,Math.min(1f,audio.get()))));
            return pcm.array();
        }
    }

    @Override public synchronized void close() throws OrtException {
        for (OrtSession session : nets) session.close();
        nets.clear();
    }
}
