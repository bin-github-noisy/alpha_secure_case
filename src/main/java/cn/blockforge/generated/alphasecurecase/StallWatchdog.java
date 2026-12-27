package cn.blockforge.generated.alphasecurecase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 卡顿 / 假死看门狗。
 *
 * <p>服务端线程（或客户端的渲染线程）每隔一小会儿就往这里「报一次心跳」。看门狗线程独立于
 * 它运行，发现心跳超过阈值没来，就认定那一侧卡住了，把那条线程当前的调用栈整段写进日志
 * ——下次再出现「界面打不开、按键没反应」时，日志里就能直接看到卡在哪个方法上。
 * 正常游玩（心跳按时到达）时一条日志都不会写，也不做任何会干扰游戏的事情。</p>
 */
public final class StallWatchdog {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    /** 看门狗多久检查一次心跳。 */
    private static final long CHECK_INTERVAL_MS = 2500L;
    /** 心跳多久没来就当成卡住了。 */
    private static final long STALL_THRESHOLD_MS = 6000L;
    /** 同一次卡顿最多隔多久打一次栈，避免把日志刷爆。 */
    private static final long REPORT_COOLDOWN_MS = 15000L;
    /** 每次最多打多少行调用栈。 */
    private static final int MAX_FRAMES = 32;

    private final String label;
    private final String threadName;
    private volatile long lastHeartbeat = System.currentTimeMillis();
    private volatile long lastReport;
    private volatile Thread worker;

    public StallWatchdog(String label, String threadName) {
        this.label = label;
        this.threadName = threadName;
    }

    /** 心跳：由被监视的那条线程在自己的每 tick 回调里调用。 */
    public void heartbeat() {
        this.lastHeartbeat = System.currentTimeMillis();
    }

    /** 开始监视。重复调用没有副作用；看门狗线程是守护线程，不会拖住游戏退出。 */
    public void start() {
        if (this.worker != null && this.worker.isAlive()) {
            this.lastHeartbeat = System.currentTimeMillis();
            return;
        }
        this.lastHeartbeat = System.currentTimeMillis();
        this.lastReport = 0L;
        Thread thread = new Thread(this::run, "alpha-secure-case-watchdog-" + this.label);
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        Thread previous = this.worker;
        this.worker = thread;
        // 换了新线程就把旧的停掉，免得重复监视
        if (previous != null) {
            previous.interrupt();
        }
        thread.start();
    }

    /** 停止监视（退出世界 / 关闭游戏时调用）。 */
    public void stop() {
        Thread thread = this.worker;
        this.worker = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void run() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                Thread.sleep(CHECK_INTERVAL_MS);
            } catch (InterruptedException interrupted) {
                return;
            }
            try {
                this.check();
            } catch (Throwable ignored) {
                // 看门狗自己也绝不能出事
            }
        }
    }

    private void check() {
        long now = System.currentTimeMillis();
        long stalledFor = now - this.lastHeartbeat;
        if (stalledFor < STALL_THRESHOLD_MS) {
            return;
        }
        if (now - this.lastReport < REPORT_COOLDOWN_MS) {
            return;
        }
        this.lastReport = now;
        LOGGER.warn("{} 已经 {} 毫秒没有推进，看起来卡住了；下面把 {} 线程当前所在位置打出来", this.label, stalledFor,
                this.threadName);
        StackTraceElement[] trace = this.locateThread().getStackTrace();
        int printed = 0;
        for (StackTraceElement frame : trace) {
            if (printed++ >= MAX_FRAMES) {
                LOGGER.warn("  ...（还有 {} 层没打完）", trace.length - MAX_FRAMES);
                break;
            }
            LOGGER.warn("  at {}", frame);
        }
    }

    /** 找出被监视的线程；找不到就退回看门狗自己（至少还能看出线程名对不对）。 */
    private Thread locateThread() {
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (this.threadName.equals(thread.getName())) {
                return thread;
            }
        }
        return Thread.currentThread();
    }
}
