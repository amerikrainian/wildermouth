package wm.host;

import java.io.File;
import java.io.IOException;

import wm.contracts.Dispatcher;
import wm.contracts.HostServices;
import wm.contracts.WmLog;
import wm.contracts.speech.SpeechPipeline;
import wm.contracts.util.LineLog;
import wm.contracts.util.LogFile;
import wm.host.dev.DevServer;

/**
 * The permanent host: owns the speech pipeline (native handle), the module
 * loader, and the dev server. Everything here survives a module reload;
 * changing host code needs a game restart, so keep it minimal.
 */
public final class Host implements HostServices {
    private final SpeechPipeline speech = new SpeechPipeline();
    private final LineLog speechLog = new LineLog(500);
    private final LineLog logLog = new LineLog(1000);
    private final ModuleLoader loader = new ModuleLoader(this);
    private DevServer devServer;
    private boolean speechInitialized;

    public void boot() {
        final LogFile file = openLog();
        WmLog.setSink(new WmLog.Sink() {
            @Override
            public void line(String text) {
                logLog.add(text);
                if (file != null) {
                    file.add(text);
                }
            }
        });
        speech.setTap(new SpeechPipeline.Tap() {
            @Override
            public void spoken(String cleanText, boolean interrupt, String source) {
                speechLog.add((interrupt ? "[interrupt] " : "[queue] ") + "[" + source + "] " + cleanText);
            }
        });
        if (System.getenv("WM_NO_SPEECH") != null || Boolean.getBoolean("wm.nospeech")) {
            speech.setMuted(true);
            WmLog.info("speech muted (WM_NO_SPEECH)");
        }
        boolean dev = "1".equals(System.getProperty("wm.dev")) || "1".equals(System.getenv("WM_DEV"));
        if (dev) {
            devServer = new DevServer(loader, speechLog, logLog);
            devServer.start();
        }

        // Everything that touches the game or native speech runs on the render
        // thread, on the first pumped frame.
        Dispatcher.post(new Runnable() {
            @Override
            public void run() {
                initSpeech();
                loader.reload();
            }
        });
        // The module tick keeps the render loop continuous in dev mode; the
        // host itself never links against game classes (the shipped shim
        // loads the game outside the system loader).
        WmLog.info("host booted (dev server " + (dev ? "on" : "off") + ")");
    }

    // Where -Dwm.log says (the deploy does); without it, or if it cannot be written, stderr alone.
    private static LogFile openLog() {
        String path = System.getProperty("wm.log");
        if (path == null) {
            return null;
        }
        try {
            return new LogFile(new File(path));
        } catch (IOException e) {
            WmLog.error("cannot write the log to " + path, e);
            return null;
        }
    }

    private void initSpeech() {
        if (speechInitialized) {
            return;
        }
        speechInitialized = true;
        PrismBackend backend = PrismBackend.tryCreate();
        if (backend != null) {
            speech.setBackend(backend);
        } else {
            WmLog.info("no speech backend; spoken lines reach the dev tap only");
        }
    }

    @Override
    public SpeechPipeline speech() {
        return speech;
    }

    @Override
    public int generation() {
        return loader.generation();
    }
}
