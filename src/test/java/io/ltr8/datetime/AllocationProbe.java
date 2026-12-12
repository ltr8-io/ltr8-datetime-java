package io.ltr8.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The bytes a call allocates on the calling thread, from HotSpot's per-thread counter, which counts every byte the
 * thread's allocator hands out whether or not it outlives the call. The technique of the allocation harness this
 * library was built beside, copied rather than depended on, so that the library's claims travel with it.
 *
 * <p><b>Run in the interpreter</b> ({@code -Xint}, the build's {@code parseAllocation} task), which allocates
 * exactly what the bytecode does, the same on every run. Compiled code only allocates less: C2 removes an object it
 * proves unneeded, at one call site and not another, so a compiled figure moves with what was inlined. Every
 * assertion here therefore holds under the JIT too, against smaller figures. A first run is not counted: its calls
 * link the call sites and initialise the classes, once per JVM.
 *
 * <p><b>Beyond the value</b> is a difference: the bytes of the call less the bytes of building the same value
 * directly, by its constructor or factory over fresh copies of the same strings, measured the same way. What is left
 * is what the call allocates and drops.
 */
final class AllocationProbe {

    /** Keeps each call's result reachable to the end of the loop, so nothing measured is optimised away. */
    static volatile Object sink;

    /** What a {@code tryParse} makes besides its value. */
    static final Runnable OPTIONAL = () -> sink = Optional.of(Boolean.TRUE);

    private static final int ITERATIONS = 1_000;

    private AllocationProbe() {
    }

    static boolean supported() {
        return ManagementFactory.getThreadMXBean() instanceof ThreadMXBean bean && bean.isThreadAllocatedMemoryEnabled();
    }

    /** Bytes per call of {@code work}, net of the loop's own: an empty run of the same shape is subtracted. */
    static long bytesPerCall(Runnable work) {
        Runnable empty = () -> sink = null;
        allocatedBy(work);
        allocatedBy(empty);
        long overhead = allocatedBy(empty);
        long measured = allocatedBy(work);
        sink = null;
        return Math.round(Math.max(0, measured - overhead) / (double) ITERATIONS);
    }

    private static long allocatedBy(Runnable work) {
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = bean.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < ITERATIONS; i++) {
            work.run();
        }
        return bean.getCurrentThreadAllocatedBytes() - before;
    }

    /** The frames a throwable's stack trace names, which is what the trace's size follows. */
    private static int traced(Runnable throwing) {
        throwing.run();
        return ((Throwable) sink).getStackTrace().length;
    }

    private static <T> T deeper(int frames, Supplier<T> made) {
        return frames == 0 ? made.get() : deeper(frames - 1, made);
    }

    /**
     * The claims of one test, each measured, printed and asserted as it is made. What is claimed beyond a value is
     * itself measured, as the same objects built directly, and compared exactly, so that a claim holds whatever the
     * JDK's object layout. Only a thrown refusal has a ceiling: {@link #throwsAtMost}.
     */
    static final class Ledger {

        /** Prints the heading the rows that follow are read under. */
        Ledger(String title) {
            System.out.printf("%s (JDK %s, %s, %s)%n%-72s %6s %6s %6s%n", title, Runtime.version(),
                    System.getProperty("java.vm.name"), System.getProperty("java.vm.info"), "entry point and input",
                    "total", "value", "beyond");
        }

        /** A successful call that allocates its value and nothing else. */
        void noneBeyond(String entry, Runnable call, Runnable value) {
            long beyond = beyond(entry, call, value);
            assertEquals(0, beyond, entry + " allocated " + beyond + " bytes beyond its value");
        }

        /** A successful call that allocates its value and, besides, exactly what {@code more} does. */
        void beyondIs(String entry, Runnable call, Runnable value, Runnable more) {
            long expected = bytesPerCall(more);
            long beyond = beyond(entry, call, value);
            assertEquals(expected, beyond, entry + " allocated " + beyond + " bytes beyond its value");
        }

        /** A call that returns no value, or refuses without throwing, and allocates nothing. */
        void none(String entry, Runnable call) {
            long total = total(entry, call);
            assertEquals(0, total, entry + " allocated " + total + " bytes");
        }

        /** A call that returns no value, or refuses without throwing, and allocates exactly what {@code same} does. */
        void exactly(String entry, Runnable call, Runnable same) {
            long expected = bytesPerCall(same);
            long total = total(entry, call);
            assertEquals(expected, total, entry + " allocated " + total + " bytes");
        }

        /**
         * A throwing form's refusal, at most {@code ceiling}: the exception, its message and its stack trace, the
         * last growing with the caller's stack. The bytes are the JDK's own, so the ceiling is the README's figure
         * with a quarter again of headroom.
         */
        void throwsAtMost(String entry, Class<? extends RuntimeException> refusal, Runnable call, long ceiling) {
            long total = thrown(entry, refusal, call);
            assertTrue(total <= ceiling, entry + " allocated " + total + " bytes, over the " + ceiling + " claimed");
        }

        /**
         * A throwing form's refusal that allocates exactly what {@code same} does, which makes the like of the
         * exception from the JDK's parts. {@code same} is run from as many frames as the refusal's trace names, the
         * trace being most of either.
         */
        void throwsExactly(String entry, Class<? extends RuntimeException> refusal, Runnable call,
                Supplier<? extends RuntimeException> same) {
            int frames = traced(caught(call)) - traced(() -> sink = deeper(0, same));
            Runnable asDeep = () -> sink = deeper(frames, same);
            assertEquals(traced(caught(call)), traced(asDeep), entry + " is compared at another depth");
            long expected = bytesPerCall(asDeep);
            long total = thrown(entry, refusal, call);
            assertEquals(expected, total, entry + " allocated " + total + " bytes");
        }

        /** The row reports the depth of the frame that calls the entry point, taken from the first call's trace. */
        private static long thrown(String entry, Class<? extends RuntimeException> refusal, Runnable call) {
            assertThrows(refusal, call::run, entry);
            int[] callerDepth = new int[1];
            long total = bytesPerCall(() -> {
                try {
                    call.run();
                } catch (RuntimeException e) {
                    if (callerDepth[0] == 0) {
                        callerDepth[0] = callerDepth(e.getStackTrace());
                    }
                    sink = e;
                }
            });
            System.out.printf("%-72s %6d %6s %6d%n", entry + " [caller " + callerDepth[0] + " frames deep]", total,
                    "-", total);
            return total;
        }

        /** The caller is the last frame of the trace above this class's own. */
        private static int callerDepth(StackTraceElement[] trace) {
            int ours = 0;
            while (!trace[ours].getClassName().equals(Ledger.class.getName())) {
                ours++;
            }
            return trace.length - ours + 1;
        }

        private static Runnable caught(Runnable call) {
            return () -> {
                try {
                    call.run();
                } catch (RuntimeException e) {
                    sink = e;
                }
            };
        }

        private long beyond(String entry, Runnable call, Runnable value) {
            long total = bytesPerCall(call);
            long own = bytesPerCall(value);
            System.out.printf("%-72s %6d %6d %6d%n", entry, total, own, total - own);
            return total - own;
        }

        private long total(String entry, Runnable call) {
            long total = bytesPerCall(call);
            System.out.printf("%-72s %6d %6s %6d%n", entry, total, "-", total);
            return total;
        }
    }
}
