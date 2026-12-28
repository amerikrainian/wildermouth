package wm.host;

import java.lang.instrument.Instrumentation;

import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.utility.JavaModule;
import wm.contracts.WmLog;

/**
 * The -javaagent entry point. Installs the frame-pump hook before any game
 * class loads, then boots the host. Works both via premain (normal launch) and
 * agentmain (late attach during development).
 */
public final class WmAgent {
    private WmAgent() {
    }

    public static void premain(String args, Instrumentation inst) {
        start(args, inst);
    }

    public static void agentmain(String args, Instrumentation inst) {
        start(args, inst);
    }

    private static void start(String args, Instrumentation inst) {
        WmLog.info("agent starting on java " + System.getProperty("java.version")
                + " (" + System.getProperty("java.vm.name") + ")");
        keepAccessBridgeOut();
        try {
            installHooks(inst);
        } catch (Throwable t) {
            WmLog.error("failed to install hooks; the mod will be inert", t);
            return;
        }
        try {
            new Host().boot();
        } catch (Throwable t) {
            WmLog.error("host boot failed", t);
        }
    }

    /**
     * Screen reader users often have the Java Access Bridge enabled (~/.accessibility.properties). AWT loads it when
     * something first opens a link, shows a file or uses the clipboard, and the bundled Java 8's bridge then crashes
     * the game. The game has no AWT windows for it to read. Must be set before AWT starts; the property wins over the file.
     */
    private static void keepAccessBridgeOut() {
        System.setProperty("javax.accessibility.assistive_technologies", "");
    }

    private static void installHooks(Instrumentation inst) {
        new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .type(ElementMatchers.named("com.worldwalkergames.legacy.LegacyDesktop"))
                .transform(new AgentBuilder.Transformer() {
                    @Override
                    public DynamicType.Builder<?> transform(DynamicType.Builder<?> builder,
                                                            TypeDescription typeDescription,
                                                            ClassLoader classLoader,
                                                            JavaModule module,
                                                            java.security.ProtectionDomain protectionDomain) {
                        return builder.visit(net.bytebuddy.asm.Advice.to(FrameAdvice.class)
                                .on(ElementMatchers.named("render").and(ElementMatchers.takesArguments(0))));
                    }
                })
                .installOn(inst);
        WmLog.info("hooks installed: LegacyDesktop.render");
    }
}
